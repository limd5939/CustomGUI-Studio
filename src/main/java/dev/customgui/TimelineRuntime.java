package dev.customgui;

import java.util.IdentityHashMap;
import java.util.List;
import static dev.customgui.Studio.Element;

/** Per-screen playback only; no mutations of persisted layout. */
final class TimelineRuntime {
    private record Active(TimelineMotion.Settings settings,TimelineMotion.State state){}
    private IdentityHashMap<Element,Active> active=new IdentityHashMap<>();
    private int page=Integer.MIN_VALUE;
    private long now;
    static boolean configured(Element a){
        if(!ElementMotion.supports(a.type)||a.timeline==null||!a.timeline.enabled||a.timeline.tracks==null)return false;
        for(int i=0;i<Math.min(5,a.timeline.tracks.length);i++)if(a.timeline.tracks[i]!=null&&a.timeline.tracks[i].enabled)return true;
        return false;
    }
    static boolean alpha(Element a){return "text".equals(a.type)||"button".equals(a.type)||"image".equals(a.type)&&a.value!=null&&!a.value.endsWith(".mp4");}
    void begin(int p,List<Element> elements,long time){
        if(page!=p){clear();page=p;}
        now=time;
        IdentityHashMap<Element,Active> next=null;
        for(Element a:elements){
            if(!configured(a))continue;
            Active v=active.get(a);
            if(v==null){
                var cfg=TimelineMotion.clean(a.timeline);
                if(!cfg.active())continue;
                v=new Active(cfg,new TimelineMotion.State());
                if("enter".equals(cfg.trigger))v.state.fire(now);
            }
            if(next==null)next=new IdentityHashMap<>();
            next.put(a,v);
        }
        if(next==null)active.clear();else active=next;
    }
    boolean contains(Element a){return active.containsKey(a);}
    ElementMotion.Frame frame(Element a){
        Active v=active.get(a);return v==null?ElementMotion.Frame.IDENTITY:v.state.frame(v.settings,now,alpha(a));
    }
    boolean click(Element source,long time){
        boolean fired=false;
        for(var e:active.entrySet())if(e.getValue().settings.matches(null,e.getKey()==source,"button".equals(source.type),source.mediaId))
            {e.getValue().state.fire(time);fired=true;}
        return fired;
    }
    void notice(String kind,long time){
        if(kind==null)return;
        for(Active v:active.values())if(v.settings.matches(kind,false,false,""))v.state.fire(time);
    }
    void clear(){active.clear();page=Integer.MIN_VALUE;}
}
