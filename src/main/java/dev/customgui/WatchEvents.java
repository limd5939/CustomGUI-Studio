package dev.customgui;

import java.util.*;
import java.nio.file.*;
import net.minecraft.client.Minecraft;

final class WatchEvents {
    static final class Record {
        final BitSet bins = new BitSet();
        boolean fired;
    }

    static final Map<String, Record> session = new HashMap<>();
    static final Map<Studio.Element, Record> local = new IdentityHashMap<>();
    static final Properties disk = new Properties();
    static boolean loaded;
    static Object screen, connection;

    record Pending(Object connection, Studio.Editor owner, long due, boolean close, String commands) {}

    static final List<Pending> pending = new ArrayList<>();

    record Step(Object connection, Studio.Editor owner, long due, Studio.EventStep event) {}

    static final List<Step> steps = new ArrayList<>();

    static void enqueue(Studio.Editor ed, Studio.Element e, long now) {
        long due = now + Math.max(0, Math.min(3600, e.eventDelay)) * 1_000_000_000L;
        if (e.events != null)
            for (var a : e.events) {
                if (a == null)
                    continue;
                due += Math.max(0, Math.min(3600, a.delay)) * 1_000_000_000L;
                steps.add(new Step(connection, ed, due, a));
            }
    }

    static void run(Step s) {
        var mc = Minecraft.getInstance();
        var e = s.event();
        String v = e.value == null ? "" : e.value;
        var ed = s.owner();
        if (mc.player == null)
            return;
        v = v.replace("%player%", mc.player.getGameProfile().getName());
        switch (e.kind) {
            case "player" -> {
                String cmd = v.startsWith("/") ? v.substring(1) : v;
                if (!cmd.isBlank() && cmd.length() <= 256 && !cmd.contains("\n") && !cmd.contains("\r"))
                    mc.player.connection.sendCommand(cmd);
            }
            case "console" -> mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal("콘솔 이벤트: 서버 검증 미지원"),
                false);
            case "close" -> {
                if (mc.screen == ed)
                    mc.setScreen(null);
            }
            case "open" -> {
                if (v.matches("[\\p{L}\\p{N}_-]{1,64}"))
                    ClientSync.open(v);
            }
            case "chat" -> mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(v), false);
            case "title" -> mc.gui.setTitle(net.minecraft.network.chat.Component.literal(v));
            case "sound" -> {
                var id = net.minecraft.resources.ResourceLocation.tryParse(v);
                if (id != null)
                    mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id),
                        1f));
            }
            case "page" -> {
                if (mc.screen == ed)
                    ed.currentPage = Math.max(1, Math.min(ed.l.pages, Integer.parseInt(v)));
            }
            default -> {
                if (mc.screen != ed)
                    return;
                for (var a : ed.l.elements) {
                    if (!v.equals(a.mediaId) && !(!v.isBlank() && v.equals(a.layerName)))
                        continue;
                    switch (e.kind) {
                        case "show" -> a.runtimeHidden = false;
                        case "hide" -> a.runtimeHidden = true;
                        case "enable" -> a.runtimeDisabled = false;
                        case "disable" -> a.runtimeDisabled = true;
                        case "play", "pause", "stop" -> {
                            if (a.type.equals("image") && a.value.endsWith(".mp4"))
                                VideoTexture.control(a, VideoTexture.Mode.valueOf(e.kind.toUpperCase(Locale.ROOT)), false);
                        }
                        default -> {}
                    }
                }
            }
        }
    }

    static void runSteps(long now) {
        var it = steps.iterator();
        while (it.hasNext()) {
            Step s = it.next();
            if (s.connection() != connection) {
                it.remove();
                continue;
            }
            if (now < s.due())
                continue;
            it.remove();
            try {
                run(s);
            } catch (Exception ex) {
                System.err.println("CustomGUI event: " + ex);
            }
        }
    }

    static void sync() {
        var mc = Minecraft.getInstance();
        if (connection != mc.getConnection()) {
            connection = mc.getConnection();
            session.clear();
            local.clear();
            pending.clear();
            steps.clear();
        }
        if (screen != mc.screen) {
            screen = mc.screen;
            local.clear();
        }
    }

    static Path file() {
        return Studio.ROOT.resolve("media-watch.properties");
    }

    static void load() {
        if (loaded)
            return;
        loaded = true;
        try (var in = Files.newInputStream(file())) {
            disk.load(in);
        } catch (Exception ignored) {}
    }

    static String key(Studio.Element e) {
        String k = VolumePrefs.key(e);
        return k == null ? null : k + "|" + e.value;
    }

    static Record record(Studio.Element e) {
        sync();
        String k = key(e);
        if (k == null || "default".equals(e.watchSave))
            return local.computeIfAbsent(e, x -> new Record());
        return session.computeIfAbsent(k, x -> {
            Record r = new Record();
            if ("permanent".equals(e.watchSave)) {
                load();
                try {
                    String[] a = disk.getProperty(k, "").split(":", 2);
                    r.fired = Boolean.parseBoolean(a[0]);
                    if (a.length > 1)
                        r.bins.or(BitSet.valueOf(Base64.getDecoder().decode(a[1])));
                } catch (Exception ignored) {}
            }
            return r;
        });
    }

    static void save(Studio.Element e, Record r) {
        String k = key(e);
        if (k == null || !"permanent".equals(e.watchSave))
            return;
        load();
        disk.setProperty(k, r.fired + ":" + Base64.getEncoder().encodeToString(r.bins.toByteArray()));
        dirty = true;
    }

    static boolean dirty;
    static long lastSave;

    static void flush() {
        if (!dirty)
            return;
        try {
            Files.createDirectories(file().getParent());
            Path tmp = Files.createTempFile(file().getParent(), "watch-", ".tmp");
            try (var out = Files.newOutputStream(tmp)) {
                disk.store(out, "CustomGUI watch records");
            }
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (Exception ignored) {}
    }

    static void frame(Studio.Element e, double from, double to, boolean loop) {
        if (!"watch".equals(e.watchMode))
            return;
        double d = VideoTexture.duration(e);
        if (d <= 0 || d > 86400)
            return;
        Record r = record(e);
        if (loop) {
            double delta = to - from;
            from %= d;
            to = from + delta;
        }
        int a = (int) Math.floor(from * 10), b = (int) Math.ceil(Math.min(d, to) * 10);
        if (a >= 0 && b > a && b <= 864000) {
            r.bins.set(a, b);
            save(e, r);
        }
    }

    static double seconds(Studio.Element e) {
        return Math.min(VideoTexture.duration(e), record(e).bins.cardinality() / 10.0);
    }

    static int percent(Studio.Element e) {
        double d = VideoTexture.duration(e);
        return d <= 0 ? 0 : Math.min(100, (int) Math.floor(seconds(e) * 100 / d + 0.000001));
    }

    static boolean completed(Studio.Element e) {
        return "watch".equals(e.watchMode) ? percent(e) >= e.watchRequired : VideoTexture.finished(e);
    }

    static void tick() {
        sync();
        var mc = Minecraft.getInstance();
        long now = System.nanoTime();
        if (now - lastSave > 2_000_000_000L) {
            flush();
            lastSave = now;
        }
        if (mc.screen instanceof Studio.Editor ed && ed.preview && ed.parent == null) {
            for (var e : ed.l.elements) {
                if (!ed.visible(e) || !"image".equals(e.type) || !e.value.endsWith(".mp4") || "off".equals(e.watchMode))
                    continue;
                var v = VideoTexture.active.get(e);
                if (v == null || v.error != null || v.id == null)
                    continue;
                Record r = record(e);
                if (!r.fired && completed(e)) {
                    r.fired = true;
                    save(e, r);
                    flush();
                    enqueue(ed, e, now);
                    pending.add(new Pending(connection, ed, now + Math.max(0, Math.min(3600, e.eventDelay)) * 1_000_000_000L,
                        e.eventClose, e.eventCommand));
                }
            }
        }
        var it = pending.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (p.connection() != connection) {
                it.remove();
                continue;
            }
            if (now < p.due())
                continue;
            it.remove();
            if (p.close() && mc.screen == p.owner())
                mc.setScreen(null);
            if (mc.player != null && mc.getConnection() != null && p.commands() != null) {
                for (String raw : p.commands().split(";", 16)) {
                    String cmd = raw.trim();
                    if (cmd.startsWith("/"))
                        cmd = cmd.substring(1);
                    cmd = cmd.replace("%player%", mc.player.getGameProfile().getName());
                    if (!cmd.isBlank() && cmd.length() <= 256 && !cmd.contains("\n") && !cmd.contains("\r"))
                        mc.getConnection().sendCommand(cmd);
                }
            }
        }
        runSteps(now);
        ClickSequences.tick();
    }
}
