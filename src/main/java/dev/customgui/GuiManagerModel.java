package dev.customgui;
import java.util.*;

/** Local organization only: folder paths never rename server layout IDs. */
final class GuiManagerModel {
    static final String ALL="전체", UNGROUPED="미분류", FAVORITES="즐겨찾기";
    static final int MAX_PATH=96, MAX_FOLDERS=256;
    static boolean validName(String n){return n!=null&&n.matches("[\\p{L}\\p{N}_-]{1,64}");}
    static String category(String s){
        if(s==null)return "";s=s.trim();
        if(s.isEmpty()||s.length()>MAX_PATH)return "";
        String[] parts=s.split("/",-1);
        if(parts.length>6)return "";
        for(String p:parts)if(p.isBlank()||!p.equals(p.trim())||p.length()>32||p.chars().anyMatch(Character::isISOControl)||List.of(ALL,UNGROUPED,FAVORITES,".","..").contains(p))return "";
        return s;
    }
    // Preserve an older irregular category rather than silently losing it.
    static String migrate(String old){
        if(old==null)return "";
        String n=category(old);if(!n.isEmpty()||old.isBlank())return n;
        return category(old.equals(".")||old.equals("..")?old.replace('.','．'):old.replace('/','／'));
    }
    static String parent(String p){int i=p.lastIndexOf('/');return i<0?"":p.substring(0,i);}
    static String leaf(String p){return p.substring(p.lastIndexOf('/')+1);}
    static boolean under(String path,String root){return !root.isEmpty()&&(path.equals(root)||path.startsWith(root+"/"));}
    static List<String> clean(Collection<String> names){return names.stream().filter(GuiManagerModel::validName).distinct().sorted(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder())).toList();}
    static List<String> categories(List<String> names,Map<String,String> tags){return folders(names,tags,Set.of());}
    static List<String> folders(List<String> names,Map<String,String> tags,Collection<String> explicit){
        var out=new TreeSet<String>(GuiManagerModel::comparePath);
        var paths=new ArrayList<String>(explicit);for(String n:names)paths.add(tags.get(n));
        for(String raw:paths)for(String p=category(raw);!p.isEmpty();p=parent(p))out.add(p);
        return List.copyOf(out);
    }
    private static int comparePath(String a,String b){
        String[] aa=a.split("/"),bb=b.split("/");
        for(int i=0;i<Math.min(aa.length,bb.length);i++){
            int c=String.CASE_INSENSITIVE_ORDER.compare(aa[i],bb[i]);if(c==0)c=aa[i].compareTo(bb[i]);if(c!=0)return c;
        }
        return Integer.compare(aa.length,bb.length);
    }
    static String folderLabel(String p){return "  ".repeat(Math.min(5,(int)p.chars().filter(c->c=='/').count()))+"▸ "+leaf(p);}
    static boolean rename(String from,String to,Map<String,String> tags,Set<String> explicit,List<String> all){
        if(category(to).isEmpty()||!all.contains(from)||from.equals(to)||under(to,from)||all.contains(to))return false;
        var affected=new LinkedHashMap<String,String>();
        for(String p:all)if(under(p,from)){
            String next=to+p.substring(from.length());
            if(category(next).isEmpty()||all.contains(next)&&!under(next,from))return false;
            affected.put(p,next);
        }
        var updated=new LinkedHashSet<String>();for(String p:explicit)updated.add(affected.getOrDefault(p,p));
        updated.add(to);if(updated.size()>MAX_FOLDERS)return false;tags.replaceAll((n,p)->affected.getOrDefault(p,p));explicit.clear();explicit.addAll(updated);return true;
    }
    static boolean emptyFolder(String p,Map<String,String> tags,List<String> all){
        return all.contains(p)&&tags.values().stream().noneMatch(t->under(t,p))&&all.stream().noneMatch(t->!t.equals(p)&&under(t,p));
    }
    static List<String> filter(List<String> names,Map<String,String> tags,Set<String> stars,String query,String filter,boolean descending){
        String[] words=query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        var out=new ArrayList<String>();
        for(String name:names){
            String tag=category(tags.get(name));
            if(FAVORITES.equals(filter)&&!stars.contains(name)||UNGROUPED.equals(filter)&&!tag.isEmpty()||
                !List.of(ALL,FAVORITES,UNGROUPED).contains(filter)&&!under(tag,filter))continue;
            String text=(name+" "+tag).toLowerCase(Locale.ROOT);
            if(Arrays.stream(words).allMatch(text::contains))out.add(name);
        }
        out.sort(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        if(descending)Collections.reverse(out);
        return List.copyOf(out);
    }
    static int pages(int size,int per){return Math.max(1,(size+Math.max(1,per)-1)/Math.max(1,per));}
}
