package dev.customgui;

import java.util.List;

/** Geometry-only GUI and group transitions. No Minecraft or wall-clock dependency. */
final class SceneMotion {
    static final List<String> EFFECTS = List.of("none","up","down","left","right","zoom","custom");
    static final List<String> LABELS = List.of("없음","아래에서 위로","위에서 아래로","오른쪽에서 왼쪽","왼쪽에서 오른쪽","크기 전환","직접 이동");
    static final class Spec {
        String effect="none", easing="smooth";
        int duration=280, distance=32, scale=100, x=0, y=0;
        Spec sanitized() {
            Spec s=new Spec();
            s.effect=ElementMotion.option(effect,EFFECTS);
            s.easing=ElementMotion.easing(easing);
            s.duration=ElementMotion.clamp(duration,50,1500);
            s.distance=ElementMotion.clamp(distance,0,2048);
            s.scale=ElementMotion.clamp(scale,10,250);
            s.x=ElementMotion.clamp(x,-2048,2048);
            s.y=ElementMotion.clamp(y,-2048,2048);
            return s;
        }
        boolean enabled(){return !"none".equals(ElementMotion.option(effect,EFFECTS));}
        ElementMotion.Frame frame(double progress, boolean reverse) {
            if(!enabled())return ElementMotion.Frame.IDENTITY;
            double remaining=1-ElementMotion.ease(easing,progress);
            double dx=0,dy=0;
            switch(effect){
                case "up" -> dy=distance;
                case "down" -> dy=-distance;
                case "left" -> dx=distance;
                case "right" -> dx=-distance;
                case "custom" -> {dx=x;dy=y;}
                default -> {}
            }
            if(reverse){dx=-dx;dy=-dy;}
            double initial=scale;
            return new ElementMotion.Frame(dx*remaining,dy*remaining,1+(initial/100-1)*remaining,true,true);
        }
    }
    static final class Settings {
        Spec open=new Spec(),close=new Spec(),page=new Spec();
        Settings sanitized(){
            Settings s=new Settings();
            s.open=clean(open);s.close=clean(close);s.page=clean(page);
            return s;
        }
    }
    static Spec clean(Spec s){return s==null?new Spec():s.sanitized();}
    static Settings clean(Settings s){return s==null?new Settings():s.sanitized();}
    enum Phase { IDLE, OPEN, PAGE_OUT, PAGE_IN, CLOSE }
    enum Action { NONE, SWITCH_PAGE, CLOSE }
    static final class Player {
        private final Settings options;
        private Phase phase=Phase.IDLE;
        private long start;
        private boolean started;
        private int targetPage;
        Player(Settings options){this.options=clean(options);}
        void start(long now){if(!started){started=true;if(options.open.enabled())set(Phase.OPEN,now);}}
        boolean busy(){return phase!=Phase.IDLE;}
        int targetPage(){return targetPage;}
        boolean page(int next,long now){
            if(busy()||!options.page.enabled())return false;
            targetPage=next;set(Phase.PAGE_OUT,now);return true;
        }
        boolean close(long now){
            if(busy()||!options.close.enabled())return false;
            started=true;set(Phase.CLOSE,now);return true;
        }
        private void set(Phase next,long now){phase=next;start=now;}
        private Spec spec(){return switch(phase){case OPEN->options.open;case CLOSE->options.close;case PAGE_IN,PAGE_OUT->options.page;default->new Spec();};}
        private double progress(long now){return ElementMotion.clamp((now-start)/(double)spec().duration,0,1);}
        ElementMotion.Frame frame(long now){
            if(!busy())return ElementMotion.Frame.IDENTITY;
            double t=progress(now);
            return switch(phase){
                case OPEN,PAGE_IN->spec().frame(t,false);
                case PAGE_OUT->spec().frame(1-t,true);
                case CLOSE->spec().frame(1-t,false);
                default->ElementMotion.Frame.IDENTITY;
            };
        }
        Action advance(long now){
            if(!busy()||progress(now)<1)return Action.NONE;
            return switch(phase){
                case PAGE_OUT->{set(Phase.PAGE_IN,now);yield Action.SWITCH_PAGE;}
                case CLOSE->{set(Phase.IDLE,now);yield Action.CLOSE;}
                default->{set(Phase.IDLE,now);yield Action.NONE;}
            };
        }
    }
}
