package dev.customgui;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;

public final class CacheInventoryOrderTest {
    static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("cgui-cache-order-");
        try {
            Path old=Files.write(dir.resolve("a".repeat(64)+".png"),new byte[]{1});
            Path fresh=Files.write(dir.resolve("b".repeat(64)+".gif"),new byte[]{2});
            Path alias=Files.write(dir.resolve("광물.png"),new byte[]{3});
            Files.write(dir.resolve("ignore.txt"),new byte[0]);
            Files.write(dir.resolve("bad..png"),new byte[0]);
            Files.createDirectory(dir.resolve("folder.png"));
            Files.setLastModifiedTime(old, FileTime.fromMillis(1000));
            Files.setLastModifiedTime(fresh, FileTime.fromMillis(2000));
            Files.setLastModifiedTime(alias, FileTime.fromMillis(3000));
            try {Files.createSymbolicLink(dir.resolve("linked.png"),alias);}catch(Exception ignored){}
            check(CacheInventoryOrder.candidates(dir).equals(List.of(fresh,old,alias)), "canonical recency, aliases last, unsafe files ignored");
            check(CacheInventoryOrder.ADVERTISE_LIMIT==300 && CacheInventoryOrder.SCAN_LIMIT==1000,"wire and scan limits preserved");
            System.out.println("CacheInventoryOrderTest PASS");
        } finally {try(var files=Files.list(dir)){for(Path path:files.toList())Files.deleteIfExists(path);}Files.deleteIfExists(dir);}
    }
}
