package dev.customgui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/** Root resolution has no fallback to another world's or server's data. */
final class StorageScope {
    private StorageScope() {}
    static String key(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    static Path clientWorld(Path base, Path world) {
        return base.resolve("workspaces").resolve("singleplayer").resolve(key(world.toAbsolutePath().normalize().toString()));
    }
    static Path clientServer(Path base, String address) {
        if (address == null || address.isBlank()) throw new IllegalArgumentException("Server address absent");
        return base.resolve("workspaces").resolve("multiplayer").resolve(key(address.trim().toLowerCase(Locale.ROOT)));
    }
    static Path offline(Path base) { return base.resolve("workspaces").resolve("offline"); }
    static Path server(Path base, boolean dedicated, Path world) {
        if (dedicated) return base;
        if (world == null) throw new IllegalArgumentException("World path absent");
        return world.toAbsolutePath().normalize().resolve("customgui");
    }
}
