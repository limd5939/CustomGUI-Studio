package dev.customgui;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Explicit local preview captures; no data is sent to the server or included in GUI exports. */
final class ManagerThumbs {
    private record Thumb(ResourceLocation id,int w,int h){}
    private final Map<String,Optional<Thumb>> cache=new HashMap<>();
    private static Path path(String name){
        String scope=ClientScope.id();
        return scope==null?null:Studio.ROOT.resolve("personal").resolve(scope).resolve("thumbs").resolve(ClientScope.hash(name)+".png");
    }
    static boolean capture(String name){
        Path file=path(name);
        if(file==null)return false;
        try(NativeImage image=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())){
            int sw=image.getWidth(),sh=image.getHeight();
            double f=Math.min(240.0/sw,135.0/sh);
            int w=Math.max(1,(int)(sw*f)),h=Math.max(1,(int)(sh*f));
            BufferedImage small=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int p=image.getPixelRGBA(x*sw/w,y*sh/h);
                small.setRGB(x,y,0xff000000|((p&255)<<16)|(p&0xff00)|((p>>>16)&255));
            }
            var bytes=new ByteArrayOutputStream();
            if(!ImageIO.write(small,"PNG",bytes))return false;
            Sync.atomic(file,bytes.toByteArray());return true;
        }catch(Exception e){return false;}
    }
    static void delete(String name){try{Path p=path(name);if(p!=null)Files.deleteIfExists(p);}catch(IOException ignored){}}
    private Optional<Thumb> load(String name){
        Path p=path(name);
        if(p==null)return Optional.empty();
        try{
            if(!Files.isRegularFile(p)||Files.size(p)>262144)return Optional.empty();
            byte[] bytes=Files.readAllBytes(p);
            if(bytes.length<24)return Optional.empty();
            var b=java.nio.ByteBuffer.wrap(bytes);
            if(b.getLong()!=0x89504e470d0a1a0aL||b.getInt()!=13||b.getInt()!=0x49484452)return Optional.empty();
            int w=b.getInt(),h=b.getInt();
            if(w<1||h<1||w>240||h>135)return Optional.empty();
            NativeImage image=NativeImage.read(new ByteArrayInputStream(bytes));
            try{
                var texture=new DynamicTexture(image);
                var id=Minecraft.getInstance().getTextureManager().register("cgui_manager_thumb",texture);
                return Optional.of(new Thumb(id,w,h));
            }catch(RuntimeException e){image.close();return Optional.empty();}
        }catch(Exception e){return Optional.empty();}
    }
    boolean draw(GuiGraphics g,String name,int x,int y,int w,int h){
        var t=cache.computeIfAbsent(name,this::load).orElse(null);
        if(t==null)return false;
        double s=Math.min((double)w/t.w,(double)h/t.h);
        int dw=Math.max(1,(int)(t.w*s)),dh=Math.max(1,(int)(t.h*s));
        g.blit(t.id,x+(w-dw)/2,y+(h-dh)/2,dw,dh,0f,0f,t.w,t.h,t.w,t.h);
        return true;
    }
    void retain(Collection<String> names){
        var it=cache.entrySet().iterator();
        while(it.hasNext()){
            var e=it.next();
            if(!names.contains(e.getKey())){
                e.getValue().ifPresent(t->Minecraft.getInstance().getTextureManager().release(t.id));
                it.remove();
            }
        }
    }
    void clear(){retain(List.of());}
}
