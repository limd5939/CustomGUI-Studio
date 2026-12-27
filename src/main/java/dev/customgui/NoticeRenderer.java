package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;

final class NoticeRenderer {
    static void draw(GuiGraphics g, Font font, NoticeStyle s, String msg, int width, int height) {
        if (msg == null || msg.isBlank() || !s.enabled || width < 24 || height < 24) return;
        float scale = Math.min(s.scale / 100f, Math.max(.5f, (height - 16f) / font.lineHeight));
        int available = Math.max(1, (int)((width - 26) / scale));
        msg = font.plainSubstrByWidth(msg, available);
        int w = Math.min(width - 4, (int)Math.ceil(font.width(msg) * scale) + 18);
        int h = Math.max(21, (int)Math.ceil(font.lineHeight * scale) + 12);
        int x = Math.max(2, Math.min(width - w - 2, (width - w) / 2 + s.offsetX));
        int y0 = switch (s.anchor) { case "top" -> 10; case "center" -> (height - h) / 2; default -> height - h - 11; };
        int y = Math.max(2, Math.min(height - h - 2, y0 + s.offsetY));
        g.pose().pushPose();
        try {
            g.pose().translate(0, 0, 300);
            if (s.opacity > 0) EditorTheme.rounded(g, x, y, w, h, s.radius,
                SurfaceStyle.alpha(SurfaceStyle.rgb(s.background, 0x23303e), s.opacity));
            g.pose().translate(x + w / 2.0, y + (h - font.lineHeight * scale) / 2.0, 0);
            g.pose().scale(scale, scale, 1);
            g.drawCenteredString(font, msg, 0, 0, 0xff000000 | SurfaceStyle.rgb(s.foreground, 0xe2efff));
        } finally { g.pose().popPose(); }
    }
}
