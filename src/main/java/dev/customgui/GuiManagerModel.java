package dev.customgui;
import java.util.*;

/** Pure model: tags never rename the server's layout IDs. */
final class GuiManagerModel {
    static final String ALL="전체", UNGROUPED="미분류", FAVORITES="즐겨찾기";
    static boolean validName(String n){return n!=null&&n.matches("[\\p{L}\\p{N}_-]{1,64}");}
    static String category(String s){
        if(s==null)return "";s=s.trim();
        return s.length()<=32&&s.chars().noneMatch(Character::isISOControl)&&!List.of(ALL,UNGROUPED,FAVORITES).contains(s)?s:"";
    }
    static List<String> clean(Collection<String> names){return names.stream().filter(GuiManagerModel::validName).distinct().sorted(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder())).toList();}
    static List<String> categories(List<String> names,Map<String,String> tags){
        var out=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        for(String n:names){String c=category(tags.get(n));if(!c.isEmpty())out.add(c);}
        return List.copyOf(out);
    }
    static List<String> filter(List<String> names,Map<String,String> tags,Set<String> stars,String query,String filter,boolean descending){
        String[] words=query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        var out=new ArrayList<String>();
        for(String name:names){
            String tag=category(tags.get(name));
            if(FAVORITES.equals(filter)&&!stars.contains(name)||UNGROUPED.equals(filter)&&!tag.isEmpty()||
                !List.of(ALL,FAVORITES,UNGROUPED).contains(filter)&&!filter.equals(tag))continue;
            String text=(name+" "+tag).toLowerCase(Locale.ROOT);
            if(Arrays.stream(words).allMatch(text::contains))out.add(name);
        }
        out.sort(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        if(descending)Collections.reverse(out);
        return List.copyOf(out);
    }
    static int pages(int size,int per){return Math.max(1,(size+Math.max(1,per)-1)/Math.max(1,per));}
}
