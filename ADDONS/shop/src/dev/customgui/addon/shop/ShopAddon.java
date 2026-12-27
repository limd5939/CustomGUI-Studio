package dev.customgui.addon.shop;

import dev.customgui.bukkit.api.DynamicListProvider;
import dev.customgui.addon.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;

/** Stand-alone example: virtual emerald barter, no Vault or real payment. */
public final class ShopAddon extends JavaPlugin implements DynamicListProvider {
    static final String KEY = "cgui_shop:products", CATALOG = "cgui_shop:catalog";

    record Product(String id, String title, Material item, int count, int cost) {}

    static final List<Product> PRODUCTS = List.of(new Product("apple", "사과", Material.APPLE, 4, 2), new Product("bread",
        "빵", Material.BREAD, 4, 3), new Product("torch", "횃불", Material.TORCH, 16, 4), new Product("book", "책", Material.BOOK,
        2, 5));

    @Override
    public void onEnable() {
        getServer().getServicesManager().register(DynamicListProvider.class, this, this, ServicePriority.Normal);
        getLogger().info("CustomGUI Core Shop capability: " + CATALOG + " (legacy: " + KEY + ")");
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);
    }

    @Override
    public String[] keys() {
        return new String[] {
            KEY, CATALOG
        };
    }

    @Override
    public boolean clickable(String key) {
        return KEY.equals(key) || CATALOG.equals(key);
    }

    Player player(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        return isEnabled() && p != null && p.isOnline() && p.hasPermission("cguishopdemo.use") ? p : null;
    }

    @Override
    public List<Map<String, Object>> rows(String key, UUID uuid, String name, String layout, String container, int limit) {
        if (!KEY.equals(key) || !Bukkit.isPrimaryThread())
            return List.of();
        Player p = player(uuid);
        if (p == null)
            return List.of();
        int money = InventoryPlan.count(p.getInventory(), Material.EMERALD);
        return PRODUCTS.stream().limit(Math.max(0, limit)).map(v -> Rows.row(v.id(), v.title() + " ×" + v.count(), "에메랄드 " + v.cost() + "개 · 보유 " + money,
            v.item().getKey().toString(), Map.of("price", "" + v.cost(), "quantity", "" + v.count(), "balance", "" + money,
            "currency", "에메랄드"))).toList();
    }

    @Override
    public Map<String, Object> click(String key, UUID uuid, String name, String layout, String container, String id) {
        if (!KEY.equals(key) || !Bukkit.isPrimaryThread())
            return Rows.result(false, "잘못된 상점 요청", false);
        Player p = player(uuid);
        if (p == null)
            return Rows.result(false, "상점 권한 없음", false);
        Product v = PRODUCTS.stream().filter(a -> a.id().equals(id)).findFirst().orElse(null);
        if (v == null)
            return Rows.result(false, "상품 없음", true);
        var inv = p.getInventory();
        var next = InventoryPlan.exchange(inv, Material.EMERALD, v.cost(), v.item(), v.count());
        if (next == null)
            return Rows.result(false, "에메랄드 또는 인벤토리 공간 부족", true);
        inv.setStorageContents(next);
        return Rows.result(true, v.title() + " " + v.count() + "개 교환 완료", true);
    }

    @Override
    public boolean supportsSlotShop(String key) {
        return CATALOG.equals(key) && isEnabled();
    }

    @Override
    public boolean authorizeSlotShop(String key, UUID uuid) {
        return CATALOG.equals(key) && Bukkit.isPrimaryThread() && player(uuid) != null;
    }

    @Override
    public String capability(String key) {
        return CATALOG.equals(key) ? "core_shop_v1" : "";
    }

    record Offer(String id, String title, Material item, int count, int cost, boolean sell) {}

    static List<Offer> offers(List<Map<String, Object>> products) {
        if (products == null || products.size() > 100)
            return List.of();
        var out = new ArrayList<Offer>();
        var ids = new HashSet<String>();
        for (var raw : products)
            try {
                if (!(raw.get("id") instanceof String id) || !id.matches("[a-zA-Z0-9_-]{1,80}") || ids.contains(id) || !(raw.get("title") instanceof String title)
                    || title.isBlank() || title.length() > 80 || !(raw.get("itemId") instanceof String item) || !item.matches("minecraft:[a-z0-9_]{1,80}")
                    || !(raw.get("quantity") instanceof Integer count) || count < 1 || count > 64 || !(raw.get("price") instanceof Integer cost)
                    || cost < 1 || cost > 4096 || !(raw.get("side") instanceof String side) || !Set.of("buy", "sell").contains(side))
                    continue;
                Material material = Material.matchMaterial(item);
                if (material == null || !material.isItem() || material.isAir() || material == Material.EMERALD)
                    continue;
                ids.add(id);
                out.add(new Offer(id, title, material, count, cost, "sell".equals(side)));
            } catch (RuntimeException ignored) {}
        return List.copyOf(out);
    }

    @Override
    public List<Map<String, Object>> configuredRows(String key, UUID uuid, String name, String layout, String container,
        int limit, List<Map<String, Object>> products) {
        if (!CATALOG.equals(key) || !Bukkit.isPrimaryThread())
            return List.of();
        Player p = player(uuid);
        if (p == null)
            return List.of();
        int balance = InventoryPlan.count(p.getInventory(), Material.EMERALD);
        return offers(products).stream().limit(Math.max(0, Math.min(100, limit))).map(v -> {
            String side = v.sell() ? "판매" : "구매";
            return Rows.row(v.id(), v.title() + " ×" + v.count(), side + " · 에메랄드 " + v.cost() + "개", v.item().getKey().toString(),
                Map.of("price", "" + v.cost(), "quantity", "" + v.count(), "balance", "" + balance, "currency", "에메랄드",
                "side", side));
        }).toList();
    }

    @Override
    public Map<String, Object> configuredClick(String key, UUID uuid, String name, String layout, String container, String id,
        List<Map<String, Object>> products) {
        if (!CATALOG.equals(key) || !Bukkit.isPrimaryThread())
            return Rows.result(false, "잘못된 상점 요청", false);
        Player p = player(uuid);
        if (p == null)
            return Rows.result(false, "상점 권한 없음", false);
        Offer v = offers(products).stream().filter(a -> a.id().equals(id)).findFirst().orElse(null);
        if (v == null)
            return Rows.result(false, "상품 없음", true);
        var inv = p.getInventory();
        var next = v.sell() ? InventoryPlan.exchange(inv, v.item(), v.count(), Material.EMERALD, v.cost()) : InventoryPlan.exchange(inv,
            Material.EMERALD, v.cost(), v.item(), v.count());
        if (next == null)
            return Rows.result(false, "필요한 아이템 또는 인벤토리 공간 부족", true);
        inv.setStorageContents(next);
        return Rows.result(true, v.title() + " " + v.count() + "개 " + (v.sell() ? "판매" : "구매") + " 완료", true);
    }
}
