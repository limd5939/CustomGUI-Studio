package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Condition is visual only and cannot grant server permissions. */
final class TimelineConditionPanel extends Studio.ScaledScreen {
    private final TimelinePanel parent;
    private final TimelineMotion.Settings target;
    private final ElementMotion.Settings draft;
    private boolean hide;
    private StudioField held,health;
    private String status="";
    TimelineConditionPanel(TimelinePanel parent,TimelineMotion.Settings target){
        super(Component.literal("타임라인 조건"));this.parent=parent;this.target=target;
        draft=target.condition.sanitized();hide=target.hideWhenFalse;
    }
    private int pw(){return Math.min(318,width-8);}
    private int px(){return (width-pw())/2;}
    private int py(){return Math.max(2,(height-192)/2);}
    private void btn(String name,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(name,x,y,w,19,r));}
    private boolean read(){
        try{int n=Integer.parseInt(health.getValue());if(n<1||n>100)throw new IllegalArgumentException();draft.health=n;draft.heldItem=held.getValue();return true;}
        catch(IllegalArgumentException e){status="체력은 1~100%로 입력하세요";return false;}
    }
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;
        int i=ElementMotion.CONDITIONS.indexOf(draft.condition);
        btn("조건: "+ElementMotion.CONDITION_LABELS.get(i)+" ▾",x,y+24,w,()->{if(read())openChoices(ElementMotion.CONDITION_LABELS,i,x,y+24,w,19,k->{draft.condition=ElementMotion.CONDITIONS.get(k);rebuildWidgets();});});
        btn("반전: "+(draft.invert?"ON":"OFF"),x,y+47,h,()->{if(read()){draft.invert=!draft.invert;rebuildWidgets();}});
        btn(hide?"불충족: 숨김":"불충족: 원상 표시",x+h+4,y+47,h,()->{if(read()){hide=!hide;rebuildWidgets();}});
        held=new StudioField(font,x,y+82,w,17,Component.literal("주 손 아이템 ID"));held.setMaxLength(128);held.setValue(draft.heldItem);addRenderableWidget(held);
        health=new StudioField(font,x,y+116,w,17,Component.literal("체력 %"));health.setMaxLength(3);health.setValue(""+draft.health);addRenderableWidget(health);
        btn("취소",x,y+165,h,this::onClose);
        btn("적용",x+h+4,y+165,h,()->{if(read()){target.condition=draft.sanitized();target.hideWhenFalse=hide;onClose();}});
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px()+10,y=py();panel(g,px(),y,pw(),192);
        g.drawString(font,"타임라인 재생 조건",x,y+8,EditorTheme.TEXT,false);
        g.drawString(font,"주 손 아이템 ID",x,y+71,0xffaab8c8,false);
        g.drawString(font,"체력 이하 (%)",x,y+105,0xffaab8c8,false);
        g.drawString(font,status.isBlank()?"조건 충족 트리거: 충족되는 순간 재생":status,x,y+145,0xffaab8c8,false);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
