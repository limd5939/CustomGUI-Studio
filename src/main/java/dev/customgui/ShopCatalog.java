package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.util.*;

/** GUI-owned catalog definitions. Server revalidates saved definitions before dispatching. */
final class ShopCatalog {
    static final String SOURCE = "cgui_shop:catalog";
    static final String CAPABILITY = "core_shop_v1";
    static final int MAX_PRODUCTS = 100;
    private static final Set<String> EXCLUDED = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:emerald");

    record Product(String id, String title, String itemId, int quantity, int price, String side) {}

    static boolean item(String id) {
        return id != null && id.matches("minecraft:[a-z0-9_]{1,80}") && !EXCLUDED.contains(id);
    }

    static boolean valid(Product p) {
        return p != null && p.id() != null && p.id().matches("[a-zA-Z0-9_-]{1,80}") && p.title() != null && !p.title().isBlank() && p.title().length() <= 80
            && !DynamicListApi.clean(p.title(), 80).isBlank() && item(p.itemId()) && p.quantity() >= 1 && p.quantity() <= 64 && p.price() >= 1 && p.price() <= 4096
            && ("buy".equals(p.side()) || "sell".equals(p.side()));
    }

    static List<Product> sanitize(List<Product> input) {
        if (input == null)
            return List.of();
        var out = new ArrayList<Product>();
        var seen = new HashSet<String>();
        for (Product p : input) {
            if (out.size() >= MAX_PRODUCTS)
                break;
            if (valid(p) && seen.add(p.id()))
                out.add(new Product(p.id(), DynamicListApi.clean(p.title(), 80), p.itemId(), p.quantity(), p.price(), p.side()));
        }
        return List.copyOf(out);
    }

    static List<Map<String, Object>> wire(List<Product> input) {
        return sanitize(input).stream().map(p -> Map.<String, Object> of("id", p.id(), "title", p.title(), "itemId", p.itemId(),
            "quantity", p.quantity(), "price", p.price(), "side", p.side())).toList();
    }

    static DynamicListApi.Snapshot preview(List<Product> input, int limit) {
        var rows = sanitize(input).stream().limit(Math.max(0, Math.min(MAX_PRODUCTS, limit))).map(p -> {
            String side = "sell".equals(p.side()) ? "판매" : "구매";
            return new DynamicListApi.Row(p.id(), p.title() + " ×" + p.quantity(), side + " · 에메랄드 " + p.price() + "개",
                p.itemId(), Map.of("price", "" + p.price(), "quantity", "" + p.quantity(), "currency", "에메랄드", "side", side,
                "balance", "—"));
        }).toList();
        return new DynamicListApi.Snapshot(rows, rows.isEmpty() ? "API > 상점 상품 관리에서 상품을 추가하세요" : "", false);
    }
}
