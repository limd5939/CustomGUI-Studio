package dev.customgui;

import java.util.*;
import static dev.customgui.Studio.Element;
import static dev.customgui.Studio.Folder;
import static dev.customgui.Studio.Layout;

/**
 * Runtime scroll geometry, ownership and pointer capture. No client or GL dependencies.
 * The editor stores content in ordinary canvas coordinates, at offset zero.
 * Each scroll marker owns elements in its folder and ordinary descendant folders.
 * A second scroll marker is an independent viewport, never an unbounded recursive clip.
 */
// Scroll container layout and clipping calculations.
final class ScrollScene {
    static final String TYPE = "scroll";
    static final int LIMIT = 65536;

    record Box(int x, int y, int w, int h) {
        int right() {
            return x + w;
        }

        int bottom() {
            return y + h;
        }

        boolean contains(double px, double py) {
            return px >= x && py >= y && px < right() && py < bottom();
        }

        boolean intersects(Box b) {
            return w > 0 && h > 0 && b.w > 0 && b.h > 0 && x < b.right() && right() > b.x && y < b.bottom() && bottom() > b.y;
        }
    }

    record Scope(int page, String group) {}

    static final class Offset {
        double x, y, tx, ty;
        boolean moving;
    }

    static final class Block {
        final Element element;
        final List<Element> children;
        final IdentityHashMap<Element, Box> drawBounds = new IdentityHashMap<>();
        final int autoWidth, autoHeight;

        Block(Element a, List<Element> children) {
            this.element = a;
            this.children = children;
            int w = 1, h = 1;
            for (Element e : children) {
                Box b = bounds(e, e.x, e.y, false);
                w = Math.max(w, clamp(b.right() - coord(a.x), 1, LIMIT));
                h = Math.max(h, clamp(b.bottom() - coord(a.y), 1, LIMIT));
                drawBounds.put(e, bounds(e, e.x, e.y, true));
            }
            autoWidth = w;
            autoHeight = h;
        }

        boolean scroll() {
            return TYPE.equals(element.type);
        }
    }

    record Bar(boolean vertical, Box track, Box thumb, int maximum) {
        int travel() {
            return vertical ? track.h - thumb.h : track.w - thumb.w;
        }

        int start() {
            return vertical ? track.y : track.x;
        }

        int thumbStart() {
            return vertical ? thumb.y : thumb.x;
        }

        int thumbLength() {
            return vertical ? thumb.h : thumb.w;
        }
    }

    static final class Region {
        final Block block;
        final Box outer, clip;
        final int maxX, maxY, offsetX, offsetY, shiftX, shiftY;
        final Bar horizontal, vertical;

        Region(Block block, Box outer, Box clip, int maxX, int maxY, int ox, int oy, Bar horizontal, Bar vertical, int shiftX, int shiftY) {
            this.block = block;
            this.outer = outer;
            this.clip = clip;
            this.maxX = maxX;
            this.maxY = maxY;
            this.offsetX = ox;
            this.offsetY = oy;
            this.shiftX=shiftX;this.shiftY=shiftY;
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        int x(Element e) {
            return e.x - offsetX + shiftX;
        }

        int y(Element e) {
            return e.y - offsetY + shiftY;
        }

        boolean hitClip(double x, double y) {
            return clip.contains(x, y);
        }

        boolean draws(Element e) {
            Box b = block.drawBounds.get(e);
            return !VisibilityRuntime.hidden(e) && b != null && clip.w > 0 && clip.h > 0 && b.x - offsetX + shiftX < clip.right() && b.right() - offsetX + shiftX > clip.x && b.y - offsetY + shiftY < clip.bottom()
                && b.bottom() - offsetY + shiftY > clip.y;
        }

        Bar barAt(double x, double y) {
            if (vertical != null && vertical.track.contains(x, y))
                return vertical;
            if (horizontal != null && horizontal.track.contains(x, y))
                return horizontal;
            return null;
        }
    }

