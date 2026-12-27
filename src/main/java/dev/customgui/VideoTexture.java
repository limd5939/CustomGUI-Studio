package dev.customgui;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

final class VideoTexture {
    enum Mode {
        PLAY, PAUSE, STOP
    }

    static final Map<Object, Mode> modes = new IdentityHashMap<>();
    static Object modeScreen;
    static final Map<Object, Double> offsets = new IdentityHashMap<>();
    static final Map<Path, CompletableFuture<Double>> durations = new ConcurrentHashMap<>();

    static double duration(Studio.Element e) {
        Path p = Studio.texture(e.value);
        return durations.computeIfAbsent(p, k -> CompletableFuture.supplyAsync(() -> probe(k))).getNow(0.0);
    }

    static double probe(Path p) {
        try {
            Process proc = new ProcessBuilder(BundledFFmpeg.resolve(), "-nostdin", "-hide_banner", "-protocol_whitelist",
                "file,pipe", "-f", "mov", "-i", p.toAbsolutePath().toString()).redirectErrorStream(true).start();
            try {
                String out = new String(proc.getInputStream().readNBytes(65536));
                var m = java.util.regex.Pattern.compile("Duration: (\\d+):(\\d+):(\\d+(?:\\.\\d+)?)").matcher(out);
                if (m.find())
                    return Double.parseDouble(m.group(1)) * 3600 + Double.parseDouble(m.group(2)) * 60 + Double.parseDouble(m.group(3));
            } finally {
                proc.destroyForcibly();
            }
        } catch (Exception ignored) {}
        return 0;
    }

    static double position(Studio.Element e) {
        VideoTexture v = active.get(e);
        double d = duration(e), t = offsets.getOrDefault(e, 0.0);
        if (v != null) {
            t = v.offset + v.frameIndex / (double) v.fps;
            if (v.loop && d > 0)
                t %= d;
        }
        return d > 0 ? Math.min(d, t) : t;
    }

    static void seek(Studio.Element e, double seconds) {
        syncScreen();
        double d = duration(e);
        if (d <= 0 || !e.allowSeek)
            return;
        Mode m = modes.getOrDefault(e, e.mediaAuto ? Mode.PLAY : Mode.STOP);
        VideoTexture v = active.remove(e);
        if (v != null) {
            if (v.id != null) {
                VideoTexture old = held.put(e, v);
                if (old != null)
                    old.close();
                v.used = System.nanoTime();
                v.stopDecode();
            } else
                v.close();
        }
        offsets.put(e, Math.max(0, Math.min(Math.max(0, d - 0.1), seconds)));
        modes.put(e, m == Mode.PLAY ? Mode.PLAY : Mode.PAUSE);
    }

    static final Map<Object, VideoTexture> held = new IdentityHashMap<>();
    static final Map<Object, Integer> volumes = new IdentityHashMap<>();
    static final Map<Object, Boolean> mutes = new IdentityHashMap<>();

    static int volume(Studio.Element e) {
        syncScreen();
        return volumes.computeIfAbsent(e, k -> VolumePrefs.get(e).volume());
    }

    static boolean muted(Studio.Element e) {
        syncScreen();
        return mutes.computeIfAbsent(e, k -> VolumePrefs.get(e).mute());
    }

    static void adjust(Studio.Element e, String action, int amount) {
        if (action.startsWith("volume_") && !e.allowVolume || !action.startsWith("volume_") && !e.allowMute)
            return;
        int v = volume(e);
        boolean m = muted(e);
        switch (action) {
            case "mute" -> m = true;
            case "unmute" -> m = false;
            case "mute_toggle" -> m = !m;
            case "volume_up" -> v += amount;
            case "volume_down" -> v -= amount;
            case "volume_set" -> v = amount;
            default -> {
                return;
            }
        }
        v = Math.max(0, Math.min(100, v));
        volumes.put(e, v);
        mutes.put(e, m);
        VolumePrefs.save(e, v, m);
        VideoTexture t = active.get(e);
        if (t != null && t.audio != null)
            t.audio.setVolume(m ? 0 : v);
    }

    static void syncScreen() {
        Object current = Minecraft.getInstance().screen;
        VolumePrefs.sync();
        if (modeScreen != current) {
            for (var v : held.values())
                v.close();
            held.clear();
            modes.clear();
            offsets.clear();
            volumes.clear();
            mutes.clear();
            modeScreen = current;
        }
    }

    static boolean finished(Object key) {
        VideoTexture v = active.get(key);
        return v != null && !v.loop && v.done && v.frames.isEmpty();
    }

    static boolean isPlaying(Object key, boolean auto) {
        syncScreen();
        VideoTexture v = active.get(key);
        return modes.getOrDefault(key, auto ? Mode.PLAY : Mode.STOP) == Mode.PLAY && (v == null || v.loop || !v.done || !v.frames.isEmpty());
    }

