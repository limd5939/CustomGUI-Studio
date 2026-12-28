package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Eight named local slots; insertion never alters the saved original. */
final class ComponentLibraryPanel extends Studio.ScaledScreen {
    private final Editor owner;
    private ComponentLibrary.Entry[] slots;
    private int selected,deleteConfirm=-1;
    private StudioField name;
    private String status="";
    private boolean ready;
    ComponentLibraryPanel(Editor owner){
        super(Component.literal("컴포넌트 라이브러리"));this.owner=owner;
        try{slots=ComponentLibrary.read();ready=true;}catch(Exception e){slots=new ComponentLibrary.Entry[ComponentLibrary.SLOTS];status="라이브러리 읽기 실패 · 기존 파일 보존";}
    }
    private int pw(){return Math.min(350,width-8);}
    private int px(){return (width-pw())/2;}
    private int py(){return Math.max(1,(height-246)/2);}
    private void btn(String label,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(label,x,y,w,19,r));}
    private void save(){
        if(!ready)return;
        if(slots[selected]!=null){status="빈 슬롯에 저장하거나 먼저 삭제하세요";return;}
        try{
            var e=ComponentLibrary.capture(owner,name.getValue());var next=slots.clone();next[selected]=e;ComponentLibrary.write(next);slots=next;status="컴포넌트 저장 완료";rebuildWidgets();
        }catch(Exception e){status=e instanceof IllegalArgumentException?e.getMessage():"저장 실패";}
    }
    private void rename(){
        if(!ready||slots[selected]==null)return;
        String n=name.getValue().strip();
        if(n.isBlank()||n.length()>48){status="이름을 1~48자로 입력하세요";return;}
        try{
            var next=slots.clone();var e=G.fromJson(G.toJson(slots[selected]),ComponentLibrary.Entry.class);e.name=n;
            next[selected]=e;ComponentLibrary.write(next);slots=next;deleteConfirm=-1;status="이름 변경 완료";rebuildWidgets();
        }catch(Exception e){status="이름 변경 실패";}
    }
    private void duplicate(){
        if(!ready||slots[selected]==null)return;
        int empty=-1;for(int i=0;i<slots.length;i++)if(slots[i]==null){empty=i;break;}
        if(empty<0){status="빈 슬롯이 없습니다";return;}
        try{
            var next=slots.clone();var e=G.fromJson(G.toJson(slots[selected]),ComponentLibrary.Entry.class);
            e.name=e.name.substring(0,Math.min(43,e.name.length()))+" 복제";
            next[empty]=e;ComponentLibrary.write(next);slots=next;selected=empty;deleteConfirm=-1;status="복제 완료";rebuildWidgets();
        }catch(Exception e){status="복제 실패";}
    }
    private void remove(){
        if(!ready||slots[selected]==null)return;
        if(deleteConfirm!=selected){deleteConfirm=selected;status="다시 삭제를 누르면 영구 삭제됩니다";return;}
        try{var next=slots.clone();next[selected]=null;ComponentLibrary.write(next);slots=next;deleteConfirm=-1;status="삭제 완료";rebuildWidgets();}
        catch(Exception e){status="삭제 실패";}
    }
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2,q=(w-8)/3;
        for(int i=0;i<slots.length;i++){
            int n=i;var e=slots[i];
            String label=(i==selected?"• ":"")+(i+1)+"  "+(e==null?"빈 슬롯":e.name+" ("+e.elements.size()+")");
            btn(font.plainSubstrByWidth(label,h-10),x+i%2*(h+4),y+25+i/2*22,h,()->{selected=n;deleteConfirm=-1;status="";rebuildWidgets();});
        }
        name=new StudioField(font,x,y+127,w,17,Component.literal("컴포넌트 이름"));name.setMaxLength(48);
        name.setValue(slots[selected]==null?"":slots[selected].name);addRenderableWidget(name);
        btn("선택 저장",x,y+151,q,this::save);
        btn("캔버스 삽입",x+q+4,y+151,q,()->{
            if(!ready||slots[selected]==null)return;
            try{ComponentLibrary.insert(owner,slots[selected]);owner.status="컴포넌트 삽입 완료";onClose();}
            catch(Exception e){status=e instanceof IllegalArgumentException?e.getMessage():"삽입 실패";}
        });
        btn("삭제",x+2*(q+4),y+151,q,this::remove);
        btn("이름 변경",x,y+173,h,this::rename);
        btn("빈 슬롯으로 복제",x+h+4,y+173,h,this::duplicate);
        btn("돌아가기",x,y+221,w,this::onClose);
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px()+10,y=py();panel(g,px(),y,pw(),246);
        g.drawString(font,"컴포넌트 라이브러리 · 로컬 디자인",x,y+8,EditorTheme.TEXT,false);
        g.drawString(font,"이름",x,y+116,0xffaab8c8,false);
        g.drawString(font,"디자인만 저장 · 명령어/거래 연결 제외",x,y+198,0xffaab8c8,false);
        g.drawString(font,font.plainSubstrByWidth(status,pw()-20),x,y+209,0xffefcf8c,false);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
