package dev.customgui;

import java.util.Map;
public final class TimelineMotionTest {
    static void check(boolean b){if(!b)throw new AssertionError("timeline invariant");}
    static void near(double a,double b){check(Math.abs(a-b)<.00001);}
    static void set(TimelineMotion.Settings s,int i,int start,int duration,int from,int to){
        var t=s.tracks[i];t.enabled=true;t.start=start;t.duration=duration;t.from=from;t.to=to;t.easing="linear";
    }
    public static void main(String[] args){
        var s=new TimelineMotion.Settings();check(!s.active());s.enabled=true;check(!s.active());
        set(s,0,0,1000,100,0);set(s,1,300,500,20,0);set(s,2,0,500,50,100);
        set(s,3,0,1000,90,0);set(s,4,0,500,0,100);
        check(s.length()==1000&&s.active());
        var f=s.frame(250,true);
        near(f.dx(),75);near(f.dy(),20);near(f.scale(),.75);near(f.angle(),67.5);near(f.opacity(),.5);
        check(!s.frame(0,true).draw());check(s.frame(0,false).draw());
        near(s.frame(500,true).dy(),12);check(s.frame(1000,true).equals(ElementMotion.Frame.IDENTITY));
        s.tracks[0].to=40;near(s.frame(1200,true).dx(),40);s.hold=false;check(s.frame(1000,true).equals(ElementMotion.Frame.IDENTITY));
        var state=new TimelineMotion.State();check(state.frame(s,1000,true).equals(ElementMotion.Frame.IDENTITY));
        state.fire(1000);near(state.frame(s,1250,true).dx(),85);state.fire(1250);near(state.frame(s,1250,true).dx(),100);
        s.trigger="button";s.source="id1";check(s.matches(null,false,true,"id1"));check(!s.matches(null,false,true,"id2"));
        TimelineMotion.remap(s,Map.of("id1","id3"));check(s.source.equals("id3"));
        s.trigger="self";check(s.matches(null,true,false,""));check(!s.matches(null,false,true,""));
        s.trigger="success";check(s.matches("buy",false,false,""));check(!s.matches("error",false,false,""));
        s.trigger="notice";check(s.matches("info",false,false,""));check(!s.matches(null,true,true,""));
        var outer=new ElementMotion.Frame(10,5,2,true,true,.8,90);
        var inner=new ElementMotion.Frame(2,3,.5,true,true,.5,20);
        var c=TimelineMotion.compose(outer,inner);near(c.dx(),4);near(c.dy(),9);near(c.scale(),1);near(c.angle(),110);near(c.opacity(),.4);
        double a=Math.toRadians(c.angle()),x=10,y=4,cx=23,cy=18;
        double px=cx+c.dx()+c.scale()*(x*Math.cos(a)-y*Math.sin(a)),py=cy+c.dy()+c.scale()*(x*Math.sin(a)+y*Math.cos(a));
        double[] inverse=c.inverse(px,py,cx,cy);near(inverse[0],cx+x);near(inverse[1],cy+y);
        s.tracks[2].from=-200;s.tracks[0].start=90000;s.tracks[1].duration=0;s.tracks[3].easing=null;
        var safe=s.clean();check(safe.tracks[2].from==10&&safe.tracks[0].start==4000&&safe.tracks[1].duration==50&&safe.tracks[3].easing.equals("smooth"));
        var keys=new TimelineMotion.Track(0);keys.enabled=true;keys.duration=1000;keys.easing="linear";keys.from=0;keys.to=0;
        keys.keys.add(new TimelineMotion.Key(750,-100));keys.keys.add(new TimelineMotion.Key(250,100));keys.keys.add(new TimelineMotion.Key(1000,500));
        keys=keys.clean(0);check(keys.keys.size()==2);near(keys.value(0,125),50);near(keys.value(0,500),0);near(keys.value(0,875),-50);
        check(!TimelineMotion.clean(null).enabled);System.out.println("TimelineMotionTest PASS");
    }
}
