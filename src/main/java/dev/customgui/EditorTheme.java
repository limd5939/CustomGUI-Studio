package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;

/** Shared editor chrome. Coordinates remain in logical editor units. */
final class EditorTheme {
    static final int WORKSPACE = 0xff191b20, PANEL = 0xff292c32, HEADER = 0xff343840;
    static final int BORDER = 0xff414650, FIELD = 0xff202329, ACCENT = 0xff78a9f5;
    static final int SELECTED = 0xff344c70, TEXT = 0xffe4e8ef, MUTED = 0xffa1a9b6;

    private EditorTheme() {}

    static void button(GuiGraphics g, int x, int y, int w, int h, int bg, boolean focus) {
        rounded(g, x, y, w, h, 4, focus ? ACCENT : BORDER);
        rounded(g, x + 1, y + 1, w - 2, h - 2, 3, bg);
    }

    // Cached supersampled corner masks. Only four small textured quads per rounded rect.
    private static final java.util.Map<Integer, net.minecraft.resources.ResourceLocation> corners = new java.util.HashMap<>();

    private static net.minecraft.resources.ResourceLocation corner(int r) {
        return corners.computeIfAbsent(r, k -> {
            int n = k * 8;
            var image = new com.mojang.blaze3d.platform.NativeImage(n * 2, n * 2, false);
            for (int y = 0; y < n * 2; y++)
                for (int x = 0; x < n * 2; x++) {
                    double d = Math.hypot(x + .5 - n, y + .5 - n);
                    int alpha = (int) Math.round(255 * Math.max(0, Math.min(1, n + .5 - d)));
                    image.setPixelRGBA(x, y, (alpha << 24) | 0xffffff);
                }
            var texture = new net.minecraft.client.renderer.texture.DynamicTexture(image);
            texture.setFilter(true, false);
            return net.minecraft.client.Minecraft.getInstance().getTextureManager().register("customgui_round_" + k, texture);
        });
    }

    static void rounded(GuiGraphics g, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0)
            return;
        int r = Math.min(radius, Math.min(w, h) / 2);
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x + r, y, x + w - r, y + h, color);
        g.fill(x, y + r, x + r, y + h - r, color);
        g.fill(x + w - r, y + r, x + w, y + h - r, color);
        var id = corner(r);
        int n = r * 8;
        g.flush();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        g.setColor(((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f, ((color >>> 24) & 255) / 255f);
        try {
            g.blit(id, x, y, r, r, 0f, 0f, n, n, n * 2, n * 2);
            g.blit(id, x + w - r, y, r, r, (float) n, 0f, n, n, n * 2, n * 2);
            g.blit(id, x, y + h - r, r, r, 0f, (float) n, n, n, n * 2, n * 2);
            g.blit(id, x + w - r, y + h - r, r, r, (float) n, (float) n, n, n, n * 2, n * 2);
        } finally {
            g.setColor(1, 1, 1, 1);
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        }
    }

    static int approach(int from, int to, double f) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = (from >>> shift) & 255, b = (to >>> shift) & 255;
            int d = b - a;
            int step = (int) Math.round(d * f);
            if (step == 0 && d != 0 && f > 0)
                step = Integer.signum(d);
            out |= (a + step) << shift;
        }
        return out;
    }

    static void popup(GuiGraphics g, int x, int y, int w, int h, boolean shadow) {
        if (shadow) {
            rounded(g, x - 2, y + 2, w + 4, h + 4, 8, 0x22000000);
            rounded(g, x - 1, y + 2, w + 2, h + 2, 7, 0x33000000);
        }
        rounded(g, x, y, w, h, 6, 0xff46505e);
        rounded(g, x + 1, y + 1, w - 2, h - 2, 5, 0xff252932);
    }

    static void insertion(GuiGraphics g, int x, int y, int right) {
        g.fill(x, y - 1, right, y + 1, ACCENT);
        g.fill(x, y - 3, x + 4, y + 3, ACCENT);
    }

    static void artboard(GuiGraphics g, int w, int h) {
        g.renderOutline(- 1, - 1, w + 2, h + 2, 0xff626975);
    }
}
