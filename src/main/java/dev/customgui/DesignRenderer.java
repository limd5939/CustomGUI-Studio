package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import static dev.customgui.SurfaceStyle.*;

final class DesignRenderer {
    static void draw(GuiGraphics g, DesignData.State s, int x, int y, int w, int h) {
        box(g, x, y, w, h, s.radius, s.opacity, s.stroke, s.shadow, s.color, s.border, s.gradient, s.image);
    }

    static void box(GuiGraphics g, int x, int y, int w, int h, int radius, int opacity, int stroke, int shadow, String color,
        String border, String gradient, String image) {
        if (w <= 0 || h <= 0 || opacity <= 0)
            return;
        int r = limit(radius, 0, 24), o = limit(opacity, 0, 100), b = limit(stroke, 0, Math.min(5, Math.min(w, h) / 2));
        int base = rgb(color, 0x273341), edge = rgb(border, 0x465c71);
        if (shadow > 0)
            EditorTheme.rounded(g, x + 1, y + limit(shadow, 1, 5), w, h, r, alpha(0, Math.min(35, o)));
        if (SurfaceRenderer.png(g, image, x, y, w, h, o))
            return;
        if (b > 0)
            EditorTheme.rounded(g, x, y, w, h, r, alpha(edge, o));
        x += b;
        y += b;
        w -= 2 * b;
        h -= 2 * b;
        r = Math.max(0, r - b);
        if (w <= 0 || h <= 0)
            return;
        if (gradient == null || gradient.isBlank()) {
            EditorTheme.rounded(g, x, y, w, h, r, alpha(base, o));
            return;
        }
        int end = rgb(gradient, base);
        r = Math.min(r, Math.min(w, h) / 2);
        // Bounded vertical strips; preserve rounded silhouette without per-pixel loops.
        int bands = Math.min(64, h);
        for (int i = 0; i < bands; i++) {
            int a = i * h / bands, z = (i + 1) * h / bands;
            double mid = (a + z) * .5;
            double d = Math.max(0, Math.max(r - mid, mid - (h - r)));
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - d * d)));
            if (w > 2 * inset)
                g.fill(x + inset, y + a, x + w - inset, y + z, alpha(mix(base, end, bands == 1 ? 0 : i * 100 / (bands - 1)),
                    o));
        }
    }
}
