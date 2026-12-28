package dev.customgui;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Per-axis stretch and edge-relative spacing; edits are staged until Apply. */
final class ResponsiveSizingPanel extends ScaledScreen {
    private final Editor owner;
    private final Element primary;
    private final ResponsiveLayout.Anchor draft;
    private final List<Element> targets;
    private boolean batch,didEdit;
    private final boolean canStretch,linked;
    ResponsiveSizingPanel(Editor editor){
        super(Component.literal("요소 자동 크기 / 간격"));owner=editor;
        var markers=ScrollScene.markers(owner.l);var folders=ScrollScene.folders(owner.l);
        var eligible=owner.l.elements.stream().filter(e->(e.page==0||e.page==owner.currentPage)&&!e.locked&&!e.dynamicGenerated&&!e.dynamicTemplateHidden&&ScrollScene.owner(e,markers,folders)==null).toList();
        Element a=owner.selected;
        if(!owner.activeFolder.isBlank()){
            Element marker=ScrollScene.marker(owner.l,owner.currentPage,owner.activeFolder);
            if(marker!=null)a=marker;
        }
        primary=a!=null&&eligible.contains(a)?a:null;
        draft=primary==null||primary.anchor==null?new ResponsiveLayout.Anchor():primary.anchor.clean();
        canStretch=primary!=null&&ResponsiveLayout.canStretch(primary.type);
        linked=primary!=null&&"linked".equals(draft.mode);
        var list=new ArrayList<Element>();
        if(primary!=null)list.add(primary);
        for(Element e:owner.group)if(eligible.contains(e)&&!list.contains(e))list.add(e);
        targets=List.copyOf(list);
    }
    private int pw(){return Math.min(350,width-8);}
    private int px(){return (width-pw())/2;}
    private int py(){return Math.max(2,(height-232)/2);}
    private void btn(String label,int x,int y,int w,Runnable run,boolean enabled){
        var b=new StudioButton(label,x,y,w,19,run);b.active=enabled;addRenderableWidget(b);
    }
    private String state(boolean b){return b?"ON":"OFF";}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,half=(w-4)/2;
        btn("가로 자동 크기: "+state(draft.stretchX),x,y+47,half,()->{draft.stretchX=!draft.stretchX;didEdit=true;rebuildWidgets();},canStretch);
        btn("세로 자동 크기: "+state(draft.stretchY),x+half+4,y+47,half,()->{draft.stretchY=!draft.stretchY;didEdit=true;rebuildWidgets();},canStretch);
        btn("대상 오른쪽 유지: "+state(draft.followRight),x,y+103,half,()->{draft.followRight=!draft.followRight;didEdit=true;rebuildWidgets();},linked);
        btn("대상 아래쪽 유지: "+state(draft.followBottom),x+half+4,y+103,half,()->{draft.followBottom=!draft.followBottom;didEdit=true;rebuildWidgets();},linked);
        btn((batch?"✓ ":"□ ")+"선택 요소 일괄 ("+targets.size()+")",x,y+143,half,()->{batch=!batch;rebuildWidgets();},primary!=null);
        btn("크기 / 간격 초기화",x+half+4,y+143,half,()->{draft.stretchX=draft.stretchY=draft.followRight=draft.followBottom=false;didEdit=true;rebuildWidgets();},primary!=null);
        btn("취소",x,y+204,half,this::onClose,true);
        var b=new StudioButton("적용",x+half+4,y+204,half,19,()->{
            if(primary!=null&&(didEdit||batch)){
                owner.checkpoint();
                for(Element e:batch?targets:List.of(primary)){
                    var a=e.anchor==null?new ResponsiveLayout.Anchor():e.anchor.clean();
                    if(ResponsiveLayout.canStretch(e.type)&&canStretch){a.stretchX=draft.stretchX;a.stretchY=draft.stretchY;}
                    if("linked".equals(a.mode)&&linked){a.followRight=draft.followRight;a.followBottom=draft.followBottom;}
                    e.anchor=a;
                }
            }
            onClose();
        });b.active=primary!=null;b.primaryAction=true;addRenderableWidget(b);
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px()+10,y=py();panel(g,px(),y,pw(),232);
        g.drawString(font,"요소 자동 크기 / 간격",x,y+8,EditorTheme.TEXT,false);
        String n=primary==null?"잠기지 않은 요소 또는 스크롤 컨테이너 선택":(primary.layerName.isBlank()?primary.type:primary.layerName);
        g.drawString(font,font.plainSubstrByWidth(n,pw()-20),x,y+26,0xffaab8c8,false);
        g.drawString(font,"화면 여백만큼 늘리기 / 줄이기",x,y+36,0xffaab8c8,false);
        g.drawString(font,"지원: 이미지 · 버튼 · 스크롤 영역",x,y+72,0xffaab8c8,false);
        g.drawString(font,"연결 대상 크기 변화에 맞춰 간격 유지",x,y+90,0xffaab8c8,false);
        g.drawString(font,linked?"연결 대상의 오른쪽 / 아래쪽 이동량 추가":"먼저 반응형 GUI / 앵커에서 다른 요소에 연결",x,y+128,0xffaab8c8,false);
        g.drawString(font,"스크롤 내부 요소는 원본 크기 유지",x,y+171,0xffaab8c8,false);
        g.drawString(font,"권장: 늘릴 요소는 화면 중앙 앵커 사용",x,y+184,0xffaab8c8,false);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
