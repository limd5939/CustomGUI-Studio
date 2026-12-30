package dev.customgui;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

final class DiagnosticsScreen extends ScaledScreen {
    final Editor owner; final List<LayoutDiagnostics.Issue> issues; final Runnable confirmed;
    int page;
    DiagnosticsScreen(Editor owner,List<LayoutDiagnostics.Issue> issues,Runnable confirmed){
        super(Component.literal("GUI 제작 검사"));this.owner=owner;this.issues=issues;this.confirmed=confirmed;
    }
    int pw(){return Math.min(440,width-12);}int px(){return (width-pw())/2;}int py(){return (height-246)/2;}
    int pages(){return Math.max(1,(issues.size()+4)/5);}
    void btn(String text,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(text,x,y,w,20,r));}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;
        btn("<",x,y+188,30,()->page=Math.max(0,page-1));
        btn(">",x+34,y+188,30,()->page=Math.min(pages()-1,page+1));
        if(confirmed!=null){
            btn("편집 계속",x,y+220,h,this::onClose);
            btn("검토 후 저장",x+h+4,y+220,h,()->{minecraft.setScreen(owner);confirmed.run();});
        }else btn("돌아가기",x,y+220,w,this::onClose);
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),246);
        g.drawString(font,"GUI 제작 검사 · "+issues.size()+"개 확인 사항",x,y+10,EditorTheme.TEXT,false);
        g.drawString(font,"페이지 "+owner.l.pages+" · 요소 "+owner.l.elements.size(),x,y+29,0xffb8c5d4,false);
        if(issues.isEmpty())g.drawString(font,"확인 사항 없음",x,y+60,0xff9fd8b6,false);
        for(int i=0;i<5&&page*5+i<issues.size();i++){
            var issue=issues.get(page*5+i);int yy=y+49+i*27;
            g.drawString(font,font.plainSubstrByWidth(issue.label(),w),x,yy,0xffe4e8ef,false);
            g.drawString(font,font.plainSubstrByWidth(issue.detail(),w),x,yy+12,0xffe6c599,false);
        }
        g.drawString(font,(page+1)+"/"+pages(),x+74,y+194,0xffb8c5d4,false);
        renderControls(g,mx,my,d);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
