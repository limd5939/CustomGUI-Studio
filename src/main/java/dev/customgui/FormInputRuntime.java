package dev.customgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Player input changes only the local GUI variable bank and never sends a packet. */
final class FormInputRuntime {
    static void click(Editor ed,Element a){
        var s=a.inputControl;if(!FormInput.valid(s)||a.dynamicGenerated||!ed.variables.values().containsKey(s.key)){ed.dynamicNotice("입력 요소의 변수 연결을 확인하세요");return;}
        var mc=Minecraft.getInstance();String current=ed.variables.get(s.key);
        switch(s.type){
            case "check"->ed.variables.set(s.key,"true".equals(current)?"false":"true");
            case "select"->mc.setScreen(new ChoiceMenu(ed,a.value,s.choices,s.choices.indexOf(current),i->ed.variables.set(s.key,s.choices.get(i))));
            case "radio"->ed.variables.set(s.key,s.radioValue);
            case "text","number"->{if(s.inline&&a.w>=24&&a.h>=12)ed.inlineInput=new InlineInput(ed,a);else mc.setScreen(new TextEntry(ed,a,s,current));}
            default->{}
        }
    }
    private static final class TextEntry extends ScaledScreen {
        final Editor owner; final Element a;final FormInput.Spec spec;final String initial;
        StudioField field;String status="";
        TextEntry(Editor owner,Element a,FormInput.Spec spec,String current){super(Component.literal("텍스트 입력"));this.owner=owner;this.a=a;this.spec=spec;initial=current==null?"":current;}
        int pw(){return Math.min(360,width-14);}int px(){return (width-pw())/2;}int py(){return (height-112)/2;}
        @Override protected void init(){
            setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;
            field=new StudioField(font,x,y+42,w,19,Component.literal("입력"));
            field.setMaxLength(spec.maxLength);if("number".equals(spec.type))field.setFilter(v->v.matches("-?[0-9]{0,18}(\\.[0-9]{0,8})?"));field.setValue(initial.length()>spec.maxLength?initial.substring(0,spec.maxLength):initial);addRenderableWidget(field);
            setFocused(field);field.setFocused(true);
            addRenderableWidget(new StudioButton("취소",x,y+84,h,20,this::onClose));
            addRenderableWidget(new StudioButton("적용",x+h+4,y+84,h,20,this::apply));
        }
        void apply(){String v=field.getValue();if(FormInput.accepts(spec,v)&&owner.variables.set(spec.key,v))onClose();else status="입력값 형식 또는 범위 확인";}
        @Override public boolean keyPressed(int key,int scan,int mods){if(key==257||key==335){apply();return true;}return super.keyPressed(key,scan,mods);}
        @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
            renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),112);
            g.drawString(font,font.plainSubstrByWidth(a.value,w),x,y+10,EditorTheme.TEXT,false);
            g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?("number".equals(spec.type)?spec.min+" ~ "+spec.max:"최대 "+spec.maxLength+"자"):status,w),x,y+29,0xffb8c5d4,false);renderControls(g,mx,my,d);
        }
        @Override public void onClose(){minecraft.setScreen(owner);}
    }
}
