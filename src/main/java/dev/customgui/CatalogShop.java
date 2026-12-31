package dev.customgui;

import com.google.gson.JsonObject;
import dev.customgui.api.DynamicListApi;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.*;

/** Core-owned monetary catalog; the existing shop addon remains the permission/capability gate.
 * Legacy emerald offers are delegated only to the legacy addon, never used as a money fallback.
 */
final class CatalogShop {
    private CatalogShop() {}

    static ServerEconomy.Bank bank(ServerPlayer player, JsonObject layout, ShopCatalog.Product p) throws Exception {
        String mode = "default".equals(p.currency()) ? ServerEconomy.mode(player, layout) : p.currency();
        return new ServerEconomy.Bank(player, mode);
    }

    static String backend(ServerEconomy.Bank bank) {
        return bank.provider == null ? "internal" : "vault";
    }

    static JsonObject stockData(ShopCatalog.Product p) {
        var a = new JsonObject();
        a.addProperty("personalLimit", p.personalLimit());
        a.addProperty("globalLimit", p.globalLimit());
        a.addProperty("stockId", p.stockId());
        return a;
    }

    static DynamicRouter.Resolved resolve(DynamicRouter.Catalog catalog, JsonObject layout, ServerPlayer player,
            DynamicListApi.Context context, int limit, List<ShopCatalog.Product> products) {
        var b = catalog.bukkit();
        var binding = b.sources().get(ShopCatalog.SOURCE);
        if (!AddonModules.shop(b) || binding == null || !binding.authorizeSlotShop(ShopCatalog.SOURCE, player.getUUID()))
            return DynamicRouter.empty("상점 애드온 미설치 또는 권한 없음");
        try {
            var legacy = binding.configuredRows(ShopCatalog.SOURCE, context, ShopCatalog.MAX_PRODUCTS, products);
            Map<String, DynamicListApi.Row> byId = new HashMap<>();
            for (var r : legacy) byId.put(r.id(), r);
            // One bank lookup per configured mode for this snapshot.
            Map<String, ServerEconomy.Bank> banks = new HashMap<>();
            Map<String, String> balances = new HashMap<>();
            var rows = new ArrayList<DynamicListApi.Row>();
            for (var p : products) {
                if (rows.size() >= limit) break;
                if (!p.money()) {
                    var row = byId.get(p.id());
                    if (row != null) {
                        // Preserve legacy addon visibility/permission and balance; only customize its presentation.
                        var display = ShopCatalog.row(p, row.fields().getOrDefault("balance", "—"), "에메랄드", -1, -1);
                        rows.add(display);
                    }
                    continue;
                }
                var rid = ResourceLocation.tryParse(p.itemId());
                if (rid == null || !BuiltInRegistries.ITEM.containsKey(rid) || new ItemStack(BuiltInRegistries.ITEM.get(rid)).isEmpty())
                    continue;
                String currency = ShopCatalog.currencyLabel(p.currency()), balance = "연동 없음", active = "";
                long personal = -1, global = -1;
                try {
                    if (!banks.containsKey(p.currency())) {
                        var bank = bank(player, layout, p);
                        double amount = bank.balance();
                        if (!Double.isFinite(amount)) throw new IOException("잔액 오류");
                        banks.put(p.currency(), bank);
                        balances.put(p.currency(), String.format(Locale.US, "%.2f", amount).replaceAll("\\.00$", ""));
                    }
                    var bank = banks.get(p.currency());
                    active = backend(bank);
                    currency = ShopCatalog.currencyLabel(active);
                    balance = balances.get(p.currency());
                    var stock = new ServerEconomy.Stock(context.layout(), stockData(p), player, 0);
                    personal = p.personalLimit() > 0 ? Math.max(0, p.personalLimit() - stock.count(stock.player)) : -1;
                    global = p.globalLimit() > 0 ? Math.max(0, p.globalLimit() - stock.count("total")) : -1;
                } catch (Exception ex) {
                    active = "";
                    balance = "조회 실패";
                }
                var row = ShopCatalog.row(p, balance, currency, personal, global);
                var fields = new LinkedHashMap<>(row.fields());
                fields.put("backend", active);
                rows.add(new DynamicListApi.Row(row.id(), row.title(), row.detail(), row.itemId(), fields));
            }
            return new DynamicRouter.Resolved(new DynamicListApi.Snapshot(DynamicListApi.sanitize(rows, limit),
                rows.isEmpty() ? "등록된 상품 없음" : "", binding.clickable(ShopCatalog.SOURCE)), binding);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            return DynamicRouter.empty("상점 데이터 조회 실패");
        }
    }

    /** An independent image button can address a saved catalog offer, even without a slot or scroll. */
    static DynamicListApi.ClickResult linked(ServerPlayer player,String layoutName,JsonObject layout,ShopCatalog.Product p,boolean buy,int units){
        var ctx=new DynamicListApi.Context(player.getUUID(),player.getGameProfile().getName(),layoutName,"linked_shop");
        var resolved=resolve(new DynamicRouter.Catalog(),layout,player,ctx,1,List.of(p));
        var row=resolved.snapshot().rows().stream().filter(r->p.id().equals(r.id())).findFirst().orElse(null);
        if(row==null||!resolved.snapshot().selectable())
            return new DynamicListApi.ClickResult(false,"상품 없음 또는 거래 권한 없음",true);
        return p.money()?trade(player,layoutName,layout,resolved.identity(),p,buy,units,row.fields().getOrDefault("backend","")):
            barter(player,resolved.identity(),p,buy,units);
    }

