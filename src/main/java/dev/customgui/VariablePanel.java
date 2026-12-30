package dev.customgui;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Edits a private draft; Apply is one undoable operation. */
final class VariablePanel extends ScaledScreen {
    final Editor owner; final LinkedHashMap<String,String> draft;
    final Set<String> persistent;
    String selected="",status="";
    StudioField key,value;
    VariablePanel(Editor owner){super(Component.literal("GUI 변수 관리"));this.owner=owner;draft=GuiVariables.sanitize(owner.l.variableDefaults);persistent=GuiVariables.persistent(owner.l.variablePersistent,draft);}
    int pw(){return Math.min(400,width-14);}int px(){return (width-pw())/2;}int py(){return (height-222)/2;}
    void btn(String name,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(name,x,y,w,20,r));}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;
        btn((selected.isEmpty()?"변수 목록":selected)+" ▾ · "+draft.size()+"/64",x,y+26,w,()->{
            var keys=new ArrayList<>(draft.keySet());if(keys.isEmpty()){status="등록된 변수가 없습니다";return;}
            openChoices(keys,keys.indexOf(selected),x,y+26,w,20,i->{selected=keys.get(i);rebuildWidgets();});
        });
        key=new StudioField(font,x,y+60,w,18,Component.literal("변수 이름"));key.setMaxLength(32);key.setValue(selected);addRenderableWidget(key);
        value=new StudioField(font,x,y+94,w,18,Component.literal("초기값"));value.setMaxLength(128);value.setValue(draft.getOrDefault(selected,""));addRenderableWidget(value);
        btn("추가 / 수정",x,y+118,h,()->{
            String k=key.getValue().trim(),v=value.getValue();if(!GuiVariables.key(k)||!GuiVariables.value(v)||!draft.containsKey(k)&&draft.size()>=GuiVariables.MAX){status="변수 이름 또는 개수 확인 (영문 소문자·숫자·_)";return;}
            draft.put(k,v);selected=k;status="초기값 설정 완료";rebuildWidgets();
        });
        btn("선택 변수 삭제",x+h+4,y+118,h,()->{if(!selected.isEmpty()){draft.remove(selected);persistent.remove(selected);selected="";status="연결된 요소를 확인하세요";rebuildWidgets();}});
        btn("새 변수",x,y+142,h,()->{selected="";rebuildWidgets();key.setValue(GuiVariables.nextKey(draft));});
        var persistButton=new StudioButton[1];persistButton[0]=new StudioButton(persistent.contains(selected)?"개인 저장: ON":"개인 저장: OFF",x+h+4,y+142,h,20,()->{
            if(!draft.containsKey(selected)){status="변수를 먼저 추가 / 선택하세요";return;}
            if(!persistent.add(selected))persistent.remove(selected);
            persistButton[0].setMessage(Component.literal(persistent.contains(selected)?"개인 저장: ON":"개인 저장: OFF"));
            status="현재 PC · 플레이어별 저장";
        });addRenderableWidget(persistButton[0]);
        btn("취소",x,y+194,h,this::onClose);
        btn("적용",x+h+4,y+194,h,()->{owner.checkpoint();owner.l.variableDefaults=new LinkedHashMap<>(draft);owner.l.variablePersistent=new ArrayList<>(GuiVariables.persistent(persistent,draft));onClose();});
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),222);
        g.drawString(font,"GUI 변수 관리",x,y+9,EditorTheme.TEXT,false);
        g.drawString(font,"변수 이름 (예: choice)",x,y+49,0xffb8c5d4,false);
        g.drawString(font,"초기값 (텍스트 / 숫자 / true·false)",x,y+83,0xffb8c5d4,false);
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?"%var_변수이름% · 개인 저장 OFF는 열 때 초기화":status,w),x,y+173,0xffb8c5d4,false);
        renderControls(g,mx,my,d);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
