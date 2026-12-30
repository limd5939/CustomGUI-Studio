package dev.customgui;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

final class FormInputPanel extends ScaledScreen {
    final Editor owner;final Element element;final FormInput.Spec draft;
    StudioField key,label,limit,options,min,max;String status="";
    FormInputPanel(Editor owner,Element element){super(Component.literal("입력 요소 설정"));this.owner=owner;this.element=element;draft=element.inputControl.copy();}
    int pw(){return Math.min(424,width-14);}int px(){return (width-pw())/2;}int py(){return (height-244)/2;}
    void btn(String name,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(name,x,y,w,20,r));}
    StudioField field(String name,String v,int x,int y,int w,int max){var f=new StudioField(font,x,y,w,18,Component.literal(name));f.setMaxLength(max);f.setValue(v==null?"":v);addRenderableWidget(f);return f;}
    boolean typing(){return "text".equals(draft.type)||"number".equals(draft.type);}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;
        key=field("변수",draft.key,x,y+56,w-82,32);
        btn("변수 선택 ▾",x+w-78,y+55,78,()->{
            var keys=new ArrayList<>(GuiVariables.sanitize(owner.l.variableDefaults).keySet());
            if(keys.isEmpty()){status="GUI 변수 관리에서 변수를 등록하세요";return;}
            openChoices(keys,keys.indexOf(key.getValue()),x,y+55,w,20,i->key.setValue(keys.get(i)));
        });
        label=field("표시 이름",element.value,x,y+88,w,128);
        limit=options=min=max=null;
        if(typing()){
            limit=field("최대 길이",Integer.toString(draft.maxLength),x,y+120,h,3);
            var mode=new StudioButton[1];
            mode[0]=new StudioButton(draft.inline?"화면 내 입력":"팝업 입력",x+h+4,y+119,h,20,()->{
                draft.inline=!draft.inline;mode[0].setMessage(Component.literal(draft.inline?"화면 내 입력":"팝업 입력"));
            });
            addRenderableWidget(mode[0]);
            if("number".equals(draft.type)){
                min=field("최소",draft.min,x,y+154,h,28);max=field("최대",draft.max,x+h+4,y+154,h,28);
            }
        }else if("select".equals(draft.type))options=field("선택 항목",String.join("|",draft.choices),x,y+120,w,512);
        else if("radio".equals(draft.type))options=field("선택 시 저장 값",draft.radioValue,x,y+120,w,128);
        btn("취소",x,y+216,h,this::onClose);
        btn("적용",x+h+4,y+216,h,()->{
            draft.key=key.getValue().trim();
            if(limit!=null)try{draft.maxLength=Integer.parseInt(limit.getValue());}catch(NumberFormatException e){status="입력 길이 확인";return;}
            if("select".equals(draft.type))draft.choices=new ArrayList<>(Arrays.asList(options.getValue().split("\\|",-1)));
            if("radio".equals(draft.type))draft.radioValue=options.getValue();
            if(min!=null){draft.min=min.getValue();draft.max=max.getValue();}
            var defaults=GuiVariables.sanitize(owner.l.variableDefaults);
            if(!FormInput.valid(draft)||!defaults.containsKey(draft.key)||!FormInput.initialCompatible(draft,defaults.get(draft.key))){status="변수 초기값 / 항목 / 입력 범위 확인";return;}
            if(element.locked||!owner.l.elements.contains(element))return;
            owner.checkpoint();element.inputControl=draft.copy();element.value=label.getValue();owner.refreshSelection(element);onClose();
        });
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),244);
        g.drawString(font,"입력 요소 설정",x,y+7,EditorTheme.TEXT,false);
        g.drawString(font,FormInput.LABELS.get(Math.max(0,FormInput.TYPES.indexOf(draft.type))),x,y+26,EditorTheme.MUTED,false);
        g.drawString(font,"연결 변수",x,y+45,EditorTheme.MUTED,false);
        g.drawString(font,"표시 이름",x,y+77,EditorTheme.MUTED,false);
        if(typing()){
            g.drawString(font,"최대 길이 (1~128)",x,y+109,EditorTheme.MUTED,false);
            g.drawString(font,"입력 방식: "+(draft.inline?"화면 내":"팝업"),x+(w-4)/2+4,y+109,EditorTheme.MUTED,false);
            if(min!=null){g.drawString(font,"최소값",x,y+143,EditorTheme.MUTED,false);g.drawString(font,"최대값",x+(w-4)/2+4,y+143,EditorTheme.MUTED,false);}
        }else if(options!=null)g.drawString(font,"radio".equals(draft.type)?"선택 시 변수에 저장할 값":"선택 항목 (| 구분, 최대 16개)",x,y+109,EditorTheme.MUTED,false);
        String hint="radio".equals(draft.type)?"여러 라디오 버튼을 같은 변수에 연결하세요":"초기값은 GUI 변수 관리에서 수정";
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?hint:status,w),x,y+196,EditorTheme.MUTED,false);
        renderControls(g,mx,my,d);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
