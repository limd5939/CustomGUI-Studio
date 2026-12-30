package dev.customgui;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Structured authoring of the existing forward-only branch syntax. */
final class BranchPanel extends ScaledScreen {
    final EventEditor parent;final EventStep event;
    final List<String> keys;String key="",op="eq",status="";StudioField expected,skip;
    String value="",steps="1";
    BranchPanel(EventEditor parent,EventStep event){
        super(Component.literal("조건 분기 설정"));this.parent=parent;this.event=event;keys=new ArrayList<>(GuiVariables.sanitize(parent.owner.l.variableDefaults).keySet());
        if(!keys.isEmpty())key=keys.get(0);
        var b=GuiVariables.branch(event.value);if(b!=null){key=b.key();op=b.op();value=b.expected();steps=Integer.toString(b.skip());}
    }
    int pw(){return Math.min(400,width-14);}int px(){return (width-pw())/2;}int py(){return (height-204)/2;}
    void btn(String name,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(name,x,y,w,20,r));}
    void collect(){if(expected!=null){value=expected.getValue();steps=skip.getValue();}}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;
        btn(key.isEmpty()?"등록된 변수 없음":key+" ▾",x,y+40,h,()->{collect();openChoices(keys,keys.indexOf(key),x,y+40,h,20,i->{key=keys.get(i);rebuildWidgets();});});
        btn(VisibilityRules.OP_LABELS.get(VisibilityRules.OPS.indexOf(op))+" ▾",x+h+4,y+40,h,()->{collect();openChoices(VisibilityRules.OP_LABELS,VisibilityRules.OPS.indexOf(op),x+h+4,y+40,h,20,i->{op=VisibilityRules.OPS.get(i);rebuildWidgets();});});
        expected=new StudioField(font,x,y+79,w,18,Component.literal("비교 값"));expected.setMaxLength(128);expected.setValue(value);addRenderableWidget(expected);
        skip=new StudioField(font,x,y+115,w,18,Component.literal("건너뛸 단계"));skip.setMaxLength(2);skip.setFilter(v->v.matches("[0-9]{0,2}"));skip.setValue(steps);addRenderableWidget(skip);
        btn("취소",x,y+176,h,this::onClose);
        btn("적용",x+h+4,y+176,h,()->{
            collect();String v=key+"|"+op+"|"+value+"|"+steps;
            if(!keys.contains(key)||GuiVariables.branch(v)==null){status="변수 / 비교값 / 단계 수 확인";return;}
            event.value=v;onClose();
        });
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),204);
        g.drawString(font,"조건 분기",x,y+9,EditorTheme.TEXT,false);g.drawString(font,"변수 / 비교 조건",x,y+29,EditorTheme.MUTED,false);
        g.drawString(font,"비교 값",x,y+68,EditorTheme.MUTED,false);g.drawString(font,"조건 실패 시 건너뛸 다음 단계 수 (1~31)",x,y+104,EditorTheme.MUTED,false);
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?"조건 충족 시 바로 다음 이벤트 실행":status,w),x,y+150,EditorTheme.MUTED,false);renderControls(g,mx,my,d);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
