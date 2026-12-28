package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.util.*;

public class ShopCatalogEconomyTest {
    static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
    }

    static ShopCatalog.Product money(String side, String currency, long buy, long sell, int units, int personal, int global) {
        return new ShopCatalog.Product("coal", "석탄", "minecraft:coal", 8, 1, side, currency, buy, sell, units, personal, global);
    }

    public static void main(String[] args) {
        var legacy = new ShopCatalog.Product("old", "석탄", "minecraft:coal", 8, 2, "buy", null, 0, 0, 0, 0, 0);
        check(ShopCatalog.valid(legacy) && !legacy.money() && legacy.price() == 2 && legacy.maxUnits() == 1, "legacy migration");
        var p = money("both", "vault", 120, 55, 64, 100, 500);
        check(ShopCatalog.valid(p) && p.money() && p.buys() && p.sells() && p.cost(true) == 120 && p.cost(false) == 55, "both directions");
        check(ShopCatalog.wire(List.of(legacy, p)).size() == 1 && ShopCatalog.wire(List.of(legacy,p)).get(0).get("id").equals("old"), "no money reaches legacy plugin");
        check(ShopCatalog.sanitize(List.of(p,p)).size() == 1, "deduplicate");
        check(!ShopCatalog.valid(money("both", "emerald", 120, 55, 64, 100, 500)), "legacy both rejected");
        check(!ShopCatalog.valid(money("both", "bogus", 120, 55, 64, 100, 500)), "currency reject");
        check(!ShopCatalog.valid(money("both", "vault", -1, 55, 64, 100, 500)), "negative price reject");
        check(!ShopCatalog.valid(money("both", "vault", 1_000_000_001L, 55, 64, 100, 500)), "price cap");
        check(!ShopCatalog.valid(money("both", "vault", 120, 55, 4097, 100, 500)), "units cap");
        check(!ShopCatalog.valid(money("both", "vault", 120, 55, 64, -1, 500)), "negative stock reject");
        check(ShopCatalog.valid(money("sell", "internal", 0, 0, 1, 0, 0)), "internal / zero");
        check(ShopCatalog.valid(money("buy", "default", 1_000_000_000L, 0, 4096, 0, 0)), "max legal price/units");
        check(p.stockId().equals(money("sell","internal",5,6,3,0,0).stockId()), "stable stock ID");
        check(!p.stockId().equals(legacy.stockId()), "separate stock IDs");
        var row = DynamicListApi.sanitize(List.of(ShopCatalog.row(p,"1000","Vault",32,256)),1).get(0);
        check(row.fields().get("buy_price").equals("120") && row.fields().get("sell_price").equals("55") &&
              row.fields().get("personal_stock").equals("32") && row.fields().get("server_stock").equals("256"), "row fields survive sanitize");
        check(ShopCatalog.terms(p, true, 3).equals(new ShopCatalog.Terms(24, 360)), "buy total");
        check(ShopCatalog.terms(p, false, 3).equals(new ShopCatalog.Terms(24, 165)), "sell total");
        var max = money("buy", "vault", 1_000_000_000L, 0, 4096, 0, 0);
        check(ShopCatalog.terms(max,true,4096).price() == 4_096_000_000_000L, "long multiplication");
        for (int invalid : new int[]{0,-1,65}) {
            try { ShopCatalog.terms(p, true, invalid); throw new AssertionError("invalid unit accepted"); }
            catch (IllegalArgumentException expected) {}
        }
        try { ShopCatalog.terms(max,false,1); throw new AssertionError("disabled sell accepted"); }
        catch (IllegalArgumentException expected) {}
        check(ShopCatalog.preview(List.of(p), 1).rows().size() == 1, "preview");
        System.out.println("ShopCatalogEconomyTest PASS");
    }
}