    /** Same provider permission / identity gate as monetary trades. */
    static void authorize(ServerPlayer player,Object identity) throws IOException, ReflectiveOperationException {
        var live=BukkitBridge.discover();
        var current=live.sources().get(ShopCatalog.SOURCE);
        if (!(identity instanceof BukkitBridge.Binding previous) || !previous.same(current)
            || !AddonModules.shop(live) || !current.authorizeSlotShop(ShopCatalog.SOURCE,player.getUUID())
            || !current.clickable(ShopCatalog.SOURCE))
            throw new IOException("상점 애드온 변경 또는 권한 없음");
    }

    /** Atomic barter: simulate payment and delivery on copies, apply only if both fit. */
    static DynamicListApi.ClickResult barter(ServerPlayer player,Object identity,ShopCatalog.Product p,boolean buy,int units){
        try{
            authorize(player,identity);
            var terms=ShopCatalog.barterTerms(p,buy,units);
            var id=ResourceLocation.tryParse(p.itemId());
            if(id==null||!BuiltInRegistries.ITEM.containsKey(id))throw new IOException("상품 없음");
            var product=new ItemStack(BuiltInRegistries.ITEM.get(id));
            var emerald=new ItemStack(net.minecraft.world.item.Items.EMERALD);
            if(product.isEmpty()||product.is(net.minecraft.world.item.Items.EMERALD))throw new IOException("상품 설정 오류");
            var cost=buy?emerald:product;
            var reward=buy?product:emerald;
            int pay=buy?Math.toIntExact(terms.price()):terms.quantity(), receive=buy?terms.quantity():Math.toIntExact(terms.price());
            var inv=player.getInventory();
            int max=Math.min(inv.getMaxStackSize(),reward.getMaxStackSize());
            var plan=BulkExchangePlan.plan(inv.items,cost,reward,pay,receive,max,new BulkExchangePlan.Adapter<ItemStack>(){
                public boolean empty(ItemStack s){return s.isEmpty();}
                public boolean same(ItemStack s,ItemStack prototype){return ItemStack.isSameItemSameTags(s,prototype);}
                public int count(ItemStack s){return s.getCount();}
                public ItemStack withCount(ItemStack s,int n){var copy=s.copy();copy.setCount(n);return copy;}
                public ItemStack emptyStack(){return ItemStack.EMPTY;}
            });
            if(plan.status()!=BulkExchangePlan.Status.OK)throw new IOException(switch(plan.status()){
                case PAYMENT -> "필요한 아이템 부족";
                case SPACE -> "인벤토리 공간 부족";
                default -> "상품 설정 오류";
            });
            for(int i=0;i<plan.contents().size();i++)inv.items.set(i,plan.contents().get(i));
            // Once storage is committed, a display-sync failure must never report a failed exchange.
            try{inv.setChanged();player.containerMenu.broadcastChanges();}catch(RuntimeException ignored){}
            return DynamicListApi.ClickResult.ok(p.title()+" "+terms.quantity()+"개 "+(buy?"구매":"판매")+" 완료",true);
        }catch(Exception|LinkageError ex){
            return new DynamicListApi.ClickResult(false,ex instanceof IOException&&ex.getMessage()!=null?ex.getMessage():"에메랄드 거래 실패",true);
        }
    }

    static DynamicListApi.ClickResult trade(ServerPlayer player, String layoutName, JsonObject layout, Object identity,
            ShopCatalog.Product p, boolean buy, int units, String expectedBackend) {
        try {
            authorize(player,identity);
            ShopCatalog.Terms terms;
            try { terms = ShopCatalog.terms(p, buy, units); }
            catch (IllegalArgumentException ex) { throw new IOException("거래 방향 또는 수량 오류"); }
            int q = terms.quantity();
            long price = terms.price();
            var id = ResourceLocation.tryParse(p.itemId());
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) throw new IOException("상품 없음");
            var item = new ItemStack(BuiltInRegistries.ITEM.get(id));
            if (item.isEmpty()) throw new IOException("빈 상품");
            var bank = bank(player, layout, p);
            if (!backend(bank).equals(expectedBackend)) throw new IOException("경제 연결이 변경되었습니다. 목록을 갱신하세요.");
            var stock = buy ? new ServerEconomy.Stock(layoutName, stockData(p), player, q) : null;
            ServerEconomy.executeTrade(player, item, q, price, buy, bank, stock);
            try {
                Files.writeString(ServerEconomy.root(player).resolve("transactions.log"), java.time.Instant.now() + " " +
                    player.getUUID() + " " + layoutName + " catalog:" + p.id() + " " + (buy ? "BUY" : "SELL") + " " + q +
                    " " + price + " " + backend(bank) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException ignored) { ServerEconomy.msg(player, "거래 기록 저장 실패"); }
            return DynamicListApi.ClickResult.ok(p.title() + " " + q + "개 " + (buy ? "구매" : "판매") + " 완료", true);
        } catch (Exception | LinkageError ex) {
            return new DynamicListApi.ClickResult(false, ex instanceof IOException && ex.getMessage() != null ? ex.getMessage() : "경제 거래 실패", true);
        }
    }
}
