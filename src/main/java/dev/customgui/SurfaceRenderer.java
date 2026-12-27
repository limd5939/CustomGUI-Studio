package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import static dev.customgui.Studio.Element;

final class SurfaceRenderer {
    static void draw(GuiGraphics g, Element e, int x, int y, int w, int h, boolean hover, boolean pressed, boolean disabled) {
        draw(g,e,x,y,w,h,hover,pressed,disabled,1);
    }

    static void draw(GuiGraphics g, Element e, int x, int y, int w, int h, boolean hover, boolean pressed, boolean disabled, double fade) {
        if (w <= 0 || h <= 0 || e.transparent || fade <= 0)
            return;
        if ("scroll".equals(e.type) && !e.scrollBackgroundHover) {
            hover = false;
            pressed = false;
        }
        var custom = DesignData.active(e, hover, pressed, disabled);
        if (custom != null) {
            DesignRenderer.box(g,x,y,w,h,custom.radius,(int)Math.round(custom.opacity*fade),custom.stroke,custom.shadow,custom.color,custom.border,custom.gradient,custom.image);
            return;
        }
        if (e.surfaceOpacity <= 0)
            return;
        if ("scroll".equals(e.type) && png(g, e.scrollBackgroundImage, x, y, w, h, e.surfaceOpacity))
            return;
        var p = SurfaceStyle.paint(e, hover, pressed, disabled);
        if (p.legacy()) {
            g.fill(x, y, x + w, y + h, MotionPaint.alpha(p.fill(),fade));
            return;
        }
        if (w < 4 || h < 4 || e.surfaceOpacity < 100) {
            EditorTheme.rounded(g, x, y, w, h, p.radius(), MotionPaint.alpha(p.fill(),fade));
            return;
        }
        EditorTheme.rounded(g, x, y, w, h, p.radius(), MotionPaint.alpha(p.border(),fade));
        EditorTheme.rounded(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, p.radius() - 1), MotionPaint.alpha(p.fill(),fade));
    }

    static boolean png(GuiGraphics g, String name, int x, int y, int w, int h, int opacity) {
        if (!ScrollSkin.png(name) || w <= 0 || h <= 0)
            return false;
        if (opacity <= 0)
            return true;
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        g.setColor(1f, 1f, 1f, SurfaceStyle.limit(opacity, 0, 100) / 100f);
        try {
            return MediaCache.draw(g, name, x, y, w, h);
        } finally {
            g.flush();
            g.setColor(1, 1, 1, 1);
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        }
    }

    static void bar(GuiGraphics g, Element e, ScrollScene.Bar bar) {
        if (bar == null)
            return;
        var t = bar.track();
        var k = bar.thumb();
        int radius = SurfaceStyle.limit(e.scrollBarRadius, 0, 10);
        int track = SurfaceStyle.alpha(SurfaceStyle.rgb(e.scrollTrackColor, 0x20252d), e.scrollTrackOpacity);
        int thumb = SurfaceStyle.alpha(bar.maximum() <= 0 ? 0x505966 : SurfaceStyle.rgb(e.scrollThumbColor, 0x839dba), e.scrollThumbOpacity);
        if (!png(g, e.scrollTrackImage, t.x(), t.y(), t.w(), t.h(), e.scrollTrackOpacity))
            EditorTheme.rounded(g, t.x(), t.y(), t.w(), t.h(), radius, track);
        // Only inset the visual on its cross axis; keep the original drag/hit geometry.
        int inset = bar.vertical() ? (k.w() >= 5 ? 1 : 0) : (k.h() >= 5 ? 1 : 0);
        if (png(g, e.scrollThumbImage, k.x(), k.y(), k.w(), k.h(), e.scrollThumbOpacity))
            return;
        EditorTheme.rounded(g, k.x() + (bar.vertical() ? inset : 0), k.y() + (bar.vertical() ? 0 : inset), k.w() - (bar.vertical() ? 2 * inset : 0),
            k.h() - (bar.vertical() ? 0 : 2 * inset), radius, thumb);
    }
}
