package dev.customgui;
import java.util.*;
import dev.customgui.api.DynamicListApi;

public class QuickTradeTest {
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args){
        check(QuickTrade.action(0,true,true)==QuickTrade.Action.BUY,"left buys");
        check(QuickTrade.action(1,true,true)==QuickTrade.Action.SELL,"right sells");
        check(QuickTrade.action(1,true,false)==QuickTrade.Action.NONE,"buy-only right rejected");
        check(QuickTrade.action(0,false,true)==QuickTrade.Action.NONE,"sell-only left rejected");
        check(QuickTrade.action(2,true,true)==QuickTrade.Action.NONE,"middle ignored");
        var old=new ShopCatalog.Product("p","석탄","minecraft:coal",8,1,"both","vault",100,50,64,10,50);
        check(!old.directTrade(),"old products keep trade dialog");
        var direct=new ShopCatalog.Product("p","석탄","minecraft:coal",8,1,"both","vault",100,50,64,10,50,"골드","%row_field_trade_hint%",true);
        check(ShopCatalog.sanitize(List.of(direct)).get(0).directTrade(),"direct mode survives normalization");
        check(ShopCatalog.terms(direct,true,1).equals(new ShopCatalog.Terms(8,100)),"one bundle buys");
        check(ShopCatalog.terms(direct,false,1).equals(new ShopCatalog.Terms(8,50)),"one bundle sells");
        var r=ShopCatalog.row(direct,"1000","Vault",10,50);
        check(r.detail().equals("좌클릭 구매 · 우클릭 판매"),"custom hint");
        var fields=new LinkedHashMap<>(r.fields());
        fields.put("backend","vault");
        var cleaned=DynamicListApi.sanitize(List.of(new DynamicListApi.Row(r.id(),r.title(),r.detail(),r.itemId(),fields)),1).get(0);
        check(cleaned.fields().size()==12 && "vault".equals(cleaned.fields().get("backend")) && "즉시 거래".equals(cleaned.fields().get("trade_mode")),"backend not dropped by field cap");
        var barter=new ShopCatalog.Product("e","나무","minecraft:oak_log",4,2,"sell","emerald",100,50,1,0,0,"","",true);
        check(ShopCatalog.valid(barter) && ShopCatalog.wire(List.of(barter)).get(0).get("side").equals("sell"),"legacy exchange mode unchanged on wire");
        check(QuickTrade.action(1,barter.buys(),barter.sells())==QuickTrade.Action.SELL,"barter right sell");
        check(old.stockId().equals(direct.stockId()),"trade mode does not reset stock");
        // Explicit mode controls mouse mapping without changing the underlying product direction.
        check(QuickTrade.action(0,true,true,"buy")==QuickTrade.Action.BUY,"buy button left");
        check(QuickTrade.action(1,true,true,"buy")==QuickTrade.Action.NONE,"buy button right ignored");
        check(QuickTrade.action(0,true,true,"sell")==QuickTrade.Action.SELL,"sell button left");
        check(QuickTrade.action(1,true,true,"sell")==QuickTrade.Action.NONE,"sell button right ignored");
        check(QuickTrade.action(0,true,false,"sell")==QuickTrade.Action.NONE,"disabled sell cannot trade");
        check(QuickTrade.action(0,false,true,"buy")==QuickTrade.Action.NONE,"disabled buy cannot trade");
        check(QuickTrade.action(1,false,true,null)==QuickTrade.Action.SELL,"old save retains right click sell");
        check(!QuickTrade.permits(false,true,true,"buy"),"server rejects opposite buy-only action");
        check(QuickTrade.permits(false,true,true,"sell"),"server permits sell-only action");
        check(!QuickTrade.permits(true,true,true,"sell"),"server rejects opposite sell-only action");
        var leftSell=new ShopCatalog.Product("p","석탄","minecraft:coal",8,1,"both","vault",100,50,64,10,50,"골드","%row_field_trade_hint%",true,"sell");
        var normalized=ShopCatalog.sanitize(List.of(leftSell)).get(0);
        check(normalized.quickMode().equals("sell") && normalized.stockId().equals(direct.stockId()),"mode persists without changing stock");
        check(ShopCatalog.row(normalized,"1000","Vault",10,50).detail().equals("좌클릭 판매"),"sell-only hint");
        check(QuickTrade.uniqueIndex(List.of("slot1","slot2"),"slot2"::equals)==1,"target resolves after reordering");
        check(QuickTrade.uniqueIndex(List.of("slot2","slot1"),"slot2"::equals)==0,"stable ID not old index");
        check(QuickTrade.uniqueIndex(List.of("slot1"),"slot2"::equals)==-1,"missing target rejected");
        check(QuickTrade.uniqueIndex(List.of("slot2","slot2"),"slot2"::equals)==-1,"ambiguous target rejected");
        check(QuickTrade.units(false,64,64)==1,"normal click is one bundle");
        check(QuickTrade.units(true,0,64)==8,"old save gets default bulk count");
        check(QuickTrade.units(true,16,3)==3,"shift obeys configured max units");
        check(QuickTrade.units(true,999,4096)==64,"shift setting bounded");
        check(QuickTrade.units(true,1,64)==1,"single bundle shift setting");
        check(direct.quickUnits(true)==8,"existing saved product bulk");
        check(ShopCatalog.terms(direct,true,direct.quickUnits(true)).equals(new ShopCatalog.Terms(64,800)),"buy bulk price and quantity");
        check(ShopCatalog.terms(direct,false,direct.quickUnits(true)).equals(new ShopCatalog.Terms(64,400)),"sell bulk price and quantity");
        check(ShopCatalog.barterTerms(barter,false,barter.quickUnits(true)).equals(new ShopCatalog.Terms(32,16)),"emerald barter bulk ignores obsolete money max");
        try { ShopCatalog.barterTerms(barter,true,8);throw new AssertionError("wrong direction accepted"); } catch(IllegalArgumentException expected){}
        try { ShopCatalog.barterTerms(barter,false,65);throw new AssertionError("oversized barter accepted"); } catch(IllegalArgumentException expected){}
        var bulk=new ShopCatalog.Product("p","석탄","minecraft:coal",8,1,"both","vault",100,50,10,0,0,"","",true,"split",16,"상품 %item%\\nShift %shift_quantity%개");
        var cleanBulk=ShopCatalog.find(List.of(bulk),"p");
        check(cleanBulk.quickUnits(true)==10 && cleanBulk.shiftBundles()==16,"bulk preferences survive serialization model normalization");
        check(QuickTrade.tooltip(cleanBulk.quickTip(),"구매",8,10,"석탄","100","50").equals("상품 석탄\nShift 80개"),"custom tooltip variables and escaped newline");
        check(QuickTrade.tooltip("","좌클릭 구매",8,8,"석탄","100","50").contains("Shift+클릭 = 64개"),"automatic tooltip quantity");
        // Regression: expansion clears staging; row metadata (including backend) stays readable.
        var staging=new LinkedHashMap<String,DynamicListApi.Snapshot>();
        staging.put("1:scroll",new DynamicListApi.Snapshot(List.of(cleaned),"",true));
        var applied=AppliedRows.capture(staging);
        staging.clear();
        check(AppliedRows.find(applied,"1:scroll","p").fields().get("backend").equals("vault"),"applied rows survive staging clear");
        check(AppliedRows.find(applied,"1:other","p")==null,"no cross-container row lookup");
        check(AppliedRows.find(applied,"1:scroll","wrong")==null,"missing row rejected");
        check(ShopCatalog.find(List.of(bulk),"unknown")==null,"missing linked API product fails closed");
        System.out.println("QuickTradeTest PASS");
    }
}
