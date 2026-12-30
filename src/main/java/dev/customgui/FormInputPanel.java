package dev.customgui;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

final class FormInputPanel extends ScaledScreen {
    final Editor owner; final Element element; final FormInput.Spec draft;
    StudioField key,label,limit,options;String status="";
    FormInputPanel(Editor owner,Element element){super(Component.literal("입력 요소 설정"));this.owner=owner;this.element=element;draft=element.inputControl.copy();}
    int pw(){return Math.min(424,width-14);}int px(){return (width-pw())/2;}int py(){return (height-236)/2;}
    void btn(String name,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(name,x,y,w,20,r));}
    StudioField field(String name,String v,int x,int y,int w,int max){var f=new StudioField(font,x,y,w,18,Component.literal(name));f.setMaxLength(max);f.setValue(v);addRenderableWidget(f);return f;}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;

        key=field("변수",draft.key,x,y+57,w-82,32);
        btn("변수 선택 ▾",x+w-78,y+56,78,()->{
            var keys=new ArrayList<>(GuiVariables.sanitize(owner.l.variableDefaults).keySet());
            if(keys.isEmpty()){status="GUI 변수 관리에서 변수를 등록하세요";return;}
            openChoices(keys,keys.indexOf(key.getValue()),x,y+56,w,20,i->key.setValue(keys.get(i)));
        });
        label=field("표시 이름",element.value,x,y+91,w,128);
        limit=field("최대 길이",Integer.toString(draft.maxLength),x,y+125,w,3);
        limit.setEditable("text".equals(draft.type));
        options=field("선택 항목",String.join("|",draft.choices),x,y+159,w,512);
        options.setEditable("select".equals(draft.type));
        btn("취소",x,y+208,h,this::onClose);
        btn("적용",x+h+4,y+208,h,()->{
            draft.key=key.getValue().trim();
            try{draft.maxLength=Integer.parseInt(limit.getValue());}catch(NumberFormatException e){status="입력 길이 확인";return;}
            draft.choices=new ArrayList<>(Arrays.asList(options.getValue().split("\\|",-1)));
            var defaults=GuiVariables.sanitize(owner.l.variableDefaults);
            if(!FormInput.valid(draft)||!defaults.containsKey(draft.key)||!FormInput.accepts(draft,defaults.get(draft.key))){status="변수 초기값 / 선택 항목 / 입력 길이 확인";return;}
            if(element.locked||!owner.l.elements.contains(element))return;
            owner.checkpoint();element.inputControl=draft.copy();element.value=label.getValue();owner.refreshSelection(element);onClose();
        });
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),236);
        g.drawString(font,"입력 요소 설정",x,y+7,EditorTheme.TEXT,false);
        g.drawString(font,FormInput.LABELS.get(Math.max(0,FormInput.TYPES.indexOf(draft.type))),x,y+26,0xffb8c5d4,false);
        g.drawString(font,"연결 변수",x,y+46,0xffb8c5d4,false);
        g.drawString(font,"표시 이름",x,y+80,0xffb8c5d4,false);
        g.drawString(font,"텍스트 최대 길이 (1~128)",x,y+114,0xffb8c5d4,false);
        g.drawString(font,"선택 항목 (| 구분, 최대 16개)",x,y+148,0xffb8c5d4,false);
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?"변수 초기값은 GUI 변수 관리에서 수정":status,w),x,y+188,0xffb8c5d4,false);
        renderControls(g,mx,my,d);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
