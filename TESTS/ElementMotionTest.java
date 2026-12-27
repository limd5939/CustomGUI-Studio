package dev.customgui;

public final class ElementMotionTest {
    static void check(boolean value) { if (!value) throw new AssertionError("motion invariant"); }
    static void close(double a, double b) { check(Math.abs(a - b) < .00001); }
    public static void main(String[] args) {
        var s = new ElementMotion.Settings();
        check(!s.active());
        var state = new ElementMotion.State();
        state.update(s, true, 1000);
        check(state.base(s, 1000).equals(ElementMotion.Frame.IDENTITY));
        s.effect = "up"; s.distance = 24; s.duration = 200; s.delay = 100; s.exit = true;
        state = new ElementMotion.State();
        state.update(s, true, 1000);
        check(!state.base(s, 1000).draw());
        state.update(s, true, 1100);
        check(!state.base(s, 1100).interactive());
        state.update(s, true, 1200);
        close(state.base(s, 1200).dy(), 12);
        state.update(s, false, 1200);
        check(state.base(s, 1200).draw() && !state.base(s, 1200).interactive());
        close(state.base(s, 1200).dy(), 12);
        state.update(s, false, 1300);
        check(!state.base(s, 1300).draw());
        state.update(s, true, 1400);
        check(!state.base(s, 1400).draw());
        state.update(s, true, 1700);
        close(state.base(s, 1700).dy(), 0);
        s.hover = 120; s.press = 90;
        state.frame(s, true, false, 1700);
        close(state.frame(s, true, false, 1800).scale(), 1.2);
        close(state.frame(s, true, true, 1900).scale(), .9);
        var f = new ElementMotion.Frame(12, -4, 1.2, true, true);
        close(f.inverseX(100 + 12 + (123-100)*1.2, 100), 123);
        close(f.inverseY(50 - 4 + (71-50)*1.2, 50), 71);
        s.condition = "holding"; s.heldItem = "minecraft:diamond";
        var c = new ElementMotion.Context(true, false, 40, "minecraft:diamond", true);
        check(ElementMotion.allowed(s,c)); s.invert=true; check(!ElementMotion.allowed(s,c));
        s.invert=false; s.condition="low_health"; s.health=40; check(ElementMotion.allowed(s,c));
        s.health=39; check(!ElementMotion.allowed(s,c));
        s.condition="survival"; check(ElementMotion.allowed(s,c));
        s.condition="creative"; check(!ElementMotion.allowed(s,c));
        s.condition="sneaking"; check(ElementMotion.allowed(s,c));
        s.effect="bogus"; s.duration=-1; s.hover=999; s.period=0;
        var clean=s.sanitized();
        check(clean.effect.equals("none") && clean.duration==50 && clean.hover==130 && clean.period==300);
        s = new ElementMotion.Settings(); s.pulse=15; s.period=1000;
        state = new ElementMotion.State(); state.update(s,true,1000);
        close(state.base(s,1000).scale(),1); close(state.base(s,1500).scale(),1.15);
        s = new ElementMotion.Settings(); s.effect="custom";s.offsetX=-120;s.offsetY=40;s.startScale=50;s.duration=200;s.fade=true;
        state=new ElementMotion.State();state.update(s,true,1000);state.update(s,true,1100);
        f=state.base(s,1100);close(f.dx(),-60);close(f.dy(),20);close(f.scale(),.75);close(f.opacity(),.5);
        close(f.inverseX(100+f.dx()+(125-100)*f.scale(),100),125);
        s.exit=true;state.update(s,false,1100);check(!state.base(s,1100).interactive());
        s=new ElementMotion.Settings();s.effect="zoom";check(s.initialScale()==72);s.effect="up";check(s.initialScale()==100);
        s.startScale=300;s.offsetX=-9000;s.distance=2000;var c2=s.sanitized();check(c2.initialScale()==250&&c2.offsetX==-2048&&c2.distance==2000);
        System.out.println("ElementMotionTest PASS");
    }
}
