package dev.customgui;

import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;

final class VolumePrefs {
    record Value(int volume, boolean mute) {}

    static final Properties disk = new Properties();
    static final Map<String, Value> session = new HashMap<>();
    static Object connection;
    static boolean loaded;
    static long dirtyAt;

    static Path file() {
        return Studio.ROOT.resolve("media-volume.properties");
    }

    static void sync() {
        if (dirtyAt != 0 && System.nanoTime() - dirtyAt > 500_000_000L)
            flush();
        Object c = Minecraft.getInstance().getConnection();
        if (c != connection) {
            session.clear();
            connection = c;
        }
    }

    static String key(Studio.Element e) {
        var mc = Minecraft.getInstance();
        var server = mc.getCurrentServer();
        String scope = server != null ? server.ip : mc.getSingleplayerServer() != null ? mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().toString() : "local";
        Object screen = mc.screen;
        Studio.Editor ed = screen instanceof Studio.Editor x ? x : screen instanceof Studio.Trade t ? t.owner : null;
        if (ed == null || !ed.preview || ed.parent != null)
            return null;
        return scope + "|" + (mc.player == null ? "" : mc.player.getUUID()) + "|" + ed.name + "|" + e.mediaId;
    }

    static void load() {
        if (loaded)
            return;
        loaded = true;
        try (var in = Files.newInputStream(file())) {
            disk.load(in);
        } catch (Exception ignored) {}
    }

    static Value get(Studio.Element e) {
        Value def = new Value(e.mediaVolume, e.mediaMute);
        if ("default".equals(e.volumeMode))
            return def;
        String k = key(e);
        if (k == null)
            return def;
        if ("session".equals(e.volumeMode))
            return session.getOrDefault(k, def);
        load();
        try {
            String[] v = disk.getProperty(k, "").split(",");
            return new Value(Math.max(0, Math.min(100, Integer.parseInt(v[0]))), Boolean.parseBoolean(v[1]));
        } catch (Exception ex) {
            return def;
        }
    }

    static void save(Studio.Element e, int v, boolean m) {
        if ("default".equals(e.volumeMode))
            return;
        String k = key(e);
        if (k == null)
            return;
        if ("session".equals(e.volumeMode)) {
            session.put(k, new Value(v, m));
            return;
        }
        load();
        disk.setProperty(k, v + "," + m);
        dirtyAt = System.nanoTime();
    }

    static void flush() {
        dirtyAt = 0;
        try {
            Files.createDirectories(file().getParent());
            Path tmp = Files.createTempFile(file().getParent(), "volume-", ".tmp");
            try (var out = Files.newOutputStream(tmp)) {
                disk.store(out, "CustomGUI personal media volume");
            }
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ex) {
            System.err.println("CustomGUI volume save: " + ex);
        }
    }
}
