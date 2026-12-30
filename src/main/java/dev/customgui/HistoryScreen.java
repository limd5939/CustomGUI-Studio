package dev.customgui;

import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Server-side saved layouts, not unsaved edits or player state. */
final class HistoryScreen extends ScaledScreen {
    private static int nextRequest;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    private final GuiManagerScreen owner;
    final String name;
    private List<HistoryStore.Entry> entries=List.of();
    private String revision="",status="서버 이력 요청 중";
    private int page,request,selected=-1;
    private long started;
    private boolean busy,initialized,restoring;
    HistoryScreen(GuiManagerScreen owner,String name){
        super(Component.literal("GUI 저장 이력"));
        this.owner=owner;this.name=name;
    }
    private int w(){return Math.min(width-16,430);}
    private int x(){return (width-w())/2;}
    private int h(){return Math.min(height-16,300);}
    private int y(){return (height-h())/2;}
    private int per(){return Math.max(1,(h()-112)/25);}
    private int pages(){return Math.max(1,(entries.size()+per()-1)/per());}
    private void button(String label,int xx,int yy,int ww,Runnable action){
        addRenderableWidget(new StudioButton(label,xx,yy,ww,20,action));
    }
    @Override protected void init(){
        setupUi();page=Math.min(page,pages()-1);
        int xx=x()+10,yy=y()+h()-30,ww=w()-20;
        button("‹",xx,yy,27,()->{if(!busy)page=Math.max(0,page-1);});
        button("›",xx+31,yy,27,()->{if(!busy)page=Math.min(pages()-1,page+1);});
        button("새로고침",xx+62,yy,66,()->{if(!busy)refreshHistory();});
        button("복구",xx+132,yy,66,this::confirm);
        button("돌아가기",xx+ww-67,yy,67,this::onClose);
        if(!initialized){initialized=true;refreshHistory();}
    }
    private void send(int kind,byte[] data){
        request=++nextRequest & Integer.MAX_VALUE;
        started=System.nanoTime();busy=true;restoring=kind==36;
        try { Sync.NET.sendToServer(new Sync.Packet(kind,name,request,0,data)); }
        catch(RuntimeException ex){busy=false;restoring=false;status="서버 연결 실패";}
    }
    private void refreshHistory(){
        revision="";selected=-1;entries=List.of();page=0;status="서버 이력 요청 중";
        send(34,new byte[0]);
    }
    private void confirm(){
        if(busy||revision.isEmpty()||selected<0||selected>=entries.size()){if(!busy)status="복구할 저장본을 선택하세요";return;}
        var entry=entries.get(selected);
        String expected=revision;
        minecraft.setScreen(new StudioConfirm(ok->{
            minecraft.setScreen(this);
            if(ok){status="복구 요청 중";send(36,(entry.id()+"\n"+expected).getBytes(StandardCharsets.UTF_8));}
        },Component.literal("이전 저장본 복구"),Component.literal("선택한 GUI 저장본으로 교체합니다. 현재 저장본은 먼저 백업됩니다. 기존 플레이어 데이터는 변경하지 않습니다."),"복구","취소"));
    }
    void receive(Sync.Packet p){
        if(!busy||p.count()!=request||!name.equals(p.name())||p.kind()!=(restoring?37:35))return;
        busy=false;
        String message=new String(p.data(),StandardCharsets.UTF_8);
        if(p.index()!=1){status=message;return;}
        if(restoring){
            restoring=false;
            ManagerThumbs.delete(name);owner.thumbs.clear();owner.status=message;
            refreshHistory();status=message+" · 목록 갱신 중";
            return;
        }
        try {
            var listing=new Gson().fromJson(message,HistoryStore.Listing.class);
            if(listing==null||listing.entries()==null||listing.entries().size()>HistoryStore.LIMIT||listing.revision()==null||!listing.revision().matches("[a-f0-9]{64}"))throw new IllegalArgumentException();
            entries=List.copyOf(listing.entries());revision=listing.revision();page=0;selected=-1;
            status=entries.isEmpty()?"아직 이전 저장본이 없습니다":"이전 저장본 "+entries.size()+"개 · 선택 후 복구";
        }catch(RuntimeException ex){status="이력 데이터 오류";revision="";entries=List.of();}
    }
    @Override public void tick(){
        super.tick();
        if(busy&&System.nanoTime()-started>120_000_000_000L){busy=false;restoring=false;revision="";status="응답 시간 초과 · 새로고침하세요";}
    }
    private String reason(String kind){return switch(kind){case "save"->"저장 전";case "restore"->"복구 전";case "delete"->"삭제 전";default->"이전 저장";};}
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);panel(g,x(),y(),w(),h());
        int xx=x()+10,yy=y();
        g.drawString(font,"GUI 저장 이력",xx,yy+10,EditorTheme.TEXT,false);
        g.drawString(font,font.plainSubstrByWidth(name,w()-20),xx,yy+25,EditorTheme.MUTED,false);
        g.drawString(font,"최근 20개 · 현재 저장본은 목록에 포함되지 않음",xx,yy+40,EditorTheme.MUTED,false);
        for(int i=0;i<per()&&page*per()+i<entries.size();i++){
            int index=page*per()+i,row=yy+54+i*25;
            var e=entries.get(index);
            boolean hover=mx>=xx&&mx<xx+w()-20&&my>=row&&my<row+22;
            EditorTheme.button(g,xx,row,w()-20,22,index==selected?EditorTheme.SELECTED:hover?0xff36414e:0xff292f38,index==selected);
            g.drawString(font,DATE.format(Instant.ofEpochMilli(e.time()))+"  ·  "+reason(e.reason()),xx+6,row+7,EditorTheme.TEXT,false);
            String size=Math.max(1,(e.bytes()+1023)/1024)+" KB";
            g.drawString(font,size,xx+w()-26-font.width(size),row+7,EditorTheme.MUTED,false);
        }
        if(entries.isEmpty())g.drawCenteredString(font,busy?"불러오는 중...":"저장 이력 없음",width/2,yy+90,EditorTheme.MUTED);
        String count=(page+1)+"/"+pages();
        g.drawString(font,count,x()+w()-10-font.width(count),yy+10,EditorTheme.MUTED,false);
        g.drawString(font,font.plainSubstrByWidth(status,w()-20),xx,yy+h()-49,EditorTheme.MUTED,false);
        renderControls(g,mx,my,d);
    }
    @Override boolean clickUi(double mx,double my,int b){
        if(b==0&&!busy&&mx>=x()+10&&mx<x()+w()-10&&my>=y()+54&&my<y()+54+per()*25){
            int row=(int)(my-y()-54)/25,index=page*per()+row;
            if(index<entries.size()&&(int)(my-y()-54)%25<22)selected=index;
            return true;
        }
        return super.clickUi(mx,my,b);
    }
    @Override boolean scrollUi(double mx,double my,double delta){
        if(!busy&&my>=y()+54&&my<y()+54+per()*25){page=Math.max(0,Math.min(pages()-1,page+(delta<0?1:-1)));return true;}
        return super.scrollUi(mx,my,delta);
    }
    @Override public void onClose(){
        if(restoring&&busy){status="복구 요청 처리 중";return;}
        minecraft.setScreen(owner);
    }
}
