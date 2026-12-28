package dev.customgui;

import java.util.List;
import java.util.Map;

/** Independent bounded tracks; no game state, actions or clocks. */
final class TimelineMotion {
    static final List<String> TRIGGERS=List.of("enter","self","button","notice","buy","sell","quest","success","error","info");
    static final List<String> TRIGGER_LABELS=List.of("페이지 등장","자신 클릭","버튼 클릭","모든 이벤트 알림","구매 성공","판매 성공","퀘스트 완료","모든 성공","실패 / 거절","일반 안내");
    static final String[] LABELS={"이동 X","이동 Y","크기 %","회전 °","불투명도 %"};
    static final int[] NEUTRAL={0,0,100,0,100};
    static final int[] MIN={-2048,-2048,10,-720,0},MAX={2048,2048,250,720,100};
    static final int LIMIT=6000;
    static final class Track {
        boolean enabled;
        int start=0,duration=400,from,to;
        String easing="smooth";
        Track(){}
        Track(int index){from=to=NEUTRAL[index];}
        Track clean(int i){
            Track t=new Track(i);t.enabled=enabled;
            t.start=ElementMotion.clamp(start,0,4000);t.duration=ElementMotion.clamp(duration,50,2000);
            t.from=ElementMotion.clamp(from,MIN[i],MAX[i]);t.to=ElementMotion.clamp(to,MIN[i],MAX[i]);
            t.easing=ElementMotion.easing(easing);return t;
        }
        double value(int i,long elapsed){
            if(!enabled)return NEUTRAL[i];
            double p=ElementMotion.ease(easing,(elapsed-start)/(double)duration);
            return from+(to-from)*p;
        }
    }
    static final class Settings {
        boolean enabled=false,hold=true;
        String trigger="enter", source="";
        Track[] tracks=defaults();
        Settings clean(){
            Settings s=new Settings();s.enabled=enabled;s.hold=hold;s.trigger=ElementMotion.option(trigger,TRIGGERS);
            s.source=source==null?"":source.substring(0,Math.min(128,source.length()));
            for(int i=0;i<5;i++)if(tracks!=null&&i<tracks.length&&tracks[i]!=null)s.tracks[i]=tracks[i].clean(i);
            return s;
        }
        int length(){
            int end=0;for(Track t:tracks)if(t.enabled)end=Math.max(end,t.start+t.duration);return end;
        }
        boolean active(){return enabled&&length()>0;}
        boolean matches(String kind,boolean self,boolean button,String id){
            return switch(trigger){
                case "self" -> self;
                case "button" -> button&&(source.isBlank()||source.equals(id));
                case "enter" -> false;
                case "notice" -> kind!=null;
                case "success" -> "success".equals(kind)||"buy".equals(kind)||"sell".equals(kind)||"quest".equals(kind);
                default -> trigger.equals(kind);
            };
        }
        ElementMotion.Frame frame(long elapsed,boolean alphaSupported){
            if(!active()||elapsed<0||!hold&&elapsed>=length())return ElementMotion.Frame.IDENTITY;
            double opacity=alphaSupported?tracks[4].value(4,elapsed)/100:1;
            return new ElementMotion.Frame(tracks[0].value(0,elapsed),tracks[1].value(1,elapsed),tracks[2].value(2,elapsed)/100,
                opacity>0.001,opacity>=.08,opacity,tracks[3].value(3,elapsed));
        }
    }
    static Track[] defaults(){Track[] tracks=new Track[5];for(int i=0;i<5;i++)tracks[i]=new Track(i);return tracks;}
    static Settings clean(Settings s){return s==null?new Settings():s.clean();}
    static void remap(Settings s,Map<String,String> ids){if(s!=null&&s.source!=null)s.source=ids.getOrDefault(s.source,s.source);}
    static final class State {
        private long started=Long.MIN_VALUE;
        void fire(long now){started=now;}
        long elapsed(long now){return started==Long.MIN_VALUE?-1:Math.max(0,now-started);}
        ElementMotion.Frame frame(Settings s,long now,boolean alpha){return s.frame(elapsed(now),alpha);}
    }
    /** Apply authored Timeline after basic element motion in its local coordinate system. */
    static ElementMotion.Frame compose(ElementMotion.Frame outer,ElementMotion.Frame inner){
        double rad=Math.toRadians(outer.angle()),c=Math.cos(rad),s=Math.sin(rad);
        return new ElementMotion.Frame(outer.dx()+outer.scale()*(inner.dx()*c-inner.dy()*s),
            outer.dy()+outer.scale()*(inner.dx()*s+inner.dy()*c),
            ElementMotion.clamp(outer.scale()*inner.scale(),.035,9.5),outer.draw()&&inner.draw(),
            outer.interactive()&&inner.interactive()&&outer.opacity()*inner.opacity()>=.08,outer.opacity()*inner.opacity(),outer.angle()+inner.angle());
    }
}
