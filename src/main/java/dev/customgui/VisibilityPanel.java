package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

final class VisibilityPanel extends ScaledScreen {
    final Editor owner; final Element element; final VisibilityRules.Settings draft;
    int selected; StudioField key,value; String status="";
    VisibilityPanel(Editor owner,Element e){super(Component.literal("고급 표시 조건"));this.owner=owner;element=e;draft=e.visibility==null?new VisibilityRules.Settings():e.visibility.copy();}
    int pw(){return Math.min(420,width-12);} int px(){return (width-pw())/2;} int py(){return (height-254)/2;}
    void btn(String label,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(label,x,y,w,20,r));}
    boolean collect(){if(draft.rules.isEmpty()||key==null)return true;var r=draft.rules.get(selected);r.key=key.getValue().trim();r.value=value.getValue().trim();return true;}
    @Override protected void init(){
        setupUi();key=value=null;int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;
        btn(draft.any?"하나라도 충족 (OR)":"모두 충족 (AND)",x,y+27,w,()->{collect();draft.any=!draft.any;rebuildWidgets();});
        btn("+ 조건 추가",x,y+51,h,()->{collect();if(draft.rules.size()<VisibilityRules.MAX){draft.rules.add(new VisibilityRules.Rule());selected=draft.rules.size()-1;rebuildWidgets();}});
        btn("조건 삭제",x+h+4,y+51,h,()->{if(!draft.rules.isEmpty()){collect();draft.rules.remove(selected);selected=Math.max(0,selected-1);rebuildWidgets();}});
        if(!draft.rules.isEmpty()){
            var r=draft.rules.get(selected);
            var names=draft.rules.stream().map(a->VisibilityRules.LABELS.get(Math.max(0,VisibilityRules.TYPES.indexOf(a.type)))).toList();
            btn("조건 "+(selected+1)+"/"+draft.rules.size()+" · "+names.get(selected)+" ▾",x,y+75,w,()->{collect();openChoices(names,selected,x,y+75,w,20,i->{selected=i;rebuildWidgets();});});
            int t=Math.max(0,VisibilityRules.TYPES.indexOf(r.type)),o=Math.max(0,VisibilityRules.OPS.indexOf(r.op));
            btn(VisibilityRules.LABELS.get(t)+" ▾",x,y+99,h,()->{collect();openChoices(VisibilityRules.LABELS,t,x,y+99,h,20,i->{r.type=VisibilityRules.TYPES.get(i);r.op="eq";r.value=i==4?"50":i==5?"minecraft:diamond":i>=6?"": "true";r.key="";rebuildWidgets();});});
            btn(VisibilityRules.OP_LABELS.get(o)+" ▾",x+h+4,y+99,h,()->{collect();openChoices(VisibilityRules.OP_LABELS,o,x+h+4,y+99,h,20,i->{r.op=VisibilityRules.OPS.get(i);rebuildWidgets();});});
            key=new StudioField(font,x,y+135,h,18,Component.literal("API 필드"));key.setMaxLength(32);key.setValue(r.key==null?"":r.key);key.setEditable("api".equals(r.type)||"var".equals(r.type));addRenderableWidget(key);
            value=new StudioField(font,x+h+4,y+135,h,18,Component.literal("비교 값"));value.setMaxLength(128);value.setValue(r.value==null?"":r.value);addRenderableWidget(value);
            if(t<4)btn("true / false 전환",x,y+160,w,()->{collect();r.value="true".equals(r.value)?"false":"true";rebuildWidgets();});
        }
        btn("취소",x,y+226,h,this::onClose);
        btn("적용",x+h+4,y+226,h,()->{collect();if(draft.rules.stream().anyMatch(r->!VisibilityRules.valid(r))){status="조건 값 / 비교 방식 확인";return;}if(!owner.l.elements.contains(element)||element.locked)return;owner.checkpoint();element.visibility=draft.copy();owner.refreshSelection(element);onClose();});
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),254);
        g.drawString(font,"고급 표시 조건 · "+draft.rules.size()+"/8",x,y+9,EditorTheme.TEXT,false);
        if(!draft.rules.isEmpty()){
            g.drawString(font,"API 필드 / GUI 변수",x,y+124,0xffaab8c8,false);
            g.drawString(font,"비교 값",x+(w-4)/2+4,y+124,0xffaab8c8,false);
        }
        g.drawString(font,font.plainSubstrByWidth("API: 반복 카드 · GUI 변수: 현재 열린 GUI",w),x,y+186,0xffaab8c8,false);
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?"조건 불충족: 숨김 / 클릭 차단 · 권한 부여 아님":status,w),x,y+205,0xffb8c5d4,false);
        renderControls(g,mx,my,d);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
