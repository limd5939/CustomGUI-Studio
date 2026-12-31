package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Saved product definitions shared by editor, preview and authoritative server. */
final class ShopCatalog {
    static final String SOURCE = "cgui_shop:catalog";
    static final String CAPABILITY = "core_shop_v1";
    static final int MAX_PRODUCTS = 100;
    static final long MAX_PRICE = 1_000_000_000L;
    static final List<String> CURRENCIES = List.of("emerald", "default", "vault", "internal");
    private static final Set<String> EXCLUDED = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");

    record Product(String id, String title, String itemId, int quantity, int price, String side,
                   String currency, long buyPrice, long sellPrice, int maxUnits, int personalLimit, int globalLimit,
                   String currencyName, String detailFormat, boolean directTrade, String quickMode, int shiftBundles, String quickTip) {
        Product {
            // Gson supplies null for absent record components in older layouts.
            if (currency == null) {
                currency = "emerald";
                buyPrice = 100;
                sellPrice = 50;
                maxUnits = 1;
            }
            currencyName = DynamicListApi.clean(currencyName, 32).trim();
            detailFormat = DynamicListApi.clean(detailFormat, 192).trim();
            quickMode = QuickTrade.directMode(quickMode);
            shiftBundles = QuickTrade.shiftBundles(shiftBundles);
            quickTip = QuickTrade.cleanTip(quickTip);
        }
        Product(String id, String title, String itemId, int quantity, int price, String side,
                String currency, long buyPrice, long sellPrice, int maxUnits, int personalLimit, int globalLimit,
                String currencyName, String detailFormat, boolean directTrade, String quickMode) {
            this(id,title,itemId,quantity,price,side,currency,buyPrice,sellPrice,maxUnits,personalLimit,globalLimit,currencyName,detailFormat,directTrade,quickMode,QuickTrade.DEFAULT_SHIFT,"");
        }
        Product(String id, String title, String itemId, int quantity, int price, String side,
                String currency, long buyPrice, long sellPrice, int maxUnits, int personalLimit, int globalLimit,
                String currencyName, String detailFormat, boolean directTrade) {
            this(id,title,itemId,quantity,price,side,currency,buyPrice,sellPrice,maxUnits,personalLimit,globalLimit,currencyName,detailFormat,directTrade,"split");
        }
        Product(String id, String title, String itemId, int quantity, int price, String side,
                String currency, long buyPrice, long sellPrice, int maxUnits, int personalLimit, int globalLimit,
                String currencyName, String detailFormat) {
            this(id,title,itemId,quantity,price,side,currency,buyPrice,sellPrice,maxUnits,personalLimit,globalLimit,currencyName,detailFormat,false);
        }
        Product(String id, String title, String itemId, int quantity, int price, String side,
                String currency, long buyPrice, long sellPrice, int maxUnits, int personalLimit, int globalLimit) {
            this(id, title, itemId, quantity, price, side, currency, buyPrice, sellPrice, maxUnits, personalLimit, globalLimit, "", "");
        }
        Product(String id, String title, String itemId, int quantity, int price, String side) {
            this(id, title, itemId, quantity, price, side, "emerald", 100, 50, 1, 0, 0);
        }
        boolean money() { return !"emerald".equals(currency); }
        boolean buys() { return "buy".equals(side) || "both".equals(side); }
        boolean sells() { return "sell".equals(side) || "both".equals(side); }
        int quickUnits(boolean shift) { return QuickTrade.units(shift,shiftBundles,money()?maxUnits:QuickTrade.MAX_SHIFT); }
        long cost(boolean buy) { return money() ? (buy ? buyPrice : sellPrice) : price; }
        String stockId() {
            return UUID.nameUUIDFromBytes(("customgui:catalog:" + id).getBytes(StandardCharsets.UTF_8)).toString();
        }
    }

    record Terms(int quantity, long price) {}

    static Terms terms(Product p, boolean buy, int units) {
        if (!valid(p) || !p.money() || (buy ? !p.buys() : !p.sells()) || units < 1 || units > p.maxUnits())
            throw new IllegalArgumentException("거래 방향 또는 수량 오류");
        return new Terms(Math.multiplyExact(p.quantity(), units), Math.multiplyExact(p.cost(buy), (long) units));
    }

    static Terms barterTerms(Product p, boolean buy,int units) {
        if(!valid(p)||p.money()||(buy?!p.buys():!p.sells())||units<1||units>QuickTrade.MAX_SHIFT)
            throw new IllegalArgumentException("교환 방향 또는 수량 오류");
        return new Terms(Math.multiplyExact(p.quantity(),units),Math.multiplyExact((long)p.price(),units));
    }
    static Product find(List<Product> products,String id){
        if(id==null||id.isBlank())return null;
        return sanitize(products).stream().filter(p->id.equals(p.id())).findFirst().orElse(null);
    }
    static boolean item(String id) {
        return id != null && id.matches("minecraft:[a-z0-9_]{1,80}") && !EXCLUDED.contains(id);
    }

