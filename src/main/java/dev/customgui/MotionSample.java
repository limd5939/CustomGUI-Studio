package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Non-interacting draft sample; never runs commands or transactions. */
final class MotionSample extends Studio.ScaledScreen {
    private final MotionPanel parent;
    private final ElementMotion.Settings settings;
    private ElementMotion.State state=new ElementMotion.State();
    private boolean show=true;
    MotionSample(MotionPanel parent,ElementMotion.Settings settings){
        super(Component.literal("애니메이션 샘플"));
        this.parent=parent;this.settings=settings;
    }
    private int pw(){return Math.min(300,width-12);}
    private int px(){return (width-pw())/2;}
    private int py(){return (height-150)/2;}
    @Override protected void init(){
        setupUi();int x=px()+10,y=py()+116,w=(pw()-28)/3;
        addRenderableWidget(new StudioButton("재생",x,y,w,20,()->{state=new ElementMotion.State();show=true;}));
        addRenderableWidget(new StudioButton("조건 전환",x+w+4,y,w,20,()->show=!show));
        addRenderableWidget(new StudioButton("돌아가기",x+2*(w+4),y,w,20,this::onClose));
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px(),y=py();panel(g,x,y,pw(),150);
        g.drawString(font,"애니메이션 샘플",x+10,y+8,EditorTheme.TEXT,false);
        int left=x+10,top=y+24,w=pw()-20,h=72;
        EditorTheme.rounded(g,left,top,w,h,5,0xff15202b);
        long now=Editor.motionTime();state.update(settings,show,now);
        double cx=left+w/2.0,cy=top+h/2.0;
        var f=state.frame(settings,mx>=cx-45&&mx<=cx+45&&my>=cy-12&&my<=cy+12,
            org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),0)==1,now);
        scaledScissor(g,left,top,left+w,top+h);g.pose().pushPose();
        try{
            if(f.draw()){
                g.pose().translate(cx+f.dx()*.25,cy+f.dy()*.25,0);
                g.pose().scale((float)f.scale(),(float)f.scale(),1);
                EditorTheme.rounded(g,-45,-12,90,24,5,MotionPaint.alpha(0xff395674,f.opacity()));
                g.drawCenteredString(font,"샘플 요소",0,-4,MotionPaint.alpha(0xffe4effa,f.opacity()));
            }
        }finally{g.pose().popPose();g.disableScissor();}
        g.drawString(font,"샘플은 실제 이동 거리의 25% 표시",left,y+101,0xffaab8c8);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
