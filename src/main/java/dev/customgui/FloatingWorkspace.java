package dev.customgui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;
import static dev.customgui.DockGeometry.*;

/** A host-owned floating workspace. Window scaling affects paint and pointer input equally. */
final class FloatingWorkspace {
    interface Window {
        FloatPosition position();

        int windowWidth();

        int windowHeight();

        default boolean valid() {
            return true;
        }
    }

    private final Editor owner;
    private final List<ScaledScreen> stack = new ArrayList<>();
    private ScaledScreen focus, capture;
    private int captureButton = - 1, lastW = - 1, lastH = - 1;
    private float lastScale = - 1;
    private static final int NORMAL = 0, MOVE = 1, RESIZE = 2;
    private int gesture = NORMAL;
    private double pressedX, pressedY, grabX, grabY, startScale;
    private boolean moved, rightAnchored;
    private int floatingStartX, floatingStartY;
    private Rect dockPreview;
    private int previewSide = FREE;
    // Recompute dock layout only if the viewport or panel geometry actually changes.
    private Rect packedArea;
    private List<Item> packedItems = List.of();
    private Map<String, Rect> packedRects = Map.of();
    private Rect proposalArea;
    private List<Item> proposalItems = List.of();
    private Map<String, Rect> proposedRects = Map.of();

    boolean geometryGesture() {
        return capture != null && moved && gesture != NORMAL;
    }

    FloatingWorkspace(Editor owner) {
        this.owner = owner;
    }

    private Window window(ScaledScreen s) {
        return (Window) s;
    }

    private ScaledScreen find(String key) {
        for (var s : stack)
            if (window(s).position().key.equals(key))
                return s;
        return null;
    }

    boolean contains(ScaledScreen s) {
        return stack.contains(s);
    }

    String mark(String key) {
        return find(key) == null ? "□ " : "✓ ";
    }

    private double visualScale(ScaledScreen s) {
        Window w = window(s);
        return DockGeometry.scale(w.position().scalePercent, owner.width, owner.height, w.windowWidth(), w.windowHeight());
    }

    private int visualWidth(ScaledScreen s) {
        return scaled(window(s).windowWidth(), visualScale(s));
    }

    private int visualHeight(ScaledScreen s) {
        return scaled(window(s).position().collapsed ? 20 : window(s).windowHeight(), visualScale(s));
    }

    private Rect rect(ScaledScreen s) {
        var p = window(s).position();
        return new Rect(p.x, p.y, visualWidth(s), visualHeight(s));
    }

    private double localX(ScaledScreen s, double x) {
        return local(x, window(s).position().x, visualScale(s));
    }

    private double localY(ScaledScreen s, double y) {
        return local(y, window(s).position().y, visualScale(s));
    }

    private void moveTo(ScaledScreen s, int x, int y) {
        var p = window(s).position();
        int ox = p.x, oy = p.y;
        if (ox == x && oy == y)
            return;
        p.x = x;
        p.y = y;
        s.moveWidgets(x - ox, y - oy);
    }

    private void floatClamp(ScaledScreen s) {
        var p = window(s).position();
        moveTo(s, clampX(p.x, owner.width, visualWidth(s)), clampY(p.y, owner.height, visualHeight(s)));
    }

    // Dock rails sit inside the existing editor canvas edge, preserving toolbar/inspector access.
    // This first dock version overlays the canvas rather than shifting its document coordinates.
    private Rect area() {
        int x = Math.max(4, owner.canvasLeft() + 4), y = Math.max(22, owner.canvasTop() + 4);
        int right = Math.min(owner.width - 4, owner.canvasRight() - 4);
        int bottom = Math.min(owner.height - 4, owner.canvasBottom() - 4);
        return new Rect(x, y, Math.max(0, right - x), Math.max(0, bottom - y));
    }

    private int nextOrder() {
        int n = 0;
        for (var s : stack)
            n = Math.max(n, window(s).position().dockOrder);
        return n + 1;
    }

    private Item item(ScaledScreen s, int side, int order) {
        return new Item(window(s).position().key, side, order, visualWidth(s), visualHeight(s));
    }