    static void control(Object key, Mode mode, boolean restart) {
        syncScreen();
        if (key instanceof Studio.Element e && (restart && !e.allowRestart || mode == Mode.PAUSE && !e.allowPause || mode == Mode.STOP && !e.allowStop))
            return;
        VideoTexture v = active.get(key);
        if (restart || mode == Mode.STOP) {
            offsets.remove(key);
            VideoTexture old = held.remove(key);
            if (old != null)
                old.close();
            if (v != null) {
                v.close();
                active.remove(key);
            }
        } else if (v != null) {
            long now = System.nanoTime();
            if (mode == Mode.PAUSE && v.pauseStart == 0)
                v.pauseStart = now;
            else if (mode == Mode.PLAY && v.pauseStart != 0) {
                v.clockStart += now - v.pauseStart;
                v.pauseStart = 0;
            }
            if (v.audio != null)
                v.audio.pause(mode == Mode.PAUSE);
        }
        modes.put(key, mode);
    }

    static final Map<Object, VideoTexture> active = new IdentityHashMap<>();
    final double offset;
    final Path path;
    final boolean loop;
    final int speed, volume, vw, vh, fps;
    VideoAudio audio;
    final Object screen;
    final ArrayBlockingQueue<byte[]> frames = new ArrayBlockingQueue<>(2);
    volatile boolean closed, done;
    volatile Process process;
    volatile String error;
    long used = System.nanoTime(), next, clockStart, pauseStart, frameIndex, lastAudioTime;
    DynamicTexture texture;
    ResourceLocation id;

    VideoTexture(Path p, boolean loop, int speed, int volume, Object screen, int quality, int fps, double offset) {
        this.offset = offset;
        this.vh = quality;
        this.vw = quality * 16 / 9;
        this.fps = fps;
        this.path = p;
        this.loop = loop;
        this.speed = speed;
        this.volume = volume;
        this.screen = screen;
        Thread t = new Thread(this::decode, "CustomGUI MP4");
        t.setDaemon(true);
        t.start();
    }

    void decode() {
        try {
            double start = offset;
            do {
                Process p = VideoDecoder.open(path, false, vw, vh, fps, start);
                start = 0;
                process = p;
                if (closed) {
                    p.destroyForcibly();
                    return;
                }
                boolean any = false;
                try (var in = p.getInputStream()) {
                    byte[] b;
                    while (!closed && (b = VideoDecoder.frame(in, vw, vh)) != null) {
                        any = true;
                        while (!closed && !frames.offer(b, 100, TimeUnit.MILLISECONDS)) {}
                    }
                } finally {
                    p.destroyForcibly();
                    process = null;
                }
                if (!any)
                    throw new java.io.IOException("MP4 디코딩 실패");
            } while (loop && !closed);
        } catch (Exception e) {
            if (!closed)
                error = e.getMessage();
        } finally {
            done = true;
        }
    }

    static NativeImage image(byte[] b) {
        NativeImage n = new NativeImage(VideoDecoder.W, VideoDecoder.H, false);
        copy(n, b);
        return n;
    }

    static void copy(NativeImage n, byte[] b) {
        for (int y = 0, i = 0; y < n.getHeight(); y++)
            for (int x = 0; x < n.getWidth(); x++, i += 4)
                n.setPixelRGBA(x, y, (b[i] & 255) | ((b[i + 1] & 255) << 8) | ((b[i + 2] & 255) << 16) | ((b[i + 3] & 255) << 24));
    }

