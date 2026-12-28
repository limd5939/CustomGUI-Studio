package dev.customgui;

import java.util.IdentityHashMap;
import java.util.List;
import static dev.customgui.Studio.Element;

/** Per-screen playback only; no mutations of persisted layout. */
final class TimelineRuntime {
    private static final class Active {
        final TimelineMotion.Settings settings;
        final TimelineMotion.State state=new TimelineMotion.State();
        boolean initialized,allowed;
        Active(TimelineMotion.Settings settings){this.settings=settings;}
        void update(ElementMotion.Context context,long now){
            boolean next=settings.allowed(context);
            if(next&&(!initialized||!allowed)&&("enter".equals(settings.trigger)||"condition".equals(settings.trigger)))state.fire(now);
            if(!next)state.reset();
            allowed=next;initialized=true;
        }
    }
    private IdentityHashMap<Element,Active> active=new IdentityHashMap<>();
    private IdentityHashMap<Element,Active> next=new IdentityHashMap<>();
    private int page=Integer.MIN_VALUE;
    private long now;
    static boolean configured(Element a){
        if(!ElementMotion.supports(a.type)||a.timeline==null||!a.timeline.enabled||a.timeline.tracks==null)return false;
        for(int i=0;i<Math.min(5,a.timeline.tracks.length);i++)if(a.timeline.tracks[i]!=null&&a.timeline.tracks[i].enabled)return true;
        return false;
    }
    static boolean alpha(Element a){return "text".equals(a.type)||"button".equals(a.type)||"image".equals(a.type)&&a.value!=null&&!a.value.endsWith(".mp4");}
    void begin(int p,List<Element> elements,long time){
        begin(p,elements,time,()->null);
    }
    void begin(int p,List<Element> elements,long time,java.util.function.Supplier<ElementMotion.Context> contextSupplier){
        if(page!=p){clear();page=p;}
        now=time;
        next.clear();
        ElementMotion.Context context=null;boolean sampled=false;
        for(Element a:elements){
            if(!configured(a))continue;
            Active v=active.get(a);
            if(v==null){
                var cfg=TimelineMotion.clean(a.timeline);
                if(!cfg.active())continue;
                v=new Active(cfg);
            }
            if(v.settings.conditional()&&!sampled){context=contextSupplier.get();sampled=true;}
            v.update(context,now);
            next.put(a,v);
        }
        var old=active;active=next;next=old;next.clear();
    }
    boolean contains(Element a){return active.containsKey(a);}
    ElementMotion.Frame frame(Element a){
        Active v=active.get(a);
        if(v==null)return ElementMotion.Frame.IDENTITY;
        if(!v.allowed)return v.settings.hideWhenFalse?new ElementMotion.Frame(0,0,1,false,false,0):ElementMotion.Frame.IDENTITY;
        return v.state.frame(v.settings,now,alpha(a));
    }
    boolean click(Element source,long time){
        boolean fired=false;
        for(var e:active.entrySet())if(e.getValue().allowed&&e.getValue().settings.matches(null,e.getKey()==source,"button".equals(source.type),source.mediaId))
            {e.getValue().state.fire(time);fired=true;}
        return fired;
    }
    void notice(String kind,long time){
        if(kind==null)return;
        for(Active v:active.values())if(v.allowed&&v.settings.matches(kind,false,false,""))v.state.fire(time);
    }
    void clear(){active.clear();next.clear();page=Integer.MIN_VALUE;}
}
