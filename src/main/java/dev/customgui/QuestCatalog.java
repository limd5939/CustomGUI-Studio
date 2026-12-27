package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.util.*;

/** GUI-owned item-delivery definitions, validated again on the server. */
final class QuestCatalog {
    static final String SOURCE = "cgui_quest:catalog", CAPABILITY = "core_quest_v4";
    static final int MAX_QUESTS = 100;

    record Quest(String id, String title, String itemId, int quantity, String rewardId, int rewardQuantity, String kind,
        String dimension, int x, int y, int z, int radius, boolean atTarget, String npcName, String npcUuid) {
        Quest(String id, String title, String itemId, int quantity, String rewardId, int rewardQuantity, String kind, String dimension,
            int x, int y, int z, int radius, boolean atTarget) {
            this(id, title, itemId, quantity, rewardId, rewardQuantity, kind, dimension, x, y, z, radius, atTarget, "",
                "");
        }

        Quest(String id, String title, String itemId, int quantity, String rewardId, int rewardQuantity) {
            this(id, title, itemId, quantity, rewardId, rewardQuantity, "delivery", "", 0, 0, 0, 4, false);
        }
    }

    static String kind(Quest q) {
        return q.kind() == null || q.kind().isBlank() ? "delivery" : q.kind();
    }

    static boolean location(Quest q) {
        return "location".equals(kind(q));
    }

    static boolean npc(Quest q) {
        return "npc".equals(kind(q));
    }

    static String npcName(String s) {
        if (s == null)
            return "";
        s = s.replaceAll("(?i)§[0-9a-fk-orx]", "").trim();
        return s.length() > 80 || s.chars().anyMatch(Character::isISOControl) ? "" : s;
    }

    static boolean npcUuid(String s) {
        return s == null || s.isEmpty() || s.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    static String targetText(Quest q) {
        return location(q) ? q.x() + ", " + q.y() + ", " + q.z() + " · 반경 " + q.radius() + " · " + q.dimension() : npc(q) ? "NPC: " + npcName(q.npcName()) : "";
    }

    static boolean target(String dimension, int x, int y, int z, int radius) {
        return dimension != null && dimension.matches("[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,128}") && Math.abs((long) x) <= 30000000 && Math.abs((long) z) <= 30000000
            && y >= - 2048 && y <= 2048 && radius >= 1 && radius <= 64;
    }

    /** Must be called with the server's current player coordinates, never a packet's coordinates. */
    static List<Quest> withPosition(List<Quest> input, String dimension, double x, double y, double z) {
        return sanitize(input).stream().map(q -> {
            double dx = x - (q.x() + 0.5), dy = y - (q.y() + 0.5), dz = z - (q.z() + 0.5);
            boolean reached = location(q) && q.dimension().equals(dimension) && dx * dx + dy * dy + dz * dz <= q.radius() * q.radius();
            return new Quest(q.id(), q.title(), q.itemId(), q.quantity(), q.rewardId(), q.rewardQuantity(), q.kind(), q.dimension(),
                q.x(), q.y(), q.z(), q.radius(), reached, q.npcName(), q.npcUuid());
        }).toList();
    }

    static boolean item(String s) {
        return s != null && s.matches("minecraft:[a-z0-9_]{1,80}") && !Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air").contains(s);
    }

    static boolean valid(Quest q) {
        return q != null && q.id() != null && q.id().matches("[a-zA-Z0-9_-]{1,80}") && q.title() != null && q.title().length() <= 80 && !DynamicListApi.clean(q.title(),
            80).isBlank() && item(q.rewardId()) && q.rewardQuantity() >= 1 && q.rewardQuantity() <= 64 && ("delivery".equals(kind(q)) && item(q.itemId())
            && q.quantity() >= 1 && q.quantity() <= 64 || location(q) && target(q.dimension(), q.x(), q.y(), q.z(), q.radius()) || npc(q) && !npcName(q.npcName()).isBlank()
            && npcUuid(q.npcUuid()));
    }

    static List<Quest> sanitize(List<Quest> input) {
        if (input == null)
            return List.of();
        var out = new ArrayList<Quest>();
        var seen = new HashSet<String>();
        for (Quest q : input) {
            if (out.size() >= MAX_QUESTS)
                break;
            if (valid(q) && seen.add(q.id()))
                out.add(location(q) ? new Quest(q.id(), DynamicListApi.clean(q.title(), 80), "minecraft:compass", 1, q.rewardId(),
                    q.rewardQuantity(), "location", q.dimension(), q.x(), q.y(), q.z(), q.radius(), q.atTarget()) : npc(q) ? new Quest(q.id(),
                    DynamicListApi.clean(q.title(), 80), "minecraft:name_tag", 1, q.rewardId(), q.rewardQuantity(), "npc",
                    "", 0, 0, 0, 4, false, npcName(q.npcName()), q.npcUuid() == null ? "" : q.npcUuid().toLowerCase(Locale.ROOT)) : new Quest(q.id(),
                    DynamicListApi.clean(q.title(), 80), q.itemId(), q.quantity(), q.rewardId(), q.rewardQuantity()));
        }
        return List.copyOf(out);
    }

    static List<Map<String, Object>> wire(List<Quest> input) {
        return sanitize(input).stream().map(q -> Map.<String, Object> ofEntries(Map.entry("id", q.id()), Map.entry("title",
            q.title()), Map.entry("itemId", q.itemId()), Map.entry("quantity", q.quantity()), Map.entry("rewardId", q.rewardId()),
            Map.entry("rewardQuantity", q.rewardQuantity()), Map.entry("kind", q.kind()), Map.entry("atTarget", q.atTarget()),
            Map.entry("target", targetText(q)), Map.entry("npcName", q.npcName()), Map.entry("npcUuid", q.npcUuid()))).toList();
    }

    static DynamicListApi.Snapshot preview(List<Quest> input, int limit) {
        var rows = sanitize(input).stream().limit(Math.max(0, Math.min(MAX_QUESTS, limit))).map(q -> {
            String progress = "0/" + q.quantity(), reward = q.rewardQuantity() + " × " + q.rewardId().substring(10);
            return new DynamicListApi.Row(q.id(), q.title(), (location(q) || npc(q) ? targetText(q) + " · 보상 " + reward : "납품 " + progress + " · 보상 " + reward),
                q.itemId(), Map.of("progress", progress, "status", "미리보기", "reward", reward, "target", targetText(q)));
        }).toList();
        return new DynamicListApi.Snapshot(rows, rows.isEmpty() ? "퀘스트 관리에서 퀘스트를 추가하세요" : "", false);
    }

    static List<Quest> examples() {
        return List.of(new Quest(UUID.randomUUID().toString(), "참나무 납품", "minecraft:oak_log", 5, "minecraft:emerald", 2),
            new Quest(UUID.randomUUID().toString(), "조약돌 납품", "minecraft:cobblestone", 8, "minecraft:bread", 3), new Quest(UUID.randomUUID().toString(),
            "석탄 납품", "minecraft:coal", 4, "minecraft:torch", 12));
    }
}
