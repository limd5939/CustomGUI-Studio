package dev.customgui;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** One outstanding direct trade per runtime screen. Results are correlated; never automatically retried. */
final class QuickTradeClient {
    private static int sequence;
    private final Studio.Editor owner;
    private int pendingId, slotIndex=-1, count;
    private boolean buy, catalog, timedOut;
    private String title="";
    private long sentAt;
    QuickTradeClient(Studio.Editor owner){this.owner=owner;}

    boolean busy(){return pendingId!=0;}
    void tick(){
        if(busy()&&!timedOut&&System.nanoTime()-sentAt>5_000_000_000L){
            timedOut=true;
            owner.dynamicNotice("error","거래 응답 지연 · 잔액 확인 또는 GUI 다시 열기","","");
        }
    }
    private boolean start(boolean isCatalog,boolean buying,String name,int amount,int index){
        if(!owner.shopEnabled())return false;
        if(owner.parent!=null){owner.dynamicNotice("미리보기 · "+(buying?"구매 ":"판매 ")+amount+"개 (실제 거래 없음)");return false;}
        if(busy()||sentAt!=0&&System.nanoTime()-sentAt<400_000_000L)return false;
        if(++sequence<=0)sequence=1;
        pendingId=sequence;
        catalog=isCatalog;buy=buying;title=name;count=amount;slotIndex=index;
        timedOut=false;sentAt=System.nanoTime();
        return true;
    }
    void clickElement(Studio.Element a,int button){
        if(!owner.shopEnabled())return;
        var product="button".equals(a.type)?ShopCatalog.find(owner.l.shopProducts,a.quickCatalogId):null;
        Studio.Element target="slot".equals(a.type)?a:Studio.quickTarget(owner.l,a);
        if(product==null&&target==null){owner.dynamicNotice("error","연결 상품을 확인하세요","","");return;}
        boolean shift=net.minecraft.client.gui.screens.Screen.hasShiftDown();
        var action=QuickTrade.action(button,product!=null?product.buys():target.buy,product!=null?product.sells():target.sell,a.quickMode);
        if(action==QuickTrade.Action.NONE){owner.dynamicNotice("error","해당 거래 방향은 비활성화되어 있습니다","","");return;}
        int index=owner.l.elements.indexOf(a),targetIndex=product!=null?-1:owner.l.elements.indexOf(target);
        if(index<0||(product==null&&targetIndex<0))return;
        String name=product!=null?product.title():target.value;
        if(product==null)try{name=Studio.stack(target).getHoverName().getString();}catch(Exception ignored){}
        int units=product!=null?product.quickUnits(shift):QuickTrade.units(shift,target.shiftBundles,target.maxUnits);
        int quantity=(product!=null?product.quantity():target.quantity)*units;
        if(!start(false,action==QuickTrade.Action.BUY,name,quantity,targetIndex))return;
        try{
            byte[] payload=ByteBuffer.allocate(5).put((byte)button).putInt(pendingId).array();
            Sync.NET.sendToServer(new Sync.Packet(38,owner.name,index,shift?2:1,payload));
        }catch(RuntimeException ex){failSend();}
    }
    void clickCatalog(Studio.Element a,ShopCatalog.Product product,int button){
        if(!owner.shopEnabled())return;
        var action=QuickTrade.action(button,product.buys(),product.sells(),product.quickMode());
        if(action==QuickTrade.Action.NONE){owner.dynamicNotice("error","해당 거래 방향은 비활성화되어 있습니다","","");return;}
        boolean shift=net.minecraft.client.gui.screens.Screen.hasShiftDown();
        int quantity=product.quantity()*product.quickUnits(shift);
        if(owner.parent!=null){start(true,action==QuickTrade.Action.BUY,product.title(),quantity,-1);return;}
        if(!a.dynamicSelectable)return;
        var row=owner.dynamicClient.row(a.dynamicContainer,product.id());
        String token=owner.l.dynamicToken;
        if(row==null||token==null||token.isBlank()){
            owner.dynamicClient.request(false);
            owner.dynamicNotice("error","상품 목록 확인 중 · 잠시 후 다시 클릭하세요","","");return;
        }
        String backend=row.fields().getOrDefault("backend","");
        if(product.money()&&!Set.of("vault","internal").contains(backend)){
            owner.dynamicNotice("error","경제 연동 또는 잔액 조회 확인 필요","","");return;
        }
        if(!owner.dynamicClient.claimClick())return;
        if(!start(true,action==QuickTrade.Action.BUY,product.title(),quantity,-1))return;
        String payload=token+"\n"+a.dynamicContainer+"\n"+product.id()+"\n"+button+"\n"+(shift?"1":"0")+"\n"+(product.money()?backend:"emerald");
        try{Sync.NET.sendToServer(new Sync.Packet(21,owner.name,pendingId,0,payload.getBytes(StandardCharsets.UTF_8)));}
        catch(RuntimeException ex){failSend();}
    }
    private void failSend(){
        pendingId=0;owner.dynamicNotice("error","거래 요청 전송 실패","","");
    }
    boolean catalogResult(int id){
        if(!catalog||id<=0||id!=pendingId)return false;
        pendingId=0;
        return true;
    }
    void slotResult(Sync.Packet p){
        if(catalog||p.index()<=0||p.index()!=pendingId)return;
        try {
            String[] parts=new String(p.data(),StandardCharsets.UTF_8).split("\n",2);
            double balance=Double.parseDouble(parts[0]);
            if(Double.isFinite(balance))owner.balance=balance;
            String message=parts.length>1?parts[1]:"거래 응답 확인";
            owner.dynamicNotice(p.count()==1?(buy?"buy":"sell"):"error",message,title,Integer.toString(p.count()==1?count:0));
            if(slotIndex>=0)try{ClientSync.stock(owner.name,slotIndex);}catch(RuntimeException ignored){}
        }catch(RuntimeException e){owner.dynamicNotice("error","거래 응답 확인 · 잔액을 확인하세요","","");}
        finally{pendingId=0;}
    }
}
