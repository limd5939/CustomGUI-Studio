package dev.customgui;

import java.util.LinkedHashMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Per-GUI notification editor with a live sample; changes are transactional. */
final class NoticePanel extends Studio.ScaledScreen {
    final Studio.Editor owner;
    NoticeStyle draft;
    final LinkedHashMap<String, EditBox> fields = new LinkedHashMap<>();
    int kind;
    boolean design;
    String status = "";
    NoticePanel(Studio.Editor owner) {
        super(Component.literal("이벤트 알림 설정"));
        this.owner = owner; draft = NoticeStyle.from(owner.l.notice);
    }
    int pw() { return Math.min(320, width - 12); }
    int px() { return (width - pw()) / 2; }
    int py() { return Math.max(4, (height - 250) / 2); }
    void btn(String t,int x,int y,int w,Runnable r) { addRenderableWidget(new StudioButton(t,x,y,w,20,r)); }
    void field(String key,Object value,int x,int y,int w,int cap) {
        var f = new StudioField(font,x,y,w,18,Component.literal(key));
        f.setMaxLength(cap); f.setValue(String.valueOf(value)); fields.put(key,f); addRenderableWidget(f);
    }
    String val(String k) { return fields.get(k).getValue(); }
    int number(String k,int min,int max) {
        int n = Integer.parseInt(val(k)); if (n < min || n > max) throw new IllegalArgumentException(k); return n;
    }
    boolean read() {
        try {
            if (design) {
                String bg = val("배경 HEX"), fg = val("글자 HEX");
                if (!bg.matches("[0-9a-fA-F]{6}") || !fg.matches("[0-9a-fA-F]{6}")) throw new IllegalArgumentException();
                int dur = number("시간 ms",500,10000), x = number("X 오프셋",-2048,2048), y = number("Y 오프셋",-2048,2048);
                int scale = number("글자 %",50,250), alpha = number("배경 불투명도",0,100), radius = number("모서리",0,24);
                draft.background=bg; draft.foreground=fg; draft.duration=dur; draft.offsetX=x; draft.offsetY=y;
                draft.scale=scale; draft.opacity=alpha; draft.radius=radius;
            } else draft.set(NoticeStyle.KINDS.get(kind),val("알림 문구"));
            status=""; return true;
        } catch (IllegalArgumentException ex) { status="숫자 범위 / HEX 6자리 확인"; return false; }
    }
    void change(Runnable r) { if(read()) { r.run(); rebuildWidgets(); } }
    @Override protected void init() {
        setupUi(); fields.clear();
        int x=px()+12,y=py(),w=pw()-24,h=(w-4)/2,t=(w-8)/3;
        btn((design?"":"• ")+"문구",x,y+24,h,()->change(()->design=false));
        btn((design?"• ":"")+"디자인",x+h+4,y+24,h,()->change(()->design=true));
        if (design) {
            int i=NoticeStyle.ANCHORS.indexOf(draft.anchor);
            btn("위치: "+NoticeStyle.ANCHOR_LABELS.get(i)+"  ▾",x,y+50,w,()->{if(read())openChoices(NoticeStyle.ANCHOR_LABELS,i,x,y+50,w,20,k->{draft.anchor=NoticeStyle.ANCHORS.get(k);rebuildWidgets();});});
            field("배경 HEX",draft.background,x,y+85,h,6); field("글자 HEX",draft.foreground,x+h+4,y+85,h,6);
            field("시간 ms",draft.duration,x,y+118,t,5); field("X 오프셋",draft.offsetX,x+t+4,y+118,t,5); field("Y 오프셋",draft.offsetY,x+2*(t+4),y+118,t,5);
            field("글자 %",draft.scale,x,y+151,t,3); field("배경 불투명도",draft.opacity,x+t+4,y+151,t,3); field("모서리",draft.radius,x+2*(t+4),y+151,t,2);
        } else {
            btn(NoticeStyle.LABELS.get(kind)+"  ▾",x,y+50,w,()->{if(read())openChoices(NoticeStyle.LABELS,kind,x,y+50,w,20,k->{kind=k;rebuildWidgets();});});
            field("알림 문구",draft.get(NoticeStyle.KINDS.get(kind)),x,y+87,w,240);
            btn("기본 문구",x,y+113,h,()->{fields.get("알림 문구").setValue("%message%");});
            btn("미리보기",x+h+4,y+113,h,this::preview);
        }
        btn("알림: "+(draft.enabled?"ON":"OFF"),x,y+178,h,()->change(()->draft.enabled=!draft.enabled));
        btn("전체 초기화",x+h+4,y+178,h,()->{draft=new NoticeStyle(); status="기본값 복원 (적용 시 저장)"; rebuildWidgets();});
        if(design) btn("미리보기",x,y+201,w,this::preview);
        btn("취소",x,y+226,h,this::onClose);
        var apply=new StudioButton("적용",x+h+4,y+226,h,20,()->{if(read()){owner.checkpoint();owner.l.notice=draft.sanitized();onClose();}});
        apply.primaryAction=true; addRenderableWidget(apply);
    }
    String sample() {return switch(NoticeStyle.KINDS.get(kind)){case "sell"->"사과 1개 판매 완료";case "quest"->"퀘스트 완료";case "error"->"아이템이 부족합니다";case "info"->"목록 갱신 완료";default->"사과 1개 구매 완료";};}
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt) {
        renderBackground(g); int x=px(),y=py(); panel(g,x,y,pw(),250);
        g.drawCenteredString(font,design&&!status.isBlank()?font.plainSubstrByWidth(status,pw()-24):"이벤트 알림 설정",width/2,y+8,EditorTheme.TEXT);
        for(var e:fields.entrySet())g.drawString(font,e.getKey(),e.getValue().getX()-4,e.getValue().getY()-11,0xffb8c5d4);
        if(!design){
            g.drawString(font,"%message% = 원문 / %title% = 이름 / %count% = 수량",x+12,y+141,0xffaab8c8);
            g.drawString(font,"빈 문구는 해당 이벤트 숨김 · 정보가 없으면 공란",x+12,y+155,0xffaab8c8);
        }
        if(!design) g.drawString(font,font.plainSubstrByWidth(status,pw()-24),x+12,y+211,0xffffba80);

        renderControls(g,mx,my,dt);
    }
    void preview() {
        if (!read()) return;
        NoticeStyle v=draft.sanitized();
        String message=v.format(NoticeStyle.KINDS.get(kind),sample(),"사과","1");
        minecraft.setScreen(new Studio.ScaledScreen(Component.literal("알림 미리보기")) {
            long until=System.nanoTime()+v.duration*1_000_000L;
            @Override protected void init(){
                setupUi();
                addRenderableWidget(new StudioButton("다시 재생",width/2-100,height/2+30,96,20,()->until=System.nanoTime()+v.duration*1_000_000L));
                addRenderableWidget(new StudioButton("돌아가기",width/2+4,height/2+30,96,20,this::onClose));
            }
            @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
                renderBackground(g);
                g.drawCenteredString(font,"이벤트 알림 미리보기 · ESC 돌아가기",width/2,8,EditorTheme.TEXT);
                renderControls(g,mx,my,dt);
                if(System.nanoTime()<until) NoticeRenderer.draw(g,font,v,message,width,height);
            }
            @Override public void onClose(){minecraft.setScreen(NoticePanel.this);}
        });
    }

    @Override public void onClose(){minecraft.setScreen(owner);}
}
