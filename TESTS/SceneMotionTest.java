package dev.customgui;
public class SceneMotionTest {
    static void check(boolean v){if(!v)throw new AssertionError("scene invariant");}
    static void near(double a,double b){check(Math.abs(a-b)<.000001);}
    public static void main(String[] args){
        var defaults=new SceneMotion.Player(null);defaults.start(1000);check(!defaults.busy());check(!defaults.page(2,1000));check(!defaults.close(1000));
        var s=new SceneMotion.Settings();
        s.open.effect="up";s.open.duration=200;s.open.distance=40;s.open.scale=50;s.open.easing="linear";
        s.page.effect="left";s.page.duration=200;s.page.distance=80;
        s.close.effect="custom";s.close.duration=100;s.close.x=-40;s.close.y=30;
        var p=new SceneMotion.Player(s);p.start(1000);check(p.busy());near(p.frame(1000).dy(),40);near(p.frame(1100).dy(),20);near(p.frame(1100).scale(),.75);
        check(!p.page(2,1100));check(p.advance(1200)==SceneMotion.Action.NONE);check(!p.busy());
        p.start(1200);check(!p.busy());
        check(p.page(3,1300));check(!p.page(4,1301));check(!p.close(1301));near(p.frame(1400).dx(),-40);
        check(p.advance(1500)==SceneMotion.Action.SWITCH_PAGE);check(p.targetPage()==3);near(p.frame(1500).dx(),80);check(p.busy());
        check(p.advance(1700)==SceneMotion.Action.NONE);check(!p.busy());check(p.frame(1700).equals(ElementMotion.Frame.IDENTITY));
        check(p.close(1800));near(p.frame(1850).dx(),-20);near(p.frame(1850).dy(),15);
        check(p.advance(1900)==SceneMotion.Action.CLOSE);check(p.advance(1900)==SceneMotion.Action.NONE);
        var c=SceneMotion.clean((SceneMotion.Spec)null);check(!c.enabled());c.duration=-1;c.scale=900;c.easing=null;c.x=-9000;
        c=c.sanitized();check(c.duration==50&&c.scale==250&&c.easing.equals("smooth")&&c.x==-2048);
        for(String e:ElementMotion.CURVES){near(ElementMotion.ease(e,0),0);near(ElementMotion.ease(e,1),1);}
        near(ElementMotion.ease("linear",.25),.25);check(ElementMotion.ease("easeIn",.25)<.25);check(ElementMotion.ease("easeOut",.25)>.25);
        System.out.println("SceneMotionTest PASS");
    }
}
