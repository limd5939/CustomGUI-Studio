package dev.customgui;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.io.IOException;

public class HistoryStoreTest {
    static byte[] data(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static void check(boolean v){if(!v)throw new AssertionError();}
    static void fail(Throwing a)throws Exception{try{a.run();throw new AssertionError("expected IOException");}catch(IOException expected){}}
    interface Throwing{void run()throws Exception;}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("history-test");
        try {
            String n="광물-shop";
            check(HistoryStore.replace(root,n,data("one"),null));
            check(HistoryStore.list(root,n).entries().isEmpty());
            check(!HistoryStore.replace(root,n,data("one"),null));
            check(HistoryStore.replace(root,n,data("two"),null));
            var first=HistoryStore.list(root,n);
            check(first.entries().size()==1);
            var old=HistoryStore.read(root,n,first.entries().get(0).id());
            check(Arrays.equals(old,data("one")));
            check(HistoryStore.replace(root,n,old,first.revision()));
            check(HistoryStore.list(root,n).entries().size()==2);
            fail(()->HistoryStore.replace(root,n,data("stale"),first.revision()));
            check(Arrays.equals(Files.readAllBytes(root.resolve("layouts").resolve(n+".json")),data("one")));
            fail(()->HistoryStore.read(root,n,"new:../../secret.json"));
            fail(()->HistoryStore.list(root,"../bad"));
            fail(()->HistoryStore.replace(root,n,new byte[HistoryStore.MAX_BYTES+1],null));
            Path legacy=root.resolve("backups").resolve(n+"-sync--123.json");
            Files.write(legacy,data("legacy"));
            check(Arrays.equals(HistoryStore.read(root,n,"old:"+legacy.getFileName()),data("legacy")));
            fail(()->HistoryStore.read(root,"other","old:"+legacy.getFileName()));
            for(int i=0;i<25;i++)HistoryStore.replace(root,n,data("v"+i),null);
            check(HistoryStore.list(root,n).entries().size()==20);
            try(var paths=Files.list(root.resolve("backups/history").resolve(n))){check(paths.count()==20);}
            check(Files.exists(legacy));
            HistoryStore.delete(root,n);
            check(HistoryStore.list(root,n).revision().equals("missing"));
            fail(()->HistoryStore.replace(root,n,data("bad"),first.revision()));
            System.out.println("HistoryStoreTest PASS");
        } finally {
            try(var files=Files.walk(root)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
