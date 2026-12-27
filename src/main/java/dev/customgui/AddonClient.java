package dev.customgui;

import java.util.*;
import net.minecraft.client.Minecraft;
import dev.customgui.api.DynamicListApi;

final class AddonClient {
    private static Object connection;
    private static List<String> keys = List.of();
    private static long requested, received;

    private static void reset() {
        Object current = Minecraft.getInstance().getConnection();
        if (connection != current) {
            connection = current;
            keys = List.of();
            requested = received = 0;
        }
    }

    static List<String> state() {
        reset();
        if (received != 0 && System.nanoTime() - received > 16_000_000_000L)
            return List.of();
        return keys;
    }

    static boolean shop() {
        return state().contains(ShopCatalog.SOURCE);
    }

    static void poll() {
        reset();
        long now = System.nanoTime();
        if (connection == null || (requested != 0 && now - requested < 5_000_000_000L))
            return;
        requested = now;
        try {
            Sync.NET.sendToServer(new Sync.Packet(30, "modules", 0, 0, new byte[0]));
        } catch (RuntimeException ignored) {}
    }

    static void receive(Sync.Packet p) {
        reset();
        if (connection == null || !"modules".equals(p.name()) || p.data().length > 20000)
            return;
        TreeSet<String> result = new TreeSet<>();
        for (String key : new String(p.data(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
            if (DynamicListApi.validKey(key) && !key.startsWith("customgui:") && result.size() < 128)
                result.add(key);
        }
        keys = List.copyOf(result);
        received = System.nanoTime();
    }

    static List<String> namespaces() {
        return state().stream().map(AddonModules::namespace).distinct().toList();
    }

    static List<String> sources(String namespace) {
        return state().stream().filter(k -> AddonModules.namespace(k).equals(namespace)).toList();
    }
}
