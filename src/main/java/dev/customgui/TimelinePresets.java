package dev.customgui;

import java.nio.file.*;
import java.io.IOException;

/** Three local reusable client slots. Keep GUI-specific sender IDs out of saved presets. */
final class TimelinePresets {
    private static Path path(){return ClientWorkspace.root().resolve("timeline-presets.json");}
    private static TimelineMotion.Settings[] read()throws IOException{
        Path p=path();
        if(!Files.exists(p))return new TimelineMotion.Settings[3];
        if(Files.size(p)>65536)throw new IOException("timeline preset size");
        try{
            var in=Studio.G.fromJson(Files.readString(p),TimelineMotion.Settings[].class);
            var out=new TimelineMotion.Settings[3];
            if(in!=null)for(int i=0;i<Math.min(3,in.length);i++)if(in[i]!=null)out[i]=in[i].clean();
            return out;
        }catch(RuntimeException e){throw new IOException("timeline preset JSON",e);}
    }
    static synchronized TimelineMotion.Settings load(int slot)throws IOException{
        var s=read()[slot];return s==null?null:s.clean();
    }
    static synchronized void save(int slot,TimelineMotion.Settings settings)throws IOException{
        var slots=read();slots[slot]=settings.clean();slots[slot].source="";
        Path p=path();Files.createDirectories(p.getParent());
        Path temp=Files.createTempFile(p.getParent(),"timeline-presets-",".tmp");
        try{Files.writeString(temp,Studio.G.toJson(slots));
            try{Files.move(temp,p,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,p,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
}
