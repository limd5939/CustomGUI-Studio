package dev.customgui;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Read-only layout inspection using the same viewport/scroll geometry as runtime. */
final class ResponsivePreviewPanel extends ScaledScreen {
    private static final List<String> LABELS=List.of("320 × 180 (16:9)","640 × 360 (16:9)","854 × 480 (16:9)","480 × 360 (4:3)","960 × 400 (울트라와이드)");
    private static final int[][] SIZES={{320,180},{640,360},{854,480},{480,360},{960,400}};
    private final Editor owner;
    private final ScrollScene scene=new ScrollScene();
    private final ResponsiveRuntime runtime=new ResponsiveRuntime();
    private int preset=2;
    private boolean original;
    ResponsivePreviewPanel(Editor editor){super(Component.literal("해상도 배치 미리보기"));owner=editor;scene.placement=runtime::shift;scene.sizing=runtime::size;}
    private int pw(){return Math.min(width-8,640);}
    private int px(){return (width-pw())/2;}
    @Override protected void init(){
        setupUi();int x=px()+10,w=pw()-20;
        int select=w-111;
        addRenderableWidget(new StudioButton(LABELS.get(preset)+" ▾",x,23,select,19,
            ()->openChoices(LABELS,preset,x,23,select,19,i->{preset=i;rebuildWidgets();})));
        addRenderableWidget(new StudioButton(original?"원본 배치":"반응형 적용",x+select+4,23,107,19,()->{original=!original;rebuildWidgets();}));
        addRenderableWidget(new StudioButton("돌아가기",x,height-27,w,19,this::onClose));
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px(),y=49,w=pw(),h=Math.max(20,height-96);
        panel(g,x,2,w,height-4);
        g.drawString(font,"해상도 배치 미리보기 · 논리 GUI 픽셀",x+10,9,EditorTheme.TEXT,false);
        int sw=SIZES[preset][0],sh=SIZES[preset][1],cw=owner.cw(),ch=owner.ch();
        String mode=owner.l.responsive==null?"legacy":owner.l.responsive.clean().mode;
        double scale=ResponsiveLayout.scale(mode,sw,sh,cw,ch);
        double fit=Math.min((w-20)/(double)sw,h/(double)sh);
        int dw=Math.max(1,(int)Math.round(sw*fit)),dh=Math.max(1,(int)Math.round(sh*fit)),sx=x+(w-dw)/2,sy=y+(h-dh)/2;
        g.fill(sx,sy,sx+dw,sy+dh,0xff141a21);g.renderOutline(sx,sy,dw,dh,0xff8499b0);
        var blocks=scene.blocks(owner.l,owner.currentPage);
        runtime.prepare(blocks,sw/scale-cw,sh/scale-ch);
        scene.placement=original?a->ResponsiveLayout.Shift.ZERO:runtime::shift;
        scene.sizing=original?a->new ResponsiveLayout.Size(a.w,a.h):runtime::size;
        double k=scale*fit;int bx=sx+(int)Math.round((sw-cw*scale)*fit/2),by=sy+(int)Math.round((sh-ch*scale)*fit/2);
        scaledScissor(g,sx,sy,sx+dw,sy+dh);
        try{
            g.renderOutline(bx,by,Math.max(1,(int)Math.round(cw*k)),Math.max(1,(int)Math.round(ch*k)),0xff4b647c);
            for(var b:blocks){
                Element a=b.element;if(a.editorHidden)continue;
                if(b.scroll()){
                    var r=scene.region(b);
                    box(g,a,r.outer.x(),r.outer.y(),r.outer.w(),r.outer.h(),bx,by,k,0x8054b6c5);
                    for(Element child:b.children)if(!child.editorHidden&&r.draws(child)){
                        int left=Math.max(r.clip.x(),r.x(child)),top=Math.max(r.clip.y(),r.y(child));
                        int right=Math.min(r.clip.right(),r.x(child)+child.w),bottom=Math.min(r.clip.bottom(),r.y(child)+child.h);
                        if(right>left&&bottom>top)box(g,child,left,top,right-left,bottom-top,bx,by,k,0x886d9ccd);
                    }
                }else{
                    var shf=scene.placement.apply(a);var z=scene.sizing.apply(a);
                    box(g,a,a.x+shf.x(),a.y+shf.y(),z.w(),z.h(),bx,by,k,0x886d9ccd);
                }
            }
        }finally{g.flush();g.disableScissor();}
        g.drawString(font,font.plainSubstrByWidth("배치 도식 · "+sw+"×"+sh+" · "+String.format(Locale.ROOT,"%.2f",scale)+"배 · 실제 렌더링은 일반 미리보기",w-20),x+10,height-41,0xffaab8c8,false);
        renderControls(g,mx,my,dt);
    }
    private void box(GuiGraphics g,Element a,int ax,int ay,int aw,int ah,int bx,int by,double k,int tint){
        int x=bx+(int)Math.round(ax*k),y=by+(int)Math.round(ay*k),w=Math.max(1,(int)Math.round(aw*k)),h=Math.max(1,(int)Math.round(ah*k));
        g.fill(x,y,x+w,y+h,tint);g.renderOutline(x,y,w,h,0xffa5c4df);
        if(w>20&&h>10)g.drawString(font,font.plainSubstrByWidth(a.layerName.isBlank()?a.type:a.layerName,w-4),x+2,y+2,0xffe4e8ef,false);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
