package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Visual scrub/replay with a simulated sample; never dispatches game actions. */
final class TimelineSample extends Studio.ScaledScreen {
    private final TimelinePanel owner;
    private final TimelineMotion.Settings cfg;
    private final boolean alpha;
    private long start=Editor.motionTime();
    private int time;
    private boolean playing=true,scrubbing;
    TimelineSample(TimelinePanel owner,TimelineMotion.Settings cfg,boolean alpha){
        super(Component.literal("타임라인 미리보기"));this.owner=owner;this.cfg=cfg;this.alpha=alpha;
    }
    private int pw(){return Math.min(330,width-12);}
    private int px(){return (width-pw())/2;}
    private int py(){return Math.max(2,(height-190)/2);}
    private int duration(){return Math.max(50,cfg.length());}
    private int left(){return px()+12;}
    private int span(){return pw()-24;}
    @Override protected void init(){
        setupUi();int x=left(),y=py()+162,w=(span()-8)/3;
        addRenderableWidget(new StudioButton("다시 재생",x,y,w,20,()->{playing=true;time=0;start=Editor.motionTime();}));
        addRenderableWidget(new StudioButton("정지",x+w+4,y,w,20,()->playing=false));
        addRenderableWidget(new StudioButton("돌아가기",x+2*(w+4),y,w,20,this::onClose));
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px(),y=py();panel(g,x,y,pw(),190);
        g.drawString(font,"타임라인 미리보기",x+12,y+7,EditorTheme.TEXT,false);
        if(playing){time=(int)Math.min(duration(),Math.max(0,Editor.motionTime()-start));if(time>=duration())playing=false;}
        int l=left(),top=y+22,w=span(),h=104;EditorTheme.rounded(g,l,top,w,h,4,0xff17202b);
        var f=cfg.frame(time,alpha);double cx=l+w/2.0,cy=top+h/2.0;
        scaledScissor(g,l,top,l+w,top+h);g.pose().pushPose();
        try{
            if(f.draw()){
                g.pose().translate(cx+f.dx()*.25,cy+f.dy()*.25,0);
                g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees((float)f.angle()));
                g.pose().scale((float)f.scale(),(float)f.scale(),1);
                EditorTheme.rounded(g,-37,-12,74,24,4,MotionPaint.alpha(0xff40617e,f.opacity()));
                if(f.opacity()>=.02)g.drawCenteredString(font,"샘플 요소",0,-4,MotionPaint.alpha(0xffe3edf8,f.opacity()));
            }
        }finally{g.pose().popPose();g.disableScissor();}
        EditorTheme.rounded(g,l,y+137,w,8,3,0xff354352);
        int end=l+(int)(w*time/(double)duration());
        g.fill(l,y+138,end,y+144,0xff729dcb);g.fill(end-1,y+135,end+2,y+147,0xffe9f3ff);
        g.drawString(font,time+" / "+duration()+" ms · 거리 25% 표시",l,y+150,0xffaab8c8,false);
        renderControls(g,mx,my,dt);
    }
    private void seek(double x){playing=false;time=(int)Math.round(ElementMotion.clamp((x-left())/span(),0,1)*duration());}
    @Override boolean clickUi(double x,double y,int b){if(b==0&&y>=py()+132&&y<=py()+148&&x>=left()&&x<=left()+span()){scrubbing=true;seek(x);return true;}return super.clickUi(x,y,b);}
    @Override boolean dragUi(double x,double y,int b,double dx,double dy){if(b==0&&scrubbing){seek(x);return true;}return super.dragUi(x,y,b,dx,dy);}
    @Override boolean releaseUi(double x,double y,int b){if(b==0&&scrubbing){scrubbing=false;return true;}return super.releaseUi(x,y,b);}
    @Override public void onClose(){minecraft.setScreen(owner);}
}
