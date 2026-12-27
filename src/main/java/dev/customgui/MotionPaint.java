package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.BooleanSupplier;

/** Explicit alpha composition avoids leaking shader state to the next element. */
final class MotionPaint {
    static int alpha(int argb,double factor) {
        return ((int)Math.round((argb >>> 24) * ElementMotion.clamp(factor,0,1)) << 24) | (argb & 0xffffff);
    }
    static boolean texture(GuiGraphics g,double opacity,BooleanSupplier render) {
        if(opacity>=.9999) return render.getAsBoolean();
        g.flush(); RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
        g.setColor(1,1,1,(float)opacity);
        try { return render.getAsBoolean(); }
        finally { g.flush(); g.setColor(1,1,1,1); RenderSystem.disableBlend(); }
    }
}