    private List<Item> dockItems(ScaledScreen except) {
        List<Item> out = new ArrayList<>();
        for (var s : stack) {
            var w = window(s);
            var p = w.position();
            if (s != except && w.valid() && p.dockSide != FREE)
                out.add(item(s, p.dockSide, p.dockOrder));
        }
        return out;
    }

    // Compare by key rather than paint order (activation changes the Z order).
    private boolean matches(List<Item> cached, ScaledScreen except, ScaledScreen extra, int side, int order) {
        int count = 0;
        for (var s : stack) {
            var w = window(s);
            var p = w.position();
            if (s == except || !w.valid() || p.dockSide == FREE)
                continue;
            if (!containsItem(cached, p.key, p.dockSide, p.dockOrder, visualWidth(s), visualHeight(s)))
                return false;
            count++;
        }
        if (extra != null) {
            if (!containsItem(cached, window(extra).position().key, side, order, visualWidth(extra), visualHeight(extra)))
                return false;
            count++;
        }
        return count == cached.size();
    }

    private boolean containsItem(List<Item> items, String key, int side, int order, int width, int height) {
        for (var i : items)
            if (i.key().equals(key) && i.side() == side && i.order() == order && i.w() == width && i.h() == height)
                return true;
        return false;
    }

    private Map<String, Rect> proposal(ScaledScreen s, int side, int order) {
        Rect a = area();
        if (a.equals(proposalArea) && matches(proposalItems, s, s, side, order))
            return proposedRects;
        var entries = dockItems(s);
        entries.add(item(s, side, order));
        var packed = pack(a, entries);
        proposalArea = a;
        proposalItems = entries;
        proposedRects = packed.size() == entries.size() ? packed : Map.of();
        return proposedRects;
    }

    private void reflow() {
        if (stack.isEmpty()) {
            packedArea = null;
            packedItems = List.of();
            packedRects = Map.of();
            return;
        }
        Rect a = area();
        if (!a.equals(packedArea) || !matches(packedItems, null, null, FREE, 0)) {
            packedItems = dockItems(null);
            packedArea = a;
            packedRects = pack(a, packedItems);
        }
        for (var s : stack) {
            var w = window(s);
            var p = w.position();
            if (!w.valid())
                continue;
            if (p.dockSide != FREE) {
                Rect r = packedRects.get(p.key);
                if (r != null) {
                    moveTo(s, r.x(), r.y());
                    continue;
                }
                // A resolution or panel-size change must not hide a window off-screen.
                p.dockSide = FREE;
                p.dockOrder = 0;
                floatClamp(s);
                p.save();
            } else
                floatClamp(s);
        }
    }

    void open(ScaledScreen candidate) {
        var p = window(candidate).position();
        ScaledScreen old = find(p.key);
        if (old != null && !(candidate instanceof ColorPicker)) {
            if (window(old).position().collapsed) {
                window(old).position().collapsed = false;
                initialize(old);
            }
            activate(old);
            reflow();
            return;
        }
        if (old != null)
            close(old);
        if (p.x < 0 && p.y < 0) {
            int slot = switch (p.key) {
                case "transform" -> 0;
                case "character" -> 1;
                case "alignment" -> 2;
                case "font" -> 3;
                default -> 4;
            };
            p.x = Math.max(0, owner.width - 270 - slot * 42);
            p.y = 28 + slot * 27;
        }
        p.collapsed = false;
        stack.add(candidate);
        initialize(candidate);
        activate(candidate);
        reflow();
    }

