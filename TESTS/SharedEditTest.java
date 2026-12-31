package dev.customgui;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public final class SharedEditTest {
    static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    static byte[] bytes(String text){return text.getBytes(StandardCharsets.UTF_8);}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("cgui-edit-");
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            var rev=HistoryStore.publish(root,"shop",bytes("original"),"missing");
            check(HistoryStore.currentRevision(root,"shop").equals(rev),"create returns exact revision");
            CountDownLatch ready=new CountDownLatch(2), go=new CountDownLatch(1);
            var tasks=new ArrayList<Future<Boolean>>();
            for(String text:List.of("editor A","editor B"))tasks.add(pool.submit(()->{
                ready.countDown();go.await();
                try{HistoryStore.publish(root,"shop",bytes(text),rev);return true;}
                catch(java.io.IOException expected){return false;}
            }));
            ready.await();go.countDown();
            int successes=0;for(var task:tasks)if(task.get())successes++;
            check(successes==1,"exactly one concurrent edit commits");
            String winner=Files.readString(root.resolve("layouts/shop.json"));
            check(Set.of("editor A","editor B").contains(winner),"one complete winner preserved");
            check(HistoryStore.list(root,"shop").entries().size()==1,"previous revision backed up");
            try {HistoryStore.publish(root,"shop",bytes("overwrite"),"missing");throw new AssertionError("new copy overwrote existing");}
            catch(java.io.IOException expected){}
            String fresh=HistoryStore.currentRevision(root,"shop");
            String next=HistoryStore.publish(root,"shop",bytes("fresh edit"),fresh);
            check(next.equals(HistoryStore.currentRevision(root,"shop")),"reopen then save");
            HistoryStore.delete(root,"shop");
            try {HistoryStore.publish(root,"shop",bytes("stale resurrection"),next);throw new AssertionError("stale edit resurrected deletion");}
            catch(java.io.IOException expected){}
            check(HistoryStore.currentRevision(root,"shop").equals("missing"),"deleted file stays deleted");
            Path personal=root.resolve("personal"), remote=root.resolve("remote");
            HistoryStore.publish(personal,"shop",bytes("personal"),"missing");
            HistoryStore.publish(remote,"shop",bytes("shared"),"missing");
            check(Files.readString(personal.resolve("layouts/shop.json")).equals("personal"),"separate roots");
            check(Files.readString(remote.resolve("layouts/shop.json")).equals("shared"),"shared root unaffected");
            System.out.println("SharedEditTest PASS");
        } finally {
            pool.shutdownNow();
            try(var paths=Files.walk(root)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
