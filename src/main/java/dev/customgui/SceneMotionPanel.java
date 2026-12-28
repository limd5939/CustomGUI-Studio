package dev.customgui;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Shared scene and group settings. Drafts remain isolated until Apply. */
final class SceneMotionPanel extends Studio.ScaledScreen {
    private final Editor owner;
    private final Folder folder;
    private final SceneMotion.Settings draft;
    private SceneMotion.Spec group;
    private final Map<String,EditBox> fields=new LinkedHashMap<>();
    private int tab;
    private String status="";
    private long testStart=-1;
    SceneMotionPanel(Editor owner,Folder folder){
        super(Component.literal(folder==null?"GUI 전체 전환 연출":"그룹 전체 연출"));
        this.owner=owner;this.folder=folder;
        draft=SceneMotion.clean(owner.l.sceneMotion);
        group=SceneMotion.clean(folder==null?null:folder.motion);
    }
    private SceneMotion.Spec spec(){return folder!=null?group:tab==0?draft.open:tab==1?draft.close:draft.page;}
    private void set(SceneMotion.Spec s){
        if(folder!=null)group=s;
        else if(tab==0)draft.open=s;else if(tab==1)draft.close=s;else draft.page=s;
    }
    private int pw(){return Math.min(330,width-12);}
    private int px(){return (width-pw())/2;}
    private int py(){return Math.max(2,(height-258)/2);}
    private void btn(String text,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(text,x,y,w,20,r));}
    private void field(String name,int value,int x,int y,int w){
        var b=new StudioField(font,x,y,w,18,Component.literal(name));
        b.setMaxLength(5);b.setValue(Integer.toString(value));fields.put(name,b);addRenderableWidget(b);
    }
    private int number(String name,int min,int max){
        int n=Integer.parseInt(fields.get(name).getValue());
        if(n<min||n>max)throw new IllegalArgumentException();return n;
    }
    private boolean read(){
        try{
            int ms=number("시간 ms",50,1500), d=number("거리 px",0,2048), k=number("크기 %",10,250),
                x=number("시작 X",-2048,2048),y=number("시작 Y",-2048,2048);
            var s=spec();s.duration=ms;s.distance=d;s.scale=k;s.x=x;s.y=y;
            status="";return true;
        }catch(IllegalArgumentException e){status="입력 범위를 확인하세요";return false;}
    }
    private void change(Runnable r){if(read()){r.run();testStart=-1;rebuildWidgets();}}
    @Override protected void init(){
        setupUi();fields.clear();
        int x=px()+12,y=py(),w=pw()-24,h=(w-4)/2,t=(w-8)/3;
        if(folder==null){
            String[] labels={"GUI 등장","GUI 퇴장","페이지 전환"};
            for(int i=0;i<3;i++){int j=i;btn((tab==i?"• ":"")+labels[i],x+i*(t+4),y+22,t,()->change(()->tab=j));}
        }
        var s=spec();
        int e=SceneMotion.EFFECTS.indexOf(s.effect),c=ElementMotion.CURVES.indexOf(s.easing);
        btn("효과: "+SceneMotion.LABELS.get(e)+"  ▾",x,y+47,w,()->{if(read())openChoices(SceneMotion.LABELS,e,x,y+47,w,20,k->{s.effect=SceneMotion.EFFECTS.get(k);if("zoom".equals(s.effect)&&s.scale==100)s.scale=72;testStart=-1;rebuildWidgets();});});
        field("시간 ms",s.duration,x,y+80,t);field("거리 px",s.distance,x+t+4,y+80,t);field("크기 %",s.scale,x+2*(t+4),y+80,t);
        field("시작 X",s.x,x,y+113,h);field("시작 Y",s.y,x+h+4,y+113,h);
        btn("속도 곡선: "+ElementMotion.CURVE_LABELS.get(c)+"  ▾",x,y+135,w,()->{if(read())openChoices(ElementMotion.CURVE_LABELS,c,x,y+135,w,20,k->{s.easing=ElementMotion.CURVES.get(k);testStart=-1;rebuildWidgets();});});
        btn("샘플 재생",x,y+159,h,()->{if(read())testStart=Editor.motionTime();});
        btn("현재 탭 초기화",x+h+4,y+159,h,()->{set(new SceneMotion.Spec());testStart=-1;rebuildWidgets();});
        btn("취소",x,y+234,h,this::onClose);
        var apply=new StudioButton("적용",x+h+4,y+234,h,20,()->{
            if(!read()||folder!=null&&!owner.l.folders.contains(folder))return;
            owner.checkpoint();
            if(folder==null)owner.l.sceneMotion=draft.sanitized();else folder.motion=group.sanitized();
            onClose();
        });apply.primaryAction=true;addRenderableWidget(apply);
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px(),y=py(),w=pw();panel(g,x,y,w,258);
        g.drawString(font,font.plainSubstrByWidth(folder==null?"GUI 전체 전환 연출":"그룹 연출 / "+folder.name,w-24),x+12,y+7,EditorTheme.TEXT,false);
        for(var e:fields.entrySet())g.drawString(font,e.getKey(),e.getValue().getX()-4,e.getValue().getY()-11,0xffb8c5d4);
        var s=spec();long elapsed=testStart<0?Long.MAX_VALUE:Math.max(0,Editor.motionTime()-testStart);
        double p=Math.min(1,elapsed/(double)s.duration);
        boolean out=folder==null&&tab==1, page=folder==null&&tab==2;
        var f=(testStart<0||elapsed>=s.duration*(page?2L:1L))?ElementMotion.Frame.IDENTITY:
            page&&elapsed<s.duration?s.frame(1-p,true):s.frame(out?1-p:page?(elapsed-s.duration)/(double)s.duration:p,false);
        int ax=x+12,ay=y+183,aw=w-24;
        EditorTheme.rounded(g,ax,ay,aw,32,4,0xff17202b);
        scaledScissor(g,ax,ay,ax+aw,ay+32);
        g.pose().pushPose();
        try{
            double cx=x+w/2.0,cy=ay+16;
            g.pose().translate(cx+f.dx()*.22,cy+f.dy()*.22,0);
            g.pose().scale((float)f.scale(),(float)f.scale(),1);
            EditorTheme.rounded(g,-38,-10,76,20,4,0xff395674);
            g.drawCenteredString(font,folder==null?"GUI 샘플":"그룹 샘플",0,-4,0xffe4effa);
        }finally{g.pose().popPose();g.disableScissor();}
        String tip=folder==null?"거리: 캔버스 px · 페이지는 나가기/들어오기 각각 적용":"일반 그룹 · 가장 가까운 설정 그룹 우선";
        g.drawString(font,font.plainSubstrByWidth(status.isBlank()?tip:status,w-24),x+12,y+222,status.isBlank()?0xffaab8c8:0xffffba80);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
