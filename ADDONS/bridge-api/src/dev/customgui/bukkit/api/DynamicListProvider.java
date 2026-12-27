package dev.customgui.bukkit.api;

import java.util.*;

/**
 * CustomGUI Bukkit bridge contract v1. Register through Bukkit's ServicesManager.
 * All calls are on the server thread. Only JDK types cross the mod/plugin class loader boundary.
 */
public interface DynamicListProvider {
    String[] keys();

    default boolean clickable(String key) {
        return false;
    }

    List<Map<String, Object>> rows(String key, UUID playerId, String playerName, String layout, String containerId, int limit);

    default Map<String, Object> click(String key, UUID playerId, String playerName, String layout, String containerId, String rowId) {
        return Map.of("accepted", false, "message", "선택 기능 미등록", "refresh", false);
    }

    /** v3: opt in to the core's legacy slot transaction engine, with authorization for every request. */
    default boolean supportsSlotShop(String key) {
        return false;
    }

    default boolean authorizeSlotShop(String key, UUID playerId) {
        return false;
    }

    /** Optional v2 capability, with catalog read from the GUI's saved server layout. */
    default String capability(String key) {
        return "";
    }

    default List<Map<String, Object>> configuredRows(String key, UUID playerId, String playerName, String layout, String containerId,
        int limit, List<Map<String, Object>> products) {
        return List.of();
    }

    default Map<String, Object> configuredClick(String key, UUID playerId, String playerName, String layout, String containerId,
        String rowId, List<Map<String, Object>> products) {
        return Map.of("accepted", false, "message", "상점 애드온 미지원", "refresh", false);
    }
}