    static boolean valid(Product p) {
        if (p == null || p.id() == null || !p.id().matches("[a-zA-Z0-9_-]{1,80}") || p.title() == null
            || p.title().isBlank() || p.title().length() > 80 || DynamicListApi.clean(p.title(), 80).isBlank()
            || !item(p.itemId()) || p.quantity() < 1 || p.quantity() > 64 || !CURRENCIES.contains(p.currency())
            || p.side() == null || !List.of("buy", "sell", "both").contains(p.side()))
            return false;
        if (!p.money())
            return !"minecraft:emerald".equals(p.itemId()) && p.price() >= 1 && p.price() <= 4096 && !"both".equals(p.side());
        return p.buyPrice() >= 0 && p.buyPrice() <= MAX_PRICE && p.sellPrice() >= 0 && p.sellPrice() <= MAX_PRICE
            && p.maxUnits() >= 1 && p.maxUnits() <= 4096 && p.personalLimit() >= 0 && p.globalLimit() >= 0;
    }

    static List<Product> sanitize(List<Product> input) {
        if (input == null) return List.of();
        var out = new ArrayList<Product>();
        var seen = new HashSet<String>();
        for (Product p : input) {
            if (out.size() >= MAX_PRODUCTS) break;
            if (valid(p) && seen.add(p.id()))
                out.add(new Product(p.id(), DynamicListApi.clean(p.title(), 80), p.itemId(), p.quantity(), p.price(), p.side(),
                    p.currency(), p.buyPrice(), p.sellPrice(), p.maxUnits(), p.personalLimit(), p.globalLimit(), p.currencyName(), p.detailFormat(), p.directTrade(), p.quickMode(), p.shiftBundles(),p.quickTip()));
        }
        return List.copyOf(out);
    }

    // Legacy plugin must never interpret monetary products as emerald barter.
    static List<Map<String, Object>> wire(List<Product> input) {
        return sanitize(input).stream().filter(p -> !p.money()).map(p -> Map.<String, Object>of("id", p.id(), "title", p.title(), "itemId", p.itemId(),
            "quantity", p.quantity(), "price", p.price(), "side", p.side())).toList();
    }

    static String currencyLabel(String c) {
        return switch (c) {
            case "emerald" -> "에메랄드";
            case "vault" -> "Vault";
            case "internal" -> "자체 화폐";
            default -> "GUI 경제";
        };
    }

    /** Display aliases cannot influence provider selection, price, or trade authorization. */
    static String displayCurrency(Product p, String actualCurrency) {
        return p.currencyName().isBlank() ? actualCurrency : p.currencyName();
    }

    static String sideLabel(Product p) { return p.buys() && p.sells() ? "구매 / 판매" : p.sells() ? "판매" : "구매"; }

    static DynamicListApi.Row row(Product p, String balance, String currency, long personal, long global) {
        String side = sideLabel(p);
        currency = displayCurrency(p, currency);
        String detail = p.money()
            ? (p.buys() ? "구매 " + p.buyPrice() : "") + (p.buys() && p.sells() ? " · " : "") + (p.sells() ? "판매 " + p.sellPrice() : "") + " · " + currency
            : side + " · " + currency + " " + p.price() + "개";
        var fields = new LinkedHashMap<String, String>();
        fields.put("price", Long.toString(p.cost(p.buys())));
        fields.put("quantity", Integer.toString(p.quantity()));
        fields.put("currency", currency);
        fields.put("side", side);
        fields.put("trade_mode", p.directTrade() ? "즉시 거래" : p.money() ? "거래창" : "기본 교환");
        fields.put("trade_hint", p.directTrade() ? QuickTrade.hint(p.buys(),p.sells(),p.quickMode()) : p.money() ? "클릭하여 거래창 열기" : "클릭하여 교환");
        fields.put("balance", balance);
        fields.put("buy_price", p.buys() ? Long.toString(p.cost(true)) : "—");
        fields.put("sell_price", p.sells() ? Long.toString(p.cost(false)) : "—");
        fields.put("personal_stock", personal < 0 ? "—" : Long.toString(personal));
        fields.put("server_stock", global < 0 ? "—" : Long.toString(global));
        var row = new DynamicListApi.Row(p.id(), p.title() + " ×" + p.quantity(), detail, p.itemId(), fields);
        if (!p.detailFormat().isBlank()) {
            // Same tokens as the existing data-binding editor, expanded once. All inputs remain literal display strings.
            detail = DynamicListApi.clean(BindingData.bind(p.detailFormat(), row, 1), 192);
            row = new DynamicListApi.Row(row.id(), row.title(), detail, row.itemId(), fields);
        }
        return row;
    }

    static DynamicListApi.Snapshot preview(List<Product> input, int limit) {
        var rows = sanitize(input).stream().limit(Math.max(0, Math.min(MAX_PRODUCTS, limit)))
            .map(p -> row(p, "—", currencyLabel(p.currency()), p.personalLimit(), p.globalLimit())).toList();
        return new DynamicListApi.Snapshot(rows, rows.isEmpty() ? "API > 상점 상품 관리에서 상품을 추가하세요" : "", false);
    }
}
