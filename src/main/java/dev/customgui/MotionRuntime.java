package dev.customgui;

import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import static dev.customgui.Studio.Element;

/** One per runtime editor. No persisted mutation, server actions, or per-frame texture allocation. */
final class MotionRuntime {
    private record Active(ElementMotion.Settings config, ElementMotion.State state) {}
    private IdentityHashMap<Element, Active> active = new IdentityHashMap<>();
    private final IdentityHashMap<Element, ElementMotion.Frame> painted = new IdentityHashMap<>();
    final TimelineRuntime timeline = new TimelineRuntime();
    private final GroupMotionRuntime groups = new GroupMotionRuntime();
    private int page = Integer.MIN_VALUE;
    private long now;
    private ElementMotion.Context context;

    static ElementMotion.Context context() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null) return null;
        String held = p.getMainHandItem().isEmpty() ? "" :
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString();
        return new ElementMotion.Context(mc.gameMode != null && mc.gameMode.getPlayerMode() == net.minecraft.world.level.GameType.SURVIVAL,
            p.isCreative(), 100.0 * p.getHealth() / Math.max(1, p.getMaxHealth()), held, p.isShiftKeyDown());
    }

    static boolean configured(Element a) {
        return ElementMotion.supports(a.type) && a.motion != null && a.motion.active();
    }

    void begin(int page, List<Element> elements, Studio.Layout layout,java.util.function.Function<Element,ResponsiveLayout.Shift> placement,java.util.function.Function<Element,ResponsiveLayout.Size> sizing) {
        if (this.page != page) {
            active.clear();
            this.page = page;
        }
        painted.clear();
        now = System.nanoTime() / 1_000_000L;
        context = null;
        groups.begin(page,elements,layout,now,placement,sizing);
        timeline.begin(page,elements,now,()->{if(context==null)context=context();return context;});
        IdentityHashMap<Element, Active> next = null;
        for (Element a : elements) {
            if (!configured(a)) continue;
            if (next == null) {
                next = new IdentityHashMap<>();
                if(context==null)context = context();
            }
            Active v = active.get(a);
            if (v == null) v = new Active(a.motion.sanitized(), new ElementMotion.State());
            v.state.update(v.config, ElementMotion.allowed(v.config, context), now);
            next.put(a, v);
        }
        if (next == null) active.clear();
        else active = next;
    }

    boolean animated(Element a) { return configured(a) || groups.contains(a) || timeline.contains(a); }

    ElementMotion.Frame paint(Element a, int x, int y, double lx, double ly, boolean hoverAllowed, boolean pressed) {
        Active v = active.get(a);
        double cx = x + a.w / 2.0, cy = y + a.h / 2.0;
        var group = groups.frame(a,cx,cy);
        var track = timeline.frame(a);
        if (v == null) {
            var combined=GroupMotionRuntime.combine(group,track);
            if(animated(a))painted.put(a,combined);
            return combined;
        }
        var base = GroupMotionRuntime.combine(group,TimelineMotion.compose(v.state.base(v.config,now),track));
        double[] point=base.inverse(lx,ly,cx,cy);
        boolean hover = hoverAllowed && !a.runtimeDisabled && base.interactive()
            && Studio.rotatedHit(a,point[0],point[1],x,y,a.w,a.h);
        var frame = GroupMotionRuntime.combine(group,TimelineMotion.compose(v.state.frame(v.config, hover, pressed, now),track));
        painted.put(a, frame);
        return frame;
    }

    /** Click uses last displayed pose, but checks current condition again. */
    ElementMotion.Frame click(Element a) {
        if (!animated(a)) return ElementMotion.Frame.IDENTITY;
        var frame = painted.get(a);
        if (frame == null || !frame.interactive() || configured(a) && !ElementMotion.allowed(a.motion, context())) return null;
        return frame;
    }

    static void transform(GuiGraphics g, ElementMotion.Frame f, double cx, double cy) {
        if (f.dx() == 0 && f.dy() == 0 && f.scale() == 1 && f.angle()==0) return;
        g.pose().translate(cx + f.dx(), cy + f.dy(), 0);
        if(f.angle()!=0)g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees((float)f.angle()));
        g.pose().scale((float)f.scale(), (float)f.scale(), 1);
        g.pose().translate(-cx, -cy, 0);
    }

    void clear() { timeline.clear(); groups.clear(); active.clear(); painted.clear(); page = Integer.MIN_VALUE; }
}
