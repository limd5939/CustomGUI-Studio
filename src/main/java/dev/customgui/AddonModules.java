package dev.customgui;

import java.util.*;
import dev.customgui.api.DynamicListApi;

/** Current registered capabilities, never inferred from filenames or client data. */
final class AddonModules {
    static final String SHOP = "cgui_shop", QUEST = "cgui_quest";

    static boolean shopKey(String key) {
        return key != null && key.startsWith(SHOP + ":");
    }

    static String namespace(String key) {
        return key.substring(0, key.indexOf(':'));
    }

    static boolean shop(BukkitBridge.Catalog catalog) {
        var b = catalog.sources().get(ShopCatalog.SOURCE);
        return b != null && !catalog.conflicts().contains(ShopCatalog.SOURCE) && b.supportsSlotShop(ShopCatalog.SOURCE);
    }

    static boolean quest(BukkitBridge.Catalog catalog) {
        var b = catalog.sources().get(QuestCatalog.SOURCE);
        return b != null && !catalog.conflicts().contains(QuestCatalog.SOURCE) && QuestCatalog.CAPABILITY.equals(b.capability(QuestCatalog.SOURCE));
    }

    static boolean shop() {
        return shop(BukkitBridge.discover());
    }

    static boolean authorized(UUID player) {
        var c = BukkitBridge.discover();
        var b = c.sources().get(ShopCatalog.SOURCE);
        return b != null && !c.conflicts().contains(ShopCatalog.SOURCE) && b.authorizeSlotShop(ShopCatalog.SOURCE, player);
    }

    static void require(UUID player) throws java.io.IOException {
        if (!authorized(player))
            throw new java.io.IOException("상점 애드온 비활성화 또는 권한 없음");
    }

    static List<String> keys(BukkitBridge.Catalog catalog, Collection<String> nativeKeys, boolean editor) {
        TreeSet<String> keys = new TreeSet<>();
        boolean shop = shop(catalog);
        if (shop)
            keys.add(ShopCatalog.SOURCE);
        if (editor) {
            if (quest(catalog))
                keys.add(QuestCatalog.SOURCE);
            for (String key : catalog.sources().keySet())
                if (DynamicListApi.validKey(key) && !key.startsWith("customgui:") && !shopKey(key) && !QuestCatalog.SOURCE.equals(key))
                    keys.add(key);
            for (String key : nativeKeys)
                if (DynamicListApi.validKey(key) && !key.startsWith("customgui:") && !shopKey(key) && !QuestCatalog.SOURCE.equals(key))
                    keys.add(key);
        }
        if (shop) {
            keys.remove(ShopCatalog.SOURCE);
            var out = new ArrayList<String>();
            out.add(ShopCatalog.SOURCE);
            out.addAll(keys.stream().limit(127).toList());
            return List.copyOf(out);
        }
        return keys.stream().limit(128).toList();
    }
}