    private void initialize(ScaledScreen s) {
        Minecraft mc = Minecraft.getInstance();
        s.init(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    void resize() {
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        if (w == lastW && h == lastH && Float.compare(lastScale, owner.uiFactor) == 0) {
            reflow();
            return;
        }
        suspend();
        lastW = w;
        lastH = h;
        lastScale = owner.uiFactor;
        for (var s : List.copyOf(stack))
            initialize(s);
        reflow();
    }

    void close(ScaledScreen s) {
        if (!stack.remove(s))
            return;
        window(s).position().moving = false;
        window(s).position().save();
        s.setFocused(null);
        s.setDragging(false);
        if (focus == s)
            focus = null;
        if (capture == s) {
            dockPreview = null;
            previewSide = FREE;
        }
        // Keep capture until release; an event that closes a window never reaches the canvas.
        reflow();
    }

    boolean closeKey(String key) {
        var s = find(key);
        if (s == null)
            return false;
        close(s);
        return true;
    }

    void closeAll() {
        for (var s : List.copyOf(stack))
            close(s);
    }

    void undockAll() {
        for (var s : stack) {
            var p = window(s).position();
            if (p.dockSide != FREE) {
                p.dockSide = FREE;
                p.dockOrder = 0;
                floatClamp(s);
                p.save();
            }
        }
        dockPreview = null;
        previewSide = FREE;
    }

    void reset() {
        closeAll();
        for (String key : List.of("color", "font", "alignment", "character", "transform")) {
            var p = new FloatPosition(key);
            p.x = - 1;
            p.y = - 1;
            p.collapsed = false;
            p.pinned = false;
            p.scalePercent = DEFAULT_SCALE;
            p.dockSide = FREE;
            p.dockOrder = 0;
            p.save();
        }
    }

    void blur() {
        if (focus != null) {
            focus.setFocused(null);
            focus.setDragging(false);
        }
        focus = null;
    }

    private void activate(ScaledScreen s) {
        if (focus != s)
            blur();
        owner.finishDirect(false);
        owner.apply();
        owner.setFocused(null);
        stack.remove(s);
        stack.add(s);
        focus = s;
    }

    private ScaledScreen at(double x, double y) {
        for (int i = stack.size() - 1; i >= 0; i--) {
            var s = stack.get(i);
            if (window(s).valid() && rect(s).contains(x, y))
                return s;
        }
        return null;
    }

    boolean covers(double x, double y) {
        reflow();
        return at(x, y) != null;
    }

    private boolean grip(ScaledScreen s, double x, double y) {
        var w = window(s);
        var p = w.position();
        if (p.collapsed || p.pinned)
            return false;
        double lx = localX(s, x) - p.x, ly = localY(s, y) - p.y;
        // Right dock uses the outward-facing (canvas-side) bottom-left grip.
        return ly >= w.windowHeight() - 9 && ly < w.windowHeight() && (p.dockSide == RIGHT ? lx >= 0 && lx < 9 : lx >= w.windowWidth() - 9 && lx < w.windowWidth());
    }

    boolean click(double x, double y, int button) {
        if (capture != null)
            return true;
        reflow();
        var s = at(x, y);
        if (s == null)
            return false;
        activate(s);
        capture = s;
        captureButton = button;
        gesture = NORMAL;
        moved = false;
        dockPreview = null;
        previewSide = FREE;
        var w = window(s);
        var p = w.position();
        if (button == 0 && !p.pinned) {
            double lx = localX(s, x) - p.x, ly = localY(s, y) - p.y;
            boolean resize = grip(s, x, y);
            boolean title = ly >= 0 && ly < 20 && lx >= 0 && lx < w.windowWidth() - 60;
            if (resize || title) {
                s.setFocused(null);
                s.setDragging(false);
                gesture = resize ? RESIZE : MOVE;
                pressedX = x;
                pressedY = y;
                grabX = x - p.x;
                grabY = y - p.y;
                startScale = visualScale(s);
                rightAnchored = p.dockSide == RIGHT;
                floatingStartX = p.x;
                floatingStartY = p.y;
                p.moving = gesture == MOVE;
                return true;
            }
        }
        s.clickUi(localX(s, x), localY(s, y), button);
        reflow();
        return true;
    }

    private void updateMove(ScaledScreen s, double x, double y) {
        var p = window(s).position();
        if (!moved && Math.hypot(x - pressedX, y - pressedY) < 3)
            return;
        if (!moved) {
            p.dockSide = FREE;
            p.dockOrder = 0;
            moved = true;
            reflow();
        }
        moveTo(s, clampX((int) Math.round(x - grabX), owner.width, visualWidth(s)), clampY((int) Math.round(y - grabY),
            owner.height, visualHeight(s)));
        previewSide = prefs.floatingDocking && !Screen.hasShiftDown() ? target(area(), x, y) : FREE;
        dockPreview = previewSide == FREE ? null : proposal(s, previewSide, nextOrder()).get(p.key);
        if (dockPreview == null)
            previewSide = FREE;
    }

    private void updateResize(ScaledScreen s, double x, double y) {
        var w = window(s);
        var p = w.position();
        if (!moved && Math.hypot(x - pressedX, y - pressedY) < 2)
            return;
        moved = true;
        int old = p.scalePercent;
        int proposed = draggedScale(startScale, x - pressedX, y - pressedY, w.windowWidth(), w.windowHeight(), rightAnchored);
        if (proposed == old)
            return;
        p.scalePercent = proposed;
        if (p.dockSide != FREE) {
            // Keep existing dock occupants in place; refuse a size that would eject them.
            if (proposal(s, p.dockSide, p.dockOrder).isEmpty()) {
                // Fit is monotonic with panel size. Bounded binary search avoids
                // allocating up to 95 candidate layouts per mouse event.
                if (proposed > old) {
                    int lo = old, hi = proposed - 1;
                    while (lo < hi) {
                        int mid = lo + (hi - lo + 1) / 2;
                        p.scalePercent = mid;
                        if (proposal(s, p.dockSide, p.dockOrder).isEmpty())
                            hi = mid - 1;
                        else
                            lo = mid;
                    }
                    p.scalePercent = lo;
                } else
                    p.scalePercent = old;
            }
            reflow();
        } else {
            moveTo(s, clampX(floatingStartX, owner.width, visualWidth(s)), clampY(floatingStartY, owner.height, visualHeight(s)));
        }
    }

    boolean drag(double x, double y, int b, double dx, double dy) {
        if (capture == null)
            return false;
        if (b == captureButton && contains(capture)) {
            var s = capture;
            if (gesture == MOVE)
                updateMove(s, x, y);
            else if (gesture == RESIZE)
                updateResize(s, x, y);
            else
                s.dragUi(localX(s, x), localY(s, y), b, dx / visualScale(s), dy / visualScale(s));
        }
        return true;
    }

    boolean release(double x, double y, int b) {
        if (capture == null)
            return false;
        if (b == captureButton) {
            var s = capture;
            capture = null;
            captureButton = - 1;
            if (contains(s)) {
                var p = window(s).position();
                if (gesture == MOVE) {
                    updateMove(s, x, y);
                    p.moving = false;
                    if (moved && dockPreview != null && previewSide != FREE) {
                        p.dockSide = previewSide;
                        p.dockOrder = nextOrder();
                        reflow();
                    }
                    if (moved)
                        p.save();
                } else if (gesture == RESIZE) {
                    updateResize(s, x, y);
                    if (moved)
                        p.save();
                } else
                    s.releaseUi(localX(s, x), localY(s, y), b);
            }
            gesture = NORMAL;
            moved = false;
            dockPreview = null;
            previewSide = FREE;
            reflow();
        }
        return true;
    }

    boolean scroll(double x, double y, double d) {
        if (capture != null)
            return true;
        reflow();
        var s = at(x, y);
        if (s == null)
            return false;
        if (!window(s).position().collapsed)
            s.scrollUi(localX(s, x), localY(s, y), d);
        return true;
    }

    boolean key(int key, int scan, int mods) {
        if (focus == null)
            return false;
        if (key == 256) {
            focus.onClose();
            return true;
        }
        if (window(focus).position().collapsed)
            return false;
        if (focus.getFocused() instanceof EditBox) {
            focus.keyPressed(key, scan, mods);
            return true;
        }
        return false;
    }

    boolean character(char c, int mods) {
        if (focus == null || !(focus.getFocused() instanceof EditBox))
            return false;
        focus.charTyped(c, mods);
        return true;
    }

    void suspend() {
        if (capture != null && contains(capture)) {
            var p = window(capture).position();
            if (p.moving || gesture == RESIZE) {
                p.moving = false;
                p.save();
            }
            if (capture instanceof ColorPicker c) {
                c.dragMode = 0;
                c.dragCheckpoint = false;
            }
            capture.setDragging(false);
        }
        capture = null;
        captureButton = - 1;
        gesture = NORMAL;
        moved = false;
        dockPreview = null;
        previewSide = FREE;
        blur();
    }

    void tick() {
        for (var s : List.copyOf(stack)) {
            if (!window(s).valid()) {
                close(s);
                continue;
            }
            s.tick();
        }
        reflow();
    }

    private void drawGrip(GuiGraphics g, ScaledScreen s, boolean hovered) {
        var w = window(s);
        var p = w.position();
        if (p.collapsed || p.pinned)
            return;
        int right = p.x + w.windowWidth(), bottom = p.y + w.windowHeight(), c = hovered ? 0xffa9caff : 0xff677b91;
        for (int i = 0; i < 3; i++) {
            int length = 2 + i * 2, y = bottom - 6 + i * 2;
            if (p.dockSide == RIGHT)
                g.fill(p.x + 2, y, p.x + 2 + length, y + 1, c);
            else
                g.fill(right - 2 - length, y, right - 2, y + 1, c);
        }
    }

    void render(GuiGraphics g, int mx, int my, float dt) {
        reflow();
        var hovered = at(mx, my);
        if (stack.isEmpty())
            return;
        // A cheap drag ghost replaces the moving panel only while the mouse is
        // held; full controls, gradients and previews return on release.
        for (var s : List.copyOf(stack)) {
            if (!window(s).valid())
                continue;
            var p = window(s).position();
            float z = (float) visualScale(s);
            g.flush();
            com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            g.pose().pushPose();
            try {
                g.pose().translate(p.x, p.y, 500);
                g.pose().scale(z, z, 1);
                g.pose().translate(-p.x, -p.y, 0);
                if (s == capture && geometryGesture()) {
                    int w = window(s).windowWidth(), h = p.collapsed ? 20 : window(s).windowHeight();
                    g.fill(p.x, p.y, p.x + w, p.y + h, 0xed252932);
                    g.renderOutline(p.x, p.y, w, h, 0xff78a9f5);
                    String name = s instanceof Panel panel ? panel.caption : s instanceof Studio.FontWindow ? "폰트 라이브러리" : "색상 설정";
                    floatingHeader(g, Minecraft.getInstance().font, name, p, w);
                    if (!p.collapsed)
                        g.drawString(Minecraft.getInstance().font, p.scalePercent + "%", p.x + 8, p.y + 30, 0xffc3d9f7,
                            false);
                } else
                    s.renderUi(g, s == hovered ? (int) Math.floor(localX(s, mx)) : - 1000, s == hovered ? (int) Math.floor(localY(s,
                        my)) : - 1000, dt);
                drawGrip(g, s, s == hovered && grip(s, mx, my) || s == capture && gesture == RESIZE);
                g.flush();
            } finally {
                g.pose().popPose();
            }
        }
        if (dockPreview != null) {
            Rect r = dockPreview;
            g.flush();
            g.pose().pushPose();
            try {
                g.pose().translate(0, 0, 550);
                g.fill(r.x(), r.y(), r.right(), r.bottom(), 0x2b78a9f5);
                g.renderOutline(r.x(), r.y(), r.w(), r.h(), 0xff78a9f5);
                String label = previewSide == LEFT ? "왼쪽 도킹" : "오른쪽 도킹";
                g.fill(r.x() + 2, r.y() + 2, r.x() + Math.min(90, r.w() - 2), r.y() + 16, 0xff304965);
                g.drawString(Minecraft.getInstance().font, label, r.x() + 6, r.y() + 5, 0xffe4e8ef, false);
                g.flush();
            } finally {
                g.pose().popPose();
            }
        }
    }

    /** Common chrome for additional live inspectors. */
    static abstract class Panel extends ScaledScreen implements Window {
        final Editor editor;
        final FloatPosition position;
        final String caption;
        final int w, h;

        Panel(Editor editor, String key, String caption, int w, int h) {
            super(Component.literal(caption));
            this.editor = editor;
            this.position = new FloatPosition(key);
            this.caption = caption;
            this.w = w;
            this.h = h;
        }

        public FloatPosition position() {
            return position;
        }

        public int windowWidth() {
            return w;
        }

        public int windowHeight() {
            return h;
        }

        int left() {
            return position.x;
        }

        int top() {
            return position.y;
        }

        void btn(String t, int x, int y, int w, Runnable r) {
            addRenderableWidget(new StudioButton(t, x, y, w, 20, r));
        }

        @Override
        protected void init() {
            setupUi();
            position.clamp(width, height, w, h);
            if (!position.collapsed)
                build();
        }

        abstract void build();

        abstract void content(GuiGraphics g, int mx, int my, float d);

        @Override
        protected void renderUi(GuiGraphics g, int mx, int my, float d) {
            panel(g, left(), top(), w, position.collapsed ? 20 : h);
            floatingHeader(g, font, caption, position, w);
            if (!position.collapsed) {
                content(g, mx, my, d);
                renderControls(g, mx, my, d);
            }
        }

        @Override
        boolean clickUi(double x, double y, int b) {
            if (b == 0 && y >= top() && y < top() + 20 && x >= left() && x < left() + w) {
                if (x >= left() + w - 20)
                    onClose();
                else if (x >= left() + w - 40) {
                    position.collapsed = !position.collapsed;
                    position.save();
                    rebuildWidgets();
                } else if (x >= left() + w - 60) {
                    position.pinned = !position.pinned;
                    position.save();
                } else
                    position.start(x, y);
                return true;
            }
            return !position.collapsed && super.clickUi(x, y, b);
        }

        @Override
        boolean dragUi(double x, double y, int b, double dx, double dy) {
            if (b == 0 && position.moving) {
                int ox = position.x, oy = position.y;
                position.move(x, y, width, height, w, h);
                moveWidgets(position.x - ox, position.y - oy);
                return true;
            }
            return super.dragUi(x, y, b, dx, dy);
        }

        @Override
        boolean releaseUi(double x, double y, int b) {
            if (b == 0 && position.moving) {
                position.moving = false;
                position.save();
                return true;
            }
            return super.releaseUi(x, y, b);
        }

        @Override
        public void onClose() {
            editor.windows.close(this);
        }
    }

    static final class Inspector extends Panel {
        private final boolean text;
        private Element bound;
        private boolean boundLocked, syncing;
        private String boundType = "";
        private EditBox contentField;
        private boolean[] styles = new boolean[3];
        private final StudioButton[] styleButtons = new StudioButton[3];
        private final List<NumberRow> numbers = new ArrayList<>();

        private record NumberRow(EditBox field, IntSupplier read) {}

        Inspector(Editor e, boolean text) {
            super(e, text ? "character" : "transform", text ? "문자 편집" : "변형", 230, text ? 190 : 180);
            this.text = text;
        }

        private Element target() {
            var e = editor.selected;
            if (e == null || !editor.l.elements.contains(e) || text && !List.of("text", "button").contains(e.type))
                return null;
            return e;
        }

        private boolean writable() {
            return bound != null && bound == target() && !bound.locked;
        }

        private void edit(Runnable r) {
            if (!writable())
                return;
            editor.apply();
            editor.checkpoint();
            r.run();
            editor.refreshEditorWidgets();
        }

        @Override
        void build() {
            bound = target();
            boundLocked = bound != null && bound.locked;
            boundType = bound == null ? "" : bound.type;
            numbers.clear();
            contentField = null;
            java.util.Arrays.fill(styleButtons, null);
            if (bound == null || bound.locked)
                return;
            Element e = bound;
            int x = left() + 10, y = top();
            if (text) {
                contentField = new StudioField(font, x, y + 49, w - 20, 18, Component.literal("내용"));
                contentField.setMaxLength(512);
                contentField.setValue(e.value);
                contentField.setResponder(v -> {
                    if (!syncing && writable() && !Objects.equals(v, e.value))
                        edit(() -> e.value = v);
                });
                addRenderableWidget(contentField);
                number("크기 %", x, y + 77, () -> e.textScale, v -> e.textScale = v, 10, 800);
                number("자간", x, y + 104, () -> e.textSpacing, v -> e.textSpacing = v, - 2, 16);
                String[] labels = {
                    "굵게", "기울임", "밑줄"
                };
                Runnable[] actions = {
                    () -> e.textBold = !e.textBold, () -> e.textItalic = !e.textItalic, () -> e.textUnderline = !e.textUnderline
                };
                styles = new boolean[] {
                    e.textBold, e.textItalic, e.textUnderline
                };
                for (int i = 0; i < 3; i++) {
                    final int k = i;
                    styleButtons[i] = new StudioButton((styles[i] ? "✓ " : "") + labels[i], x + i * 71, y + 132, 68, 20,
                        () -> edit(actions[k]));
                    addRenderableWidget(styleButtons[i]);
                }
                btn("폰트", x, y + 160, 104, editor::openFonts);
                btn("글자 색상", x + 107, y + 160, 103, editor::openTextColor);
            } else {
                number("X", x, y + 47, () -> e.x, v -> e.x = v, - 4096, 4096);
                number("Y", x, y + 72, () -> e.y, v -> e.y = v, - 4096, 4096);
                number("W", x, y + 97, () -> e.w, v -> e.w = v, 1, 4096);
                number("H", x, y + 122, () -> e.h, v -> e.h = v, 1, 4096);
                number("각도", x, y + 147, () -> e.rotation, v -> e.rotation = v, - 180, 180);
            }
        }

        private void number(String label, int x, int y, IntSupplier getter, IntConsumer setter, int min, int max) {
            EditBox f = new StudioField(font, x + 72, y, 112, 18, Component.literal(label));
            f.setMaxLength(7);
            f.setValue(Integer.toString(getter.getAsInt()));
            f.setResponder(v -> {
                if (syncing || !writable())
                    return;
                try {
                    int n = Integer.parseInt(v);
                    if (n >= min && n <= max && n != getter.getAsInt())
                        edit(() -> setter.accept(n));
                } catch (NumberFormatException ignored) {}
            });
            addRenderableWidget(f);
            numbers.add(new NumberRow(f, getter));
            for (int dir : new int[] {
                1, - 1
            })
                addRenderableWidget(new StudioButton(dir == 1 ? "▲" : "▼", x + 187, y + (dir == 1 ? 0 : 9), 23, 9, () -> {
                    if (!writable())
                        return;
                    int n = Math.max(min, Math.min(max, getter.getAsInt() + dir * (hasShiftDown() ? 10 : 1)));
                    f.setValue(Integer.toString(n));
                }));
        }

        @Override
        void content(GuiGraphics g, int mx, int my, float d) {
            int x = left() + 10, y = top();
            if (bound == null || bound.locked) {
                g.drawString(font, bound == null ? (text ? "문자 또는 버튼을 선택하세요" : "요소를 선택하세요") : "잠긴 레이어입니다", x, y + 36, 0xffaab8c8);
                return;
            }
            String name = bound.layerName.isBlank() ? bound.value : bound.layerName;
            g.drawString(font, font.plainSubstrByWidth(name, w - 20), x, y + 25, 0xff9dc9ed, false);
            if (text) {
                g.drawString(font, "내용", x, y + 38, 0xffaab8c8, false);
                g.drawString(font, "크기 %", x, y + 82, 0xffaab8c8, false);
                g.drawString(font, "자간", x, y + 109, 0xffaab8c8, false);
            } else {
                String[] labels = {
                    "X", "Y", "너비", "높이", "각도"
                };
                for (int i = 0; i < labels.length; i++)
                    g.drawString(font, labels[i], x, y + 52 + i * 25, 0xffaab8c8, false);
            }
        }

        @Override
        public void tick() {
            if (position.collapsed)
                return;
            Element now = target();
            if (now != bound || (now != null && (now.locked != boundLocked || !now.type.equals(boundType)))) {
                setFocused(null);
                rebuildWidgets();
                return;
            }
            if (!writable())
                return;
            if (text) {
                boolean[] nowStyles = {
                    bound.textBold, bound.textItalic, bound.textUnderline
                };
                String[] labels = {
                    "굵게", "기울임", "밑줄"
                };
                for (int i = 0; i < 3; i++)
                    if (styleButtons[i] != null && styles[i] != nowStyles[i]) {
                        styles[i] = nowStyles[i];
                        styleButtons[i].setMessage(Component.literal((styles[i] ? "✓ " : "") + labels[i]));
                    }
            }
            syncing = true;
            try {
                if (contentField != null && !contentField.isFocused() && !contentField.getValue().equals(bound.value))
                    contentField.setValue(bound.value);
                for (var row : numbers)
                    if (!row.field.isFocused()) {
                        String v = Integer.toString(row.read.getAsInt());
                        if (!row.field.getValue().equals(v))
                            row.field.setValue(v);
                    }
            } finally {
                syncing = false;
            }
        }
    }
}
