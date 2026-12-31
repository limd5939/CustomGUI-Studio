package dev.customgui;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

final class ResourceAuditScreen extends ScaledScreen {
    final DiagnosticsScreen owner;
    final ResourceAudit.Report report;
    List<ResourceAudit.Entry> rows=List.of();
    int page,filter;
    String status="";
    ResourceAuditScreen(DiagnosticsScreen owner){
        super(Component.literal("미디어 사용 현황"));
        this.owner=owner;
        var needed=new LinkedHashSet<String>();
        for(var a:owner.owner.l.elements)if(a!=null)try{needed.addAll(refs(a));}catch(RuntimeException ignored){}
        ResourceAudit.Report data;
        try{data=ResourceAudit.inspect(ClientWorkspace.root().resolve("textures"),needed);}
        catch(Exception e){data=new ResourceAudit.Report(List.of(),false);status="미디어 목록 조회 실패";}
        report=data;
        refresh();
    }
    void refresh(){
        rows=report.entries().stream().filter(e->filter==0?e.referenced():filter==1?!e.referenced():true).toList();
        page=0;
    }
    int pw(){return Math.min(450,width-16);}
    int px(){return(width-pw())/2;}
    int py(){return(height-246)/2;}
    int pages(){return Math.max(1,(rows.size()+5)/6);}
    void btn(String label,int x,int y,int w,Runnable action){addRenderableWidget(new StudioButton(label,x,y,w,20,action));}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,third=(w-8)/3;
        String[] labels={"현재 GUI 사용","현재 GUI 미사용","전체 미디어"};
        for(int i=0;i<3;i++){final int k=i;btn((filter==i?"• ":"")+labels[i],x+i*(third+4),y+27,third,()->{filter=k;refresh();rebuildWidgets();});}
        btn("‹",x,y+216,32,()->page=Math.max(0,page-1));
        btn("›",x+36,y+216,32,()->page=Math.min(pages()-1,page+1));
        btn("돌아가기",x+w-75,y+216,75,this::onClose);
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),246);
        g.drawString(font,"미디어 사용 현황 · "+rows.size()+"개",x,y+9,EditorTheme.TEXT,false);
        for(int i=0;i<6&&page*6+i<rows.size();i++){
            var row=rows.get(page*6+i);int ry=y+55+i*23;
            EditorTheme.button(g,x,ry,w,21,0xff292f38,false);
            String size=row.missing()?"누락":row.bytes()<0?"—":Math.max(1,(row.bytes()+1023)/1024)+" KB";
            g.drawString(font,font.plainSubstrByWidth(row.name(),w-65),x+6,ry+6,row.missing()?0xffff9999:EditorTheme.TEXT,false);
            g.drawString(font,size,x+w-6-font.width(size),ry+6,EditorTheme.MUTED,false);
        }
        if(rows.isEmpty())g.drawCenteredString(font,"표시할 미디어 없음",width/2,y+95,EditorTheme.MUTED);
        String note=status.isBlank()?(report.limited()?"최대 2000개 검사 · 파일 삭제 없음":"미사용은 현재 GUI 기준 · 다른 GUI에서 사용 가능"):status;
        g.drawString(font,font.plainSubstrByWidth(note,w),x,y+199,EditorTheme.MUTED,false);
        g.drawString(font,(page+1)+"/"+pages(),x+76,y+222,EditorTheme.TEXT,false);
        renderControls(g,mx,my,d);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
