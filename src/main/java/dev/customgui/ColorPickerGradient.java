package dev.customgui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** The saturation/value mask and hue strip are ordinary, cached resource textures. */
final class ColorPickerGradient {
    private static final ResourceLocation SV_MASK = new ResourceLocation("customgui", "textures/gui/color_sv_mask.png");
    private static final ResourceLocation HUE_STRIP = new ResourceLocation("customgui", "textures/gui/color_hue_strip.png");

    private ColorPickerGradient() {}

    static void draw(GuiGraphics g, int x, int y, float hue) {
        // HSV: rgb = V * (1-S) + (V*S) * pureHue.
        // The precomputed grayscale/alpha mask supplies the first term and
        // attenuates the hue-colored background by exactly the second term.
        g.fill(x, y, x + 144, y + 112, java.awt.Color.HSBtoRGB(hue, 1f, 1f));
        g.flush();
        // ensure the solid background is rendered before the alpha mask
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            g.setColor(1f, 1f, 1f, 1f);
            g.blit(SV_MASK, x, y, 0, 0, 144, 112, 144, 112);
            g.blit(HUE_STRIP, x + 150, y, 0, 0, 14, 112, 14, 112);
            g.flush();
        } finally {
            g.setColor(1f, 1f, 1f, 1f);
            RenderSystem.disableBlend();
        }
    }
}
