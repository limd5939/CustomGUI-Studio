package dev.customgui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure logical-coordinate geometry for the floating workspace. */
final class DockGeometry {
    static final int FREE = 0, LEFT = 1, RIGHT = 2;
    static final int MIN_SCALE = 65, MAX_SCALE = 160, DEFAULT_SCALE = 100;
    static final int GAP = 5, CENTER_GAP = 48, SNAP = 20;

    record Rect(int x, int y, int w, int h) {
        int right() {
            return x + w;
        }

        int bottom() {
            return y + h;
        }

        boolean contains(double px, double py) {
            return px >= x && py >= y && px < right() && py < bottom();
        }
    }

    record Item(String key, int side, int order, int w, int h) {}

    private DockGeometry() {}

    static int percent(int p) {
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, p));
    }

    static int side(int n) {
        return n == LEFT || n == RIGHT ? n : FREE;
    }

    static double scale(int p, int width, int height, int baseW, int baseH) {
        // Resolution changes may temporarily fit the window below its requested minimum.
        return Math.max(0.01, Math.min(percent(p) / 100.0, Math.min(Math.max(1, width) / (double) Math.max(1, baseW), Math.max(1,
            height - 18) / (double) Math.max(1, baseH))));
    }

    static int scaled(int n, double scale) {
        return Math.max(1, (int) Math.ceil(n * scale - 1e-7));
    }

    static int clampX(int x, int width, int visualW) {
        return Math.max(0, Math.min(x, Math.max(0, width - visualW)));
    }

    static int clampY(int y, int height, int visualH) {
        int max = Math.max(0, height - visualH);
        return Math.max(Math.min(18, max), Math.min(y, max));
    }

    static double local(double screen, double origin, double scale) {
        return origin + (screen - origin) / scale;
    }

    static int draggedScale(double initial, double dx, double dy, int baseW, int baseH, boolean rightAnchored) {
        double projected = ((rightAnchored ? -dx : dx) * baseW + dy * baseH) / ((double) baseW * baseW + (double) baseH * baseH);
        return percent((int) Math.round((initial + projected) * 20) * 5);
    }

    static int target(Rect area, double x, double y) {
        if (area.w <= CENTER_GAP || area.h <= 0 || y < area.y - 12 || y > area.bottom() + 12)
            return FREE;
        boolean left = x <= area.x + SNAP, right = x >= area.right() - SNAP;
        if (left && right)
            return Math.abs(x - area.x) <= Math.abs(x - area.right()) ? LEFT : RIGHT;
        return left ? LEFT : right ? RIGHT : FREE;
    }

    /** Stable insertion order; never cover another docked panel or all of the canvas. */
    static Map<String, Rect> pack(Rect area, List<Item> items) {
        var sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparingInt(Item::order).thenComparing(Item::key));
        Map<String, Rect> placed = new LinkedHashMap<>();
        int leftWidth = 0, rightWidth = 0, leftY = area.y, rightY = area.y;
        for (var i : sorted) {
            if (i.w <= 0 || i.h <= 0 || side(i.side) == FREE)
                continue;
            int lw = i.side == LEFT ? Math.max(leftWidth, i.w) : leftWidth;
            int rw = i.side == RIGHT ? Math.max(rightWidth, i.w) : rightWidth;
            int y = i.side == LEFT ? leftY : rightY;
            if (lw + rw + CENTER_GAP > area.w || y + i.h > area.bottom())
                continue;
            int x = i.side == LEFT ? area.x : area.right() - i.w;
            placed.put(i.key, new Rect(x, y, i.w, i.h));
            leftWidth = lw;
            rightWidth = rw;
            if (i.side == LEFT)
                leftY = y + i.h + GAP;
            else
                rightY = y + i.h + GAP;
        }
        return placed;
    }
}