    java.util.function.Function<Element,ResponsiveLayout.Shift> placement=a->ResponsiveLayout.Shift.ZERO;
    java.util.function.Function<Element,ResponsiveLayout.Size> sizing=a->new ResponsiveLayout.Size(a.w,a.h);
    private Layout layout;
    private int page = Integer.MIN_VALUE;
    private List<Block> blocks = List.of();
    private final IdentityHashMap<Element, Offset> offsets = new IdentityHashMap<>();
    private Element dragging;
    private boolean dragVertical;
    private double grab;
    private long lastFrame;

    static boolean isScroll(Element e) {
        return e != null && TYPE.equals(e.type);
    }

    static boolean xEnabled(Element e) {
        return "horizontal".equals(e.scrollDirection) || "both".equals(e.scrollDirection);
    }

    static boolean yEnabled(Element e) {
        return !"horizontal".equals(e.scrollDirection);
    }

    static int clamp(int a, int lo, int hi) {
        return Math.max(lo, Math.min(hi, a));
    }

    static double clamp(double a, double lo, double hi) {
        return Double.isFinite(a) ? Math.max(lo, Math.min(hi, a)) : lo;
    }

    static int size(int a) {
        return clamp(a, 1, 4096);
    }

    static int coord(int a) {
        return clamp(a, - 1000000, 1000000);
    }

    private static boolean onPage(Element e, int page) {
        return e != null && (e.page == 0 || e.page == page);
    }

    static String group(String s) {
        return s == null ? "" : s;
    }

    static Map<String, Folder> folders(Layout l) {
        Map<String, Folder> out = new HashMap<>();
        if (l.folders != null)
            for (Folder f : l.folders)
                if (f != null && !group(f.id).isBlank())
                    out.putIfAbsent(f.id, f);
        return out;
    }

    static Map<Scope, Element> markers(Layout l) {
        Map<Scope, Element> out = new HashMap<>();
        for (Element e : l.elements)
            if (isScroll(e) && !group(e.layerGroup).isBlank())
                out.putIfAbsent(new Scope(e.page, e.layerGroup), e);
        return out;
    }

    static Element owner(Element e, Map<Scope, Element> markers, Map<String, Folder> folders) {
        if (e == null || isScroll(e) || markers.isEmpty() || group(e.layerGroup).isBlank())
            return null;
        String id = group(e.layerGroup);
        // A visited set is only needed when an actual folder chain exists.
        Set<String> seen = new HashSet<>();
        while (!id.isBlank() && seen.add(id)) {
            Element p = markers.get(new Scope(e.page, id));
            if (p != null)
                return p;
            Folder f = folders.get(id);
            if (f == null || f.page != e.page)
                break;
            id = group(f.parent);
        }
        return null;
    }

    static Element owner(Layout l, Element e) {
        return owner(e, markers(l), folders(l));
    }

    static Element marker(Layout l, int page, String group) {
        return markers(l).get(new Scope(page, group(group)));
    }

    // Preview/live layouts are static while open, except visibility flags and page changes.
    List<Block> blocks(Layout l, int page) {
        if (layout == l && this.page == page)
            return blocks;
        if (layout != l)
            offsets.clear();
        layout = l;
        this.page = page;
        lastFrame = 0;
        cancel();
        var markers = markers(l);
        var folders = folders(l);
        IdentityHashMap<Element, List<Element>> children = new IdentityHashMap<>();
        for (Element e : l.elements)
            if (onPage(e, page) && !e.dynamicTemplateHidden) {
                Element p = owner(e, markers, folders);
                if (p != null)
                    children.computeIfAbsent(p, k -> new ArrayList<>()).add(e);
            }
        var result = new ArrayList<Block>();
        for (Element e : l.elements)
            if (onPage(e, page) && !e.dynamicTemplateHidden && (isScroll(e) || owner(e, markers, folders) == null)) {
                result.add(new Block(e, children.getOrDefault(e, List.of())));
            }
        blocks = result;
        return blocks;
    }

