package dev.customgui;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Five-track authoring window. Only Apply modifies the layout. */
final class TimelinePanel extends Studio.ScaledScreen {
    private final Editor owner;
    private final Element element;
    private TimelineMotion.Settings draft;
    private int track,slot,dragMode,dragStart,dragDuration;
    private double dragX;
    private StudioField[] fields=new StudioField[4];
    private String status="";
    private final List<Element> senders;
    TimelinePanel(Editor owner,Element element){
        super(Component.literal("애니메이션 타임라인"));this.owner=owner;this.element=element;
        draft=TimelineMotion.clean(element.timeline);
        senders=owner.l.elements.stream().filter(a->"button".equals(a.type)&&(a.page==0||a.page==owner.currentPage)&&a.mediaId!=null&&!a.mediaId.isBlank()).toList();
    }
    private int pw(){return Math.min(365,width-8);}
    private int px(){return (width-pw())/2;}
    private int py(){return Math.max(1,(height-258)/2);}
    private int axisX(){return px()+77;}
    private int axisW(){return pw()-89;}
    private int rowY(){return py()+76;}
    private int at(int ms){return axisX()+(int)Math.round(ms*axisW()/(double)TimelineMotion.LIMIT);}
    private void btn(String text,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(text,x,y,w,19,r));}
    private boolean read(){
        try{
            int[] n=new int[4];for(int i=0;i<4;i++)n[i]=Integer.parseInt(fields[i].getValue());
            if(n[0]<0||n[0]>4000||n[1]<50||n[1]>2000||n[2]<TimelineMotion.MIN[track]||n[2]>TimelineMotion.MAX[track]||n[3]<TimelineMotion.MIN[track]||n[3]>TimelineMotion.MAX[track])throw new IllegalArgumentException();
            var t=draft.tracks[track];
            if(t.keys!=null&&t.keys.stream().anyMatch(k->k.offset>=n[1])){status="시간보다 뒤에 있는 키프레임을 먼저 삭제하세요";return false;}
            t.start=n[0];t.duration=n[1];t.from=n[2];t.to=n[3];status="";return true;
        }catch(IllegalArgumentException ex){status="입력 범위를 확인하세요";return false;}
    }
    private void change(Runnable r){if(read()){r.run();rebuildWidgets();}}
    private String sender(){
        if(!"button".equals(draft.trigger))return "버튼 연결: 해당 없음";
        if(draft.source.isBlank())return "모든 버튼";
        for(var a:senders)if(draft.source.equals(a.mediaId))return a.layerName.isBlank()?a.value:a.layerName;
        return "연결 버튼 없음";
    }
    private void chooseSender(int x,int y,int w){
        if(!"button".equals(draft.trigger)||!read())return;
        var labels=new java.util.ArrayList<String>();labels.add("모든 버튼");
        int selected=0;
        for(int i=0;i<senders.size();i++){
            var a=senders.get(i);labels.add((a.layerName.isBlank()?a.value:a.layerName)+" · "+(i+1));
            if(a.mediaId.equals(draft.source))selected=i+1;
        }
        openChoices(labels,selected,x,y,w,19,k->{draft.source=k==0?"":senders.get(k-1).mediaId;rebuildWidgets();});
    }
    private boolean alpha(){return TimelineRuntime.alpha(element);}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2,t=(w-8)/3,q=(w-12)/4;
        int trigger=TimelineMotion.TRIGGERS.indexOf(draft.trigger);
        btn("타임라인: "+(draft.enabled?"ON":"OFF"),x,y+22,h,()->change(()->draft.enabled=!draft.enabled));
        btn(TimelineMotion.TRIGGER_LABELS.get(trigger)+"  ▾",x+h+4,y+22,h,()->{if(read())openChoices(TimelineMotion.TRIGGER_LABELS,trigger,x+h+4,y+22,h,19,k->{draft.trigger=TimelineMotion.TRIGGERS.get(k);rebuildWidgets();});});
        btn(font.plainSubstrByWidth(sender(),t-10)+" ▾",x,y+44,t,()->chooseSender(x,y+44,t));
        btn(draft.hold?"종료 값 유지":"원상 복귀",x+t+4,y+44,t,()->change(()->draft.hold=!draft.hold));
        btn(draft.conditional()?"조건 설정 •":"조건 설정",x+2*(t+4),y+44,t,()->{if(read())minecraft.setScreen(new TimelineConditionPanel(this,draft));});
        var c=draft.tracks[track];
        btn(TimelineMotion.LABELS[track]+": "+(c.enabled?"ON":"OFF"),x,y+151,q,()->change(()->c.enabled=!c.enabled));
        int curve=ElementMotion.CURVES.indexOf(c.easing);
        btn(ElementMotion.CURVE_LABELS.get(curve)+" ▾",x+q+4,y+151,q,()->{if(read())openChoices(ElementMotion.CURVE_LABELS,curve,x+q+4,y+151,q,19,k->{c.easing=ElementMotion.CURVES.get(k);rebuildWidgets();});});
        btn("키프레임 "+c.keys.size(),x+2*(q+4),y+151,q,()->{if(read())minecraft.setScreen(new KeyframePanel(this,draft,track));});
        btn("초기화",x+3*(q+4),y+151,q,()->{draft.tracks[track]=new TimelineMotion.Track(track);rebuildWidgets();});
        String[] names={"시작 ms","시간 ms","시작 값","끝 값"};int[] n={c.start,c.duration,c.from,c.to};
        for(int i=0;i<4;i++){
            fields[i]=new StudioField(font,x+i*(q+4),y+184,q,17,Component.literal(names[i]));
            fields[i].setMaxLength(6);fields[i].setValue(Integer.toString(n[i]));addRenderableWidget(fields[i]);
        }
        btn("슬롯 "+(slot+1)+" ▾",x,y+207,q,()->{if(read())openChoices(List.of("슬롯 1","슬롯 2","슬롯 3"),slot,x,y+207,q,19,k->{slot=k;rebuildWidgets();});});
        btn("프리셋 저장",x+q+4,y+207,q,()->{if(read())try{TimelinePresets.save(slot,draft);status="프리셋 저장 완료";}catch(Exception e){status="프리셋 저장 실패";}});
        btn("불러오기",x+2*(q+4),y+207,q,()->{if(read())try{var p=TimelinePresets.load(slot);if(p==null)status="빈 프리셋";else{draft=p;status="프리셋 불러옴";rebuildWidgets();}}catch(Exception e){status="프리셋 읽기 실패";}});
        btn("샘플 재생",x+3*(q+4),y+207,q,()->{if(read())minecraft.setScreen(new TimelineSample(this,draft.clean(),alpha()));});
        btn("취소",x,y+235,h,this::onClose);
        var apply=new StudioButton("적용",x+h+4,y+235,h,19,()->{
            if(!read()||!owner.l.elements.contains(element))return;
            if(!alpha()&&draft.tracks[4].enabled){status="아이템 / 영상은 투명도 트랙 미지원";return;}
            owner.checkpoint();element.timeline=draft.clean();owner.refreshSelection(element);onClose();
        });apply.primaryAction=true;addRenderableWidget(apply);
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px(),y=py();panel(g,x,y,pw(),258);
        g.drawString(font,"애니메이션 타임라인",x+10,y+7,EditorTheme.TEXT,false);
        String msg=status.isBlank()?(alpha()?"바 드래그: 시작 / 끝 조절":"아이템 / 영상은 투명도 제외"):status;
        g.drawString(font,font.plainSubstrByWidth(msg,pw()/2-12),x+pw()/2,y+7,status.isBlank()?0xffaab8c8:0xffffba80,false);
        for(int i=0;i<=6;i++){
            int xx=at(i*1000);
            if(i<6)g.drawString(font,i+"s",xx,y+65,0xff96a8ba,false);
            g.fill(xx,rowY(),xx+1,rowY()+70,0x66536b80);
        }
        for(int i=0;i<5;i++){
            int yy=rowY()+14*i;var c=draft.tracks[i];
            if(i==track)EditorTheme.rounded(g,x+7,yy,pw()-14,13,3,0xff34465b);
            g.drawString(font,TimelineMotion.LABELS[i],x+12,yy+2,0xffd8e4f2,false);
            int sx=at(c.start),ex=Math.max(sx+3,at(c.start+c.duration));
            EditorTheme.rounded(g,sx,yy+2,ex-sx,10,3,c.enabled?0xff507ea6:0xff4c535c);
            g.fill(ex-2,yy+3,ex,yy+11,0xffb8d4e8);
            for(var k:c.keys){int kx=at(c.start+k.offset);g.fill(kx-1,yy+2,kx+2,yy+12,0xffefcf8c);}
        }
        String[] names={"시작 ms","시간 ms","시작 값","끝 값"};
        for(int i=0;i<4;i++)g.drawString(font,names[i],fields[i].getX(),y+174,0xffaab8c8,false);
        renderControls(g,mx,my,dt);
    }
    @Override boolean clickUi(double x,double y,int b){
        if(b==0&&y>=rowY()&&y<rowY()+70&&x>=px()+8&&x<px()+pw()-8){
            if(!read())return true;
            track=(int)(y-rowY())/14;var c=draft.tracks[track];
            int sx=at(c.start),ex=at(c.start+c.duration);
            dragMode=x>=sx-2&&x<=ex+3?(Math.abs(x-ex)<=4?2:1):0;
            dragStart=c.start;dragDuration=c.duration;dragX=x;rebuildWidgets();return true;
        }
        return super.clickUi(x,y,b);
    }
    @Override boolean dragUi(double x,double y,int b,double dx,double dy){
        if(b==0&&dragMode!=0){
            int change=(int)Math.round((x-dragX)*TimelineMotion.LIMIT/axisW()/10)*10;
            var c=draft.tracks[track];
            if(dragMode==1)c.start=ElementMotion.clamp(dragStart+change,0,4000);
            else c.duration=ElementMotion.clamp(dragDuration+change,Math.max(50,c.keys.stream().mapToInt(k->k.offset+1).max().orElse(50)),2000);
            fields[0].setValue(Integer.toString(c.start));fields[1].setValue(Integer.toString(c.duration));return true;
        }
        return super.dragUi(x,y,b,dx,dy);
    }
    @Override boolean releaseUi(double x,double y,int b){if(dragMode!=0&&b==0){dragMode=0;return true;}return super.releaseUi(x,y,b);}
    @Override public void onClose(){minecraft.setScreen(owner);}
}