    static boolean draw(GuiGraphics g, Object key, String name, boolean auto, boolean loop, int speed, int volume, int quality,
        int fps, int x, int y, int w, int h) {
        quality = quality == 1080 ? 1080 : quality == 720 ? 720 : quality == 480 ? 480 : 360;
        fps = fps == 60 ? 60 : fps == 24 ? 24 : fps == 15 ? 15 : 30;
        syncScreen();
        Mode mode = modes.getOrDefault(key, auto ? Mode.PLAY : Mode.STOP);
        if (mode == Mode.STOP)
            return MediaCache.draw(g, name, x, y, w, h);
        Object screen = Minecraft.getInstance().screen;
        Path p = Studio.texture(name);
        VideoTexture v = active.get(key);
        if (v != null && (!v.path.equals(p) || v.screen != screen || v.loop != loop || v.speed != speed || v.vh != quality || v.fps != fps)) {
            v.close();
            active.remove(key);
            v = null;
        }
        if (v == null && mode == Mode.PAUSE && !offsets.containsKey(key))
            return MediaCache.draw(g, name, x, y, w, h);
        if (v == null) {
            try {
                MediaLimits.checkVideo(p);
            } catch (java.io.IOException ex) {
                g.drawString(Minecraft.getInstance().font, ex.getMessage(), x, y, 0xffff5555);
                return true;
            }
            if (active.size() >= 2)
                return MediaCache.draw(g, name, x, y, w, h);
            v = new VideoTexture(p, loop, speed, volume, screen, quality, fps, offsets.getOrDefault(key, 0.0));
            active.put(key, v);
        }
        if (v.audio != null)
            v.audio.setVolume(volume);
        v.used = System.nanoTime();
        if (v.error != null) {
            VideoTexture old = held.remove(key);
            if (old != null)
                old.close();
            g.drawString(Minecraft.getInstance().font, "MP4: FFmpeg / 파일 확인", x, y, 0xffff5555);
            return true;
        }
        if (mode == Mode.PLAY || v.texture == null) {
            long period = 1_000_000_000L * 100 / (v.fps * Math.max(25, Math.min(100, speed)));
            if (v.texture == null) {
                byte[] first = v.frames.poll();
                if (first != null) {
                    g.flush();
                    VideoTexture old = held.remove(key);
                    if (old != null && old.texture != null && old.vw == v.vw && old.vh == v.vh) {
                        v.texture = old.texture;
                        v.id = old.id;
                        old.texture = null;
                        old.id = null;
                        copy(v.texture.getPixels(), first);
                        v.texture.upload();
                    } else {
                        NativeImage ni = new NativeImage(v.vw, v.vh, false);
                        copy(ni, first);
                        v.texture = new DynamicTexture(ni);
                        v.id = Minecraft.getInstance().getTextureManager().register("customgui_video", v.texture);
                    }
                    if (old != null)
                        old.close();
                    v.clockStart = System.nanoTime();
                    v.audio = new VideoAudio(p, speed, volume, loop, v.offset);
                    if (mode == Mode.PAUSE) {
                        v.pauseStart = System.nanoTime();
                        v.audio.pause(true);
                    }
                }
            } else {
                long now = System.nanoTime();
                long elapsed;
                if (v.audio != null && !v.audio.finished) {
                    elapsed = Math.max(v.lastAudioTime, v.audio.playedNanos());
                    v.lastAudioTime = elapsed;
                    v.clockStart = now - elapsed;
                } else {
                    elapsed = Math.max(v.lastAudioTime, now - v.clockStart);
                }
                long target = elapsed / period;
                byte[] latest = null;
                for (int skip = 0; skip < 8 && v.frameIndex < target; skip++) {
                    byte[] b = v.frames.poll();
                    if (b == null)
                        break;
                    latest = b;
                    v.frameIndex++;
                    if (key instanceof Studio.Element e)
                        WatchEvents.frame(e, v.offset + (v.frameIndex - 1) / (double) v.fps, v.offset + v.frameIndex / (double) v.fps,
                            v.loop);
                }
                if (latest != null) {
                    g.flush();
                    copy(v.texture.getPixels(), latest);
                    v.texture.upload();
                }
            }
        }
        if (v.id == null) {
            VideoTexture old = held.get(key);
            if (old != null && old.id != null) {
                g.blit(old.id, x, y, 0, 0, w, h, w, h);
                if (key instanceof Studio.Element e && e.seekNotice)
                    g.drawCenteredString(Minecraft.getInstance().font, "영상 이동 중...", x + w / 2, y + h / 2, 0xffffffff);
                return true;
            }
            return MediaCache.draw(g, name, x, y, w, h);
        }
        g.blit(v.id, x, y, 0, 0, w, h, w, h);
        return true;
    }

    static void tick() {
        syncScreen();
        WatchEvents.tick();
        long now = System.nanoTime();
        var hi = held.values().iterator();
        while (hi.hasNext()) {
            var h = hi.next();
            if (h.screen != Minecraft.getInstance().screen || now - h.used > 10_000_000_000L) {
                h.close();
                hi.remove();
            }
        }
        var it = active.values().iterator();
        while (it.hasNext()) {
            var v = it.next();
            if (v.screen != Minecraft.getInstance().screen || now - v.used > 500_000_000L) {
                v.close();
                it.remove();
            }
        }
    }

    static void clear() {
        for (var v : held.values())
            v.close();
        held.clear();
        for (var v : active.values())
            v.close();
        active.clear();
        modes.clear();
        offsets.clear();
        volumes.clear();
        mutes.clear();
    }

    void stopDecode() {
        closed = true;
        if (audio != null)
            audio.close();
        Process p = process;
        if (p != null)
            p.destroyForcibly();
        frames.clear();
    }

    void close() {
        stopDecode();
        if (id != null)
            Minecraft.getInstance().getTextureManager().release(id);
    }
}