    static Box bounds(Element e, int x, int y, boolean render) {
        int w = size(e.w), h = size(e.h);
        double angle = Math.toRadians(e.rotation % 360);
        double c = Math.abs(Math.cos(angle)), s = Math.abs(Math.sin(angle));
        double rw = w * c + h * s, rh = w * s + h * c;
        // Stock labels and modded item icons may extend outside the slot itself.
        int pad = render && ("slot".equals(e.type) || QuestSlots.is(e)) ? Math.min(4096, Math.max(16, Math.max(0, e.itemSize) + Math.max(Math.abs(clamp(e.stockX,
            - 4096, 4096)), Math.abs(clamp(e.stockY, - 4096, 4096))) + 32)) : 0;
        int left = (int) Math.floor(coord(x) + (w - rw) / 2) - pad, top = (int) Math.floor(coord(y) + (h - rh) / 2) - pad;
        int right = (int) Math.ceil(coord(x) + (w + rw) / 2) + pad, bottom = (int) Math.ceil(coord(y) + (h + rh) / 2) + pad;
        return new Box(left, top, Math.max(1, right - left), Math.max(1, bottom - top));
    }

    private static Bar bar(boolean vertical, Box track, int content, int view, int offset, int max) {
        int length = vertical ? track.h : track.w;
        int thumb = max <= 0 ? length : clamp((int) Math.round(length * (view / (double) Math.max(1, content))), Math.min(8,
            length), length);
        int shift = max <= 0 ? 0 : (int) Math.round((length - thumb) * offset / (double) max);
        Box knob = vertical ? new Box(track.x, track.y + shift, track.w, thumb) : new Box(track.x + shift, track.y, thumb,
            track.h);
        return new Bar(vertical, track, knob, max);
    }

    Region region(Block b) {
        Element p = b.element;
        var shift=placement.apply(p);
        var dimensions=sizing.apply(p);
        int w = size(dimensions.w()), h = size(dimensions.h()), x = coord(p.x)+shift.x(), y = coord(p.y)+shift.y();
        Box outer = new Box(x, y, w, h);
        // Auto sizing runs over content bounds at offset zero (including rotated children).
        int cw = Math.max(b.autoWidth, clamp(p.scrollContentW, 0, LIMIT));
        int ch = Math.max(b.autoHeight, clamp(p.scrollContentH, 0, LIMIT));
        boolean allowX = xEnabled(p), allowY = yEnabled(p), show = !"hidden".equals(p.scrollBars), always = "always".equals(p.scrollBars);
        int thick = clamp(p.scrollThickness, 3, 20), barW = Math.min(thick, Math.max(0, w - 1)), barH = Math.min(thick,
            Math.max(0, h - 1));
        boolean v = false, hor = false;
        // Monotonic: each axis can become visible only once; two axes + initial.
        for (int i = 0; i < 3; i++) {
            int vw = w - (v ? barW : 0), vh = h - (hor ? barH : 0);
            v |= show && allowY && barW > 0 && (always || ch > vh);
            hor |= show && allowX && barH > 0 && (always || cw > vw);
        }
        Box clip = new Box(x, y, w - (v ? barW : 0), h - (hor ? barH : 0));
        cw = Math.max(cw, clip.w);
        ch = Math.max(ch, clip.h);
        int maxX = allowX ? cw - clip.w : 0, maxY = allowY ? ch - clip.h : 0;
        Offset o = offsets.computeIfAbsent(p, k -> new Offset());
        o.x = clamp(o.x, 0, maxX);
        o.y = clamp(o.y, 0, maxY);
        if (o.moving) {
            o.tx = clamp(o.tx, 0, maxX);
            o.ty = clamp(o.ty, 0, maxY);
        }
        int ox = (int) Math.round(o.x), oy = (int) Math.round(o.y);
        Bar horizontal = hor ? bar(false, new Box(x, clip.bottom(), clip.w, barH), cw, clip.w, ox, maxX) : null;
        Bar vertical = v ? bar(true, new Box(clip.right(), y, barW, clip.h), ch, clip.h, oy, maxY) : null;
        return new Region(b, outer, clip, maxX, maxY, ox, oy, horizontal, vertical,shift.x(),shift.y());
    }

