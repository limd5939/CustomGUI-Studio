package dev.customgui;

import java.util.*;
import java.util.concurrent.*;
import java.nio.file.*;
import java.io.*;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

// All GPU operations and cache map access are on the client thread.
final class MediaCache {
    static final ExecutorService IO = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "CustomGUI media");
        t.setDaemon(true);
        return t;
    });
    static final Map<String, Entry> entries = new LinkedHashMap<>(16, .75f, true);

    static final class Data {
        NativeImage png;
        List<GifData.Frame> gif;
        int w, h;
    }

    static final class Entry {
        CompletableFuture<Data> future;
        ResourceLocation id;
        GifTexture gif;
        String error;
        int w, h;
        long used = System.nanoTime();
        long bytes;
        String name;
    }

    static Entry get(String name, boolean thumb) {
        final Path workspace = ClientWorkspace.root();
        String key = (thumb ? "T:" : "F:") + workspace.resolve("textures").resolve(name);
        Entry e = entries.get(key);
        if (e != null) {
            e.used = System.nanoTime();
            return e;
        }
        e = new Entry();
        e.name = name;
        entries.put(key, e);
        e.future = CompletableFuture.supplyAsync(() -> {
            try {
                Sync.png(name);
                Path p = workspace.resolve("textures").resolve(name);
                if (Files.size(p) > MediaLimits.limit(name))
                    throw new IOException("파일 크기 초과");
                Data d = new Data();
                if (name.endsWith(".mp4")) {
                    d.png = VideoTexture.image(VideoDecoder.thumbnail(p));
                    d.w = VideoDecoder.W;
                    d.h = VideoDecoder.H;
                    return d;
                }
                byte[] b = Files.readAllBytes(p);
                if (name.endsWith(".gif") && !thumb) {
                    d.gif = GifData.decode(b);
                    d.w = d.gif.get(0).image().getWidth();
                    d.h = d.gif.get(0).image().getHeight();
                } else if (thumb) {
                    try (var in = javax.imageio.ImageIO.createImageInputStream(new ByteArrayInputStream(b))) {
                        var readers = javax.imageio.ImageIO.getImageReaders(in);
                        if (!readers.hasNext())
                            throw new IOException("이미지 형식 오류");
                        var r = readers.next();
                        try {
                            r.setInput(in);
                            d.w = r.getWidth(0);
                            d.h = r.getHeight(0);
                            if (d.w > 4096 || d.h > 4096)
                                throw new IOException("이미지 크기 초과");
                            var im = GifData.resize(r.read(0), Math.min(80, d.w), Math.min(56, d.h));
                            d.png = new NativeImage(im.getWidth(), im.getHeight(), false);
                            for (int y = 0; y < im.getHeight(); y++)
                                for (int x = 0; x < im.getWidth(); x++) {
                                    int c = im.getRGB(x, y);
                                    d.png.setPixelRGBA(x, y, (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255));
                                }
                        } finally {
                            r.dispose();
                        }
                    }
                } else {
                    if (b.length < 24)
                        throw new IOException("PNG 오류");
                    var header = java.nio.ByteBuffer.wrap(b);
                    int pw = header.getInt(16), ph = header.getInt(20);
                    if (pw < 1 || ph < 1 || pw > 4096 || ph > 4096)
                        throw new IOException("PNG 크기 초과");
                    d.png = NativeImage.read(new ByteArrayInputStream(b));
                    d.w = d.png.getWidth();
                    d.h = d.png.getHeight();
                    if (d.w > 4096 || d.h > 4096) {
                        d.png.close();
                        throw new IOException("이미지 크기 초과");
                    }
                }
                return d;
            } catch (Exception ex) {
                throw new CompletionException(ex);
            }
        }, IO);
        return e;
    }

    static void pump() {
        int budget = 2;
        long total = 0;
        long now = System.nanoTime();
        for (Entry e : entries.values()) {
            total += e.bytes;
            if (budget <= 0 || e.future == null || !e.future.isDone())
                continue;
            budget--;
            try {
                Data d = e.future.join();
                e.w = d.w;
                e.h = d.h;
                if (d.gif != null) {
                    e.gif = new GifTexture(d.gif);
                    e.bytes = (long) d.w * d.h * 4 * (d.gif.size() + 1);
                } else {
                    e.id = Minecraft.getInstance().getTextureManager().register("customgui_cache", new DynamicTexture(d.png));
                    e.bytes = (long) d.png.getWidth() * d.png.getHeight() * 4;
                }
                total += e.bytes;
            } catch (Exception ex) {
                e.error = String.valueOf(ex.getCause() == null ? ex.getMessage() : ex.getCause().getMessage());
            }
            e.future = null;
        }
        if (total > 192L * 1024 * 1024 || entries.size() > 512) {
            var it = entries.entrySet().iterator();
            while (it.hasNext() && (total > 192L * 1024 * 1024 || entries.size()>512)) {
                Entry e = it.next().getValue();
                if (e.future != null || now - e.used < (entries.size()>512 ? 5_000_000_000L : 30_000_000_000L))
                    continue;
                total -= e.bytes;
                close(e);
                it.remove();
            }
        }
    }

    static void refreshLocal() {
        var it = entries.entrySet().iterator();
        while (it.hasNext()) {
            var item = it.next();
            if (AssetNames.internal(item.getValue().name))
                continue;
            Entry e = item.getValue();
            if (e.future != null)
                e.future.thenAccept(d -> {
                    if (d.png != null) d.png.close();
                    if (d.gif != null) for(var frame:d.gif)frame.image().flush();
                });
            close(e);
            it.remove();
        }
    }

    static void close(Entry e) {
        if (e.gif != null)
            e.gif.close();
        if (e.id != null)
            Minecraft.getInstance().getTextureManager().release(e.id);
    }

    static boolean draw(GuiGraphics g, String name, int x, int y, int w, int h) {
        if (name.isBlank())
            return false;
        Entry e = get(name, false);
        if (e.gif != null) {
            e.gif.draw(g, x, y, w, h);
            return true;
        }
        if (e.id != null) {
            g.blit(e.id, x, y, 0, 0, w, h, w, h);
            return true;
        }
        return false;
    }

    // Sample a subregion of the full-size image, rather than scaling the entire image into the fill.
    static boolean drawRegion(GuiGraphics g, String name, int x, int y, int w, int h, int rx, int ry, int rw, int rh) {
        if (name == null || name.isBlank() || !name.endsWith(".png") || rw <= 0 || rh <= 0)
            return false;
        Entry e = get(name, false);
        if (e.id == null)
            return false;
        g.blit(e.id, x + rx, y + ry, rx, ry, rw, rh, w, h);
        return true;
    }

    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = "customgui", value = net.minecraftforge.api.distmarker.Dist.CLIENT)
    public static class Events {
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void tick(net.minecraftforge.event.TickEvent.ClientTickEvent e) {
            if (e.phase == net.minecraftforge.event.TickEvent.Phase.END) {
                pump();
                VideoTexture.tick();
            }
        }
    }
}
