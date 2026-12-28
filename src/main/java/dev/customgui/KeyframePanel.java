package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Intermediate keys use track-local milliseconds; endpoints remain in the timeline. */
final class KeyframePanel extends Studio.ScaledScreen {
    private final TimelinePanel parent;
    private final TimelineMotion.Settings settings;
    private final TimelineMotion.Track draft;
    private final int index;
    private int selected=-1;
    private StudioField offset,value;
    private String status="";
    KeyframePanel(TimelinePanel parent,TimelineMotion.Settings settings,int index){
        super(Component.literal("키프레임 편집"));this.parent=parent;this.settings=settings;this.index=index;
        draft=settings.tracks[index].clean(index);
    }
    private int pw(){return Math.min(340,width-8);}
    private int px(){return (width-pw())/2;}
    private int py(){return Math.max(1,(height-248)/2);}
    private void button(String label,int x,int y,int w,Runnable action){addRenderableWidget(new StudioButton(label,x,y,w,19,action));}
    private void load(int i){selected=i;rebuildWidgets();}
    private void upsert(){
        try{
            int t=Integer.parseInt(offset.getValue()),v=Integer.parseInt(value.getValue());
            if(t<=0||t>=draft.duration||v<TimelineMotion.MIN[index]||v>TimelineMotion.MAX[index])throw new IllegalArgumentException();
            if(selected<0&&draft.keys.size()>=TimelineMotion.MAX_KEYS&&draft.keys.stream().noneMatch(k->k.offset==t)){status="최대 12개까지 추가할 수 있습니다";return;}
            if(selected>=0)draft.keys.remove(selected);
            draft.keys.removeIf(k->k.offset==t);draft.keys.add(new TimelineMotion.Key(t,v));
            draft.keys.sort(java.util.Comparator.comparingInt(k->k.offset));
            for(int i=0;i<draft.keys.size();i++)if(draft.keys.get(i).offset==t)selected=i;
            status="키프레임 적용";rebuildWidgets();
        }catch(IllegalArgumentException e){status="시간 / 값의 범위를 확인하세요";}
    }
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,q=(w-8)/3,h=(w-4)/2;
        for(int i=0;i<draft.keys.size();i++){
            int n=i;var k=draft.keys.get(i);int col=i%3,row=i/3;
            button((selected==i?"• ":"")+k.offset+"ms: "+k.value,x+col*(q+4),y+40+row*22,q,()->load(n));
        }
        offset=new StudioField(font,x,y+148,h,17,Component.literal("키 시간"));
        value=new StudioField(font,x+h+4,y+148,h,17,Component.literal("키 값"));
        offset.setMaxLength(6);value.setMaxLength(6);
        offset.setValue(""+(selected<0?draft.duration/2:draft.keys.get(selected).offset));
        value.setValue(""+(selected<0?draft.from:draft.keys.get(selected).value));
        addRenderableWidget(offset);addRenderableWidget(value);
        button("새 키",x,y+171,q,()->load(-1));
        button(selected<0?"추가":"수정",x+q+4,y+171,q,this::upsert);
        button("삭제",x+2*(q+4),y+171,q,()->{if(selected>=0){draft.keys.remove(selected);load(-1);}});
        button("모두 초기화",x,y+193,w,()->{draft.keys.clear();load(-1);});
        button("취소",x,y+222,h,this::onClose);
        button("적용",x+h+4,y+222,h,()->{settings.tracks[index]=draft.clean(index);onClose();});
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),248);
        g.drawString(font,TimelineMotion.LABELS[index]+" · 키프레임 "+draft.keys.size()+"/12",x,y+8,EditorTheme.TEXT,false);
        g.drawString(font,"0ms: "+draft.from+"   →   "+draft.duration+"ms: "+draft.to,x,y+22,0xffaab8c8,false);
        g.drawString(font,"시간 (1~"+(draft.duration-1)+"ms)",x,y+137,0xffaab8c8,false);
        g.drawString(font,"값 ("+TimelineMotion.MIN[index]+"~"+TimelineMotion.MAX[index]+")",x+(w+4)/2,y+137,0xffaab8c8,false);
        g.drawString(font,status.isBlank()?"추가 / 수정 후 마지막에 적용하세요":status,x,y+213,0xffaab8c8,false);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