    boolean wheel(Layout l, int page, double x, double y, double delta, boolean shift) {
        var list = blocks(l, page);
        if (dragging != null)
            return true;
        for (int i = list.size() - 1; i >= 0; i--) {
            Block b = list.get(i);
            Element p = b.element;
            if (!b.scroll() || VisibilityRuntime.hidden(p))
                continue;
            Region r = region(b);
            if (!r.outer.contains(x, y))
                continue;
            if (p.runtimeDisabled)
                return true;
            Offset o = offsets.get(p);
            boolean horizontal = xEnabled(p) && (!yEnabled(p) || shift || r.maxY == 0 && r.maxX > 0);
            double change = -delta * clamp(p.scrollSpeed, 1, 512);
            if (p.scrollSmooth) {
                if (!o.moving) {
                    o.tx = o.x;
                    o.ty = o.y;
                }
                if (horizontal)
                    o.tx = clamp(o.tx + change, 0, r.maxX);
                else
                    o.ty = clamp(o.ty + change, 0, r.maxY);
                o.moving = Math.abs(o.tx - o.x) > .001 || Math.abs(o.ty - o.y) > .001;
            } else {
                if (horizontal)
                    o.x = clamp(o.x + change, 0, r.maxX);
                else
                    o.y = clamp(o.y + change, 0, r.maxY);
                o.moving = false;
            }
            return true;
        }
        return false;
    }

    // One update per render call, never during hit-testing. Dragging remains immediate.
    void advance(Layout l, int page, long now) {
        var list = blocks(l, page);
        double dt = lastFrame == 0 ? 1.0 / 60 : clamp((now - lastFrame) / 1_000_000_000.0, 0, .1);
        lastFrame = now;
        double factor = 1 - Math.exp(- 19 * dt);
        for (Block b : list) {
            if (!b.scroll())
                continue;
            Element p = b.element;
            Offset o = offsets.get(p);
            if (o == null || !o.moving || VisibilityRuntime.hidden(p) || p.runtimeDisabled || p == dragging)
                continue;
            if (!p.scrollSmooth) {
                o.x = o.tx;
                o.y = o.ty;
                o.moving = false;
                continue;
            }
            o.x += (o.tx - o.x) * factor;
            o.y += (o.ty - o.y) * factor;
            if (Math.abs(o.tx - o.x) < .35 && Math.abs(o.ty - o.y) < .35) {
                o.x = o.tx;
                o.y = o.ty;
                o.moving = false;
            }
        }
    }

    boolean pressBar(Region r, double x, double y) {
        Bar bar = r.barAt(x, y);
        if (bar == null)
            return false;
        if (r.block.element.runtimeDisabled || bar.maximum <= 0 || bar.travel() <= 0)
            return true;
        dragging = r.block.element;
        dragVertical = bar.vertical;
        Offset o = offsets.get(dragging);
        o.moving = false;
        o.tx = o.x;
        o.ty = o.y;
        double pos = dragVertical ? y : x;
        grab = bar.thumb.contains(x, y) ? pos - bar.thumbStart() : bar.thumbLength() / 2.0;
        setBar(r, bar, pos);
        return true;
    }

    private void setBar(Region r, Bar bar, double pos) {
        double fraction = bar.travel() <= 0 ? 0 : clamp((pos - bar.start() - grab) / bar.travel(), 0, 1);
        Offset o = offsets.get(r.block.element);
        if (bar.vertical)
            o.y = fraction * bar.maximum;
        else
            o.x = fraction * bar.maximum;
        o.moving = false;
        o.tx = o.x;
        o.ty = o.y;
    }

    boolean drag(Layout l, int page, double x, double y) {
        if (dragging == null)
            return false;
        var list = blocks(l, page);
        if (dragging == null)
            return true;
        for (Block b : list)
            if (b.element == dragging) {
                if (VisibilityRuntime.hidden(b.element) || b.element.runtimeDisabled) {
                    cancel();
                    return true;
                }
                Region r = region(b);
                Bar bar = dragVertical ? r.vertical : r.horizontal;
                if (bar != null)
                    setBar(r, bar, dragVertical ? y : x);
                else
                    cancel();
                return true;
            }
        cancel();
        return true;
    }

    boolean release() {
        if (dragging == null)
            return false;
        cancel();
        return true;
    }

    boolean isDragging() {
        return dragging != null;
    }

    void invalidate() {
        page = Integer.MIN_VALUE;
        cancel();
    }

    void cancel() {
        dragging = null;
        grab = 0;
    }
}
