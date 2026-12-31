package dev.customgui;

import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

/** Resolve on the client thread; hand immutable paths to background tasks. */
final class ClientWorkspace {
    private ClientWorkspace() {}
    private static Object lastContext;
    private static String lastAddress;
    private static Path lastPath;
    static Path root() {
        var mc = Minecraft.getInstance();
        var local = mc.getSingleplayerServer();
        if (local != null) {
            if (lastContext != local || lastPath == null) {
                lastContext = local;
                lastAddress = null;
                lastPath = StorageScope.clientWorld(Studio.ROOT, local.getWorldPath(LevelResource.ROOT));
            }
            return lastPath;
        }
        var connection = mc.getConnection();
        if (connection != null) {
            var remote = mc.getCurrentServer();
            String address = remote != null ? remote.ip : "connection:" + connection.getConnection().getRemoteAddress();
            if (lastContext != connection || !java.util.Objects.equals(lastAddress,address) || lastPath == null) {
                lastContext = connection;
                lastAddress = address;
                lastPath = StorageScope.clientServer(Studio.ROOT,address);
            }
            return lastPath;
        }
        lastContext = null;
        lastAddress = null;
        lastPath = null;
        return StorageScope.offline(Studio.ROOT);
    }
    static String label() {
        var mc = Minecraft.getInstance();
        var local = mc.getSingleplayerServer();
        if (local != null) return "개인 월드 · " + local.getWorldData().getLevelName();
        var remote = mc.getCurrentServer();
        return mc.getConnection() != null ? "서버 · " + (remote != null ? remote.ip : "직접 연결") : "오프라인 작업 공간";
    }
    static Path prepare() throws java.io.IOException {
        Path root = root();
        for (String name : java.util.List.of("layouts", "textures", "backups", "drafts", "imports", "exports"))
            Files.createDirectories(root.resolve(name));
        Path info = root.resolve("workspace.txt");
        if (!Files.exists(info)) Files.writeString(info, label());
        return root;
    }
}
