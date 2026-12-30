package dev.customgui;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;

/** Local preferences, deliberately outside the shared layout/asset folders. */
final class ClientScope {
    static String id(){
        var mc=Minecraft.getInstance();
        if(mc.player==null)return null;
        var server=mc.getCurrentServer();
        String world=server!=null?server.ip:mc.getSingleplayerServer()!=null?mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().toString():null;
        return world==null?null:hash(world+"\n"+mc.player.getUUID());
    }
    static String hash(String value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(Exception e){throw new IllegalStateException(e);}
    }
    static Properties read(Path file){
        var p=new Properties();
        try{if(Files.isRegularFile(file)&&Files.size(file)<=1_048_576)try(var in=Files.newInputStream(file)){p.load(in);}}
        catch(Exception e){p.clear();}
        return p;
    }
    static boolean write(Path file,Properties data){
        Path tmp=null;
        try{
            Files.createDirectories(file.getParent());tmp=Files.createTempFile(file.getParent(),"cgui-", ".tmp");
            try(var out=Files.newOutputStream(tmp)){data.store(out,"CustomGUI local preferences");}
            if(Files.size(tmp)>1_048_576)return false;
            try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
            return true;
        }catch(Exception e){return false;}finally{if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(Exception ignored){}}
    }
}
