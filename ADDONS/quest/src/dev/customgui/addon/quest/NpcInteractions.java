package dev.customgui.addon.quest;

import java.util.*;
import java.util.concurrent.TimeUnit;

/** Bounded, server-thread-only interaction cache; never saved to disk. */
final class NpcInteractions {
    static final long TTL = TimeUnit.MINUTES.toNanos(10);
    static final int MAX_PLAYERS = 512, MAX_TARGETS = 64;

    record Target(UUID entity, String name) {}

    final LinkedHashMap<UUID, LinkedHashMap<Target, Long>> hits = new LinkedHashMap<>(16, .75f, true);

    static String name(String s) {
        if (s == null)
            return "";
        s = s.replaceAll("(?i)§[0-9a-fk-orx]", "").trim();
        return s.length() > 80 || s.chars().anyMatch(Character::isISOControl) ? "" : s;
    }

    static boolean validUuid(String s) {
        return s != null && (s.isEmpty() || s.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"));
    }

    void remember(UUID player, UUID entity, String rawName, long now) {
        String n = name(rawName);
        if (player == null || entity == null || player.equals(entity) || n.isBlank())
            return;
        var byTarget = hits.computeIfAbsent(player, k -> new LinkedHashMap<>(16, .75f, true));
        byTarget.entrySet().removeIf(e -> now - e.getValue() >= TTL);
        byTarget.put(new Target(entity, n), now);
        while (byTarget.size() > MAX_TARGETS)
            byTarget.remove(byTarget.keySet().iterator().next());
        while (hits.size() > MAX_PLAYERS)
            hits.remove(hits.keySet().iterator().next());
    }

    boolean recent(UUID player, String rawName, String uuid, long now) {
        String n = name(rawName);
        if (n.isBlank() || !validUuid(uuid))
            return false;
        var byTarget = hits.get(player);
        if (byTarget == null)
            return false;
        byTarget.entrySet().removeIf(e -> now - e.getValue() >= TTL);
        if (byTarget.isEmpty()) {
            hits.remove(player);
            return false;
        }
        UUID id = uuid.isEmpty() ? null : UUID.fromString(uuid);
        return byTarget.keySet().stream().anyMatch(t -> id == null ? t.name().equals(n) : t.entity().equals(id));
    }

    void clear(UUID player) {
        hits.remove(player);
    }

    void clear() {
        hits.clear();
    }
}
