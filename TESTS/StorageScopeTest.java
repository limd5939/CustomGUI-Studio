package dev.customgui;

import java.nio.file.*;
import java.util.*;

public final class StorageScopeTest {
    static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Path tmp=Files.createTempDirectory("cgui-scope-");
        try {
            Path base=tmp.resolve("config/customgui");
            Path w1=tmp.resolve("saves/first"), w2=tmp.resolve("saves/second");
            Path a=StorageScope.clientServer(base,"example.org:25565"), b=StorageScope.clientServer(base,"other.example.org:25565");
            Path wa=StorageScope.clientWorld(base,w1), wb=StorageScope.clientWorld(base,w2);
            Path localA=StorageScope.server(base,false,w1), localB=StorageScope.server(base,false,w2);
            check(new HashSet<>(List.of(a,b,wa,wb,localA,localB,base,StorageScope.offline(base))).size()==8,"all roots are disjoint");
            check(StorageScope.clientServer(base,"EXAMPLE.ORG:25565").equals(a),"case stable");
            check(StorageScope.server(base,true,w1).equals(base),"dedicated legacy compatibility");
            check(localA.equals(w1.resolve("customgui")) && localB.equals(w2.resolve("customgui")),"world owned server state");
            check(StorageScope.clientServer(base,"../world").startsWith(base.resolve("workspaces/multiplayer")),"hashed address cannot escape");
            for(Path root:List.of(a,b,wa,wb,localA,localB,base)){
                Files.createDirectories(root.resolve("layouts"));
                Files.writeString(root.resolve("layouts/shop.json"),root.toString());
            }
            for(Path root:List.of(a,b,wa,wb,localA,localB,base))
                check(Files.readString(root.resolve("layouts/shop.json")).equals(root.toString()),"same-name layout isolation");
            Files.delete(a.resolve("layouts/shop.json"));
            check(Files.exists(b.resolve("layouts/shop.json"))&&Files.exists(wa.resolve("layouts/shop.json"))&&Files.exists(base.resolve("layouts/shop.json")),"deletion limited to current workspace");
            System.out.println("StorageScopeTest PASS");
        } finally {
            try(var paths=Files.walk(tmp)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
