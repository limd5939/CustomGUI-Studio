package dev.customgui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

final class GifTexture {
    final java.util.List<GifData.Frame> frames;
    final DynamicTexture texture;
    final ResourceLocation id;
    final long start = System.nanoTime();
    final long duration;
    int last = - 1;
    int[] pixels;
    final long[] ends;

    GifTexture(byte[] bytes) throws java.io.IOException {
        this(GifData.decode(bytes));
    }

    GifTexture(java.util.List<GifData.Frame> decoded) {
        frames = decoded;
        var first = frames.get(0).image();
        texture = new DynamicTexture(new NativeImage(first.getWidth(), first.getHeight(), false));
        id = Minecraft.getInstance().getTextureManager().register("customgui_gif", texture);
        ends = new long[frames.size()];
        long sum = 0;
        for (int i = 0; i < ends.length; i++)
            ends[i] = sum += frames.get(i).delay();
        duration = sum;
    }

    void draw(GuiGraphics g, int x, int y, int w, int h) {
        long t = ((System.nanoTime() - start) / 1_000_000) % duration;
        drawAt(g, x, y, w, h, t);
    }

    void drawAt(GuiGraphics g, int x, int y, int w, int h, long t) {
        int lo = 0, hi = ends.length - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (t < ends[mid])
                hi = mid;
            else
                lo = mid + 1;
        }
        int i = lo;
        if (i != last) {
            g.flush();
            var im = frames.get(i).image();
            var n = texture.getPixels();
            pixels = im.getRGB(0, 0, im.getWidth(), im.getHeight(), pixels, 0, im.getWidth());
            for (int yy = 0; yy < im.getHeight(); yy++)
                for (int xx = 0; xx < im.getWidth(); xx++) {
                    int c = pixels[yy * im.getWidth() + xx];
                    n.setPixelRGBA(xx, yy, (c & 0xff00ff00) | ((c & 0xff) << 16) | ((c >>> 16) & 0xff));
                }
            texture.upload();
            last = i;
        }
        g.blit(id, x, y, 0, 0, w, h, w, h);
    }

    void close() {
        Minecraft.getInstance().getTextureManager().release(id);
    }
}
