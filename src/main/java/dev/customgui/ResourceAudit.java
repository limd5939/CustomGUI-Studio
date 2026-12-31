package dev.customgui;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Read-only report: "not referenced" means by the current GUI, not safe to delete. */
final class ResourceAudit {
    static final int SCAN_LIMIT=2000;
    record Entry(String name,long bytes,boolean referenced,boolean missing){}
    record Report(List<Entry> entries,boolean limited){}
    private static boolean valid(String name){
        return name!=null && name.matches("[\\p{L}\\p{N}_. -]{1,128}\\.(png|gif|mp4)") && !name.contains("..");
    }
    static Report inspect(Path root,Set<String> needed)throws IOException{
        var names=new TreeSet<String>(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        for(String name:needed)if(valid(name))names.add(name);
        boolean limited=false;
        if(Files.isDirectory(root)){
            try(var files=Files.list(root)){
                int checked=0;
                var it=files.iterator();
                while(it.hasNext()){
                    if(++checked>SCAN_LIMIT){limited=true;break;}
                    Path p=it.next();
                    String name=p.getFileName().toString();
                    if(valid(name)&&Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))names.add(name);
                }
            }
        }
        var out=new ArrayList<Entry>();
        for(String name:names){
            Path file=root.resolve(name);
            boolean exists=Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS);
            long size=-1;
            if(exists)try{size=Files.size(file);}catch(IOException ignored){}
            out.add(new Entry(name,size,needed.contains(name),!exists));
        }
        out.sort(Comparator.comparing(Entry::referenced).reversed().thenComparing(Entry::name,String.CASE_INSENSITIVE_ORDER));
        return new Report(List.copyOf(out),limited);
    }
}
