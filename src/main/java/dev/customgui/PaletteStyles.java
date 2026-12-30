package dev.customgui;
import static dev.customgui.Studio.Element;

/** Apply palette fields only; preserve assets, geometry, content, events and transparency. */
final class PaletteStyles {
    static String hex(int n){return String.format(java.util.Locale.ROOT,"%06X",n&0xFFFFFF);}
    static String color(String value,int fallback){return StylePalette.hex(value)?value.toUpperCase(java.util.Locale.ROOT):hex(fallback);}
    static StylePalette capture(Element e,String name){
        var paint=SurfaceStyle.paint(e,false,false,false);
        var state=DesignData.state(e,0);
        return new StylePalette(name,state==null?color(e.surfaceColor,paint.fill()):color(state.color,paint.fill()),
            state==null?color(e.surfaceBorderColor,paint.border()):color(state.border,paint.border()),color(e.textColor,0xFFFFFF),
            SurfaceStyle.limit(state==null?e.surfaceRadius:state.radius,0,16),SurfaceStyle.limit(state==null?e.surfaceOpacity:state.opacity,0,100),
            SurfaceStyle.limit(e.textScale,10,800),e.textBold);
    }
    static boolean supports(Element e,int mode){
        if(e==null||e.locked)return false;
        boolean text="text".equals(e.type)||"button".equals(e.type);
        boolean surface=SurfaceStyle.eligible(e);
        return switch(mode){case 1,2->surface;case 3->text;default->surface||text;};
    }
    static void apply(Element e,StylePalette p,int mode){
        if(p==null||!p.valid()||!supports(e,mode))return;
        if(SurfaceStyle.eligible(e)&&(mode==0||mode==1||mode==2)){
            if(mode==0||mode==1)e.surfaceColor=p.background();
            if(mode==0||mode==2)e.surfaceBorderColor=p.border();
            if(mode==0){e.surfaceStyle="modern";e.surfaceRadius=p.radius();e.surfaceOpacity=p.opacity();}
            for(int i=0;i<4;i++){
                var state=DesignData.state(e,i);if(state==null)continue;
                if(mode==0||mode==1){
                    int base=SurfaceStyle.rgb(p.background(),0x273341);
                    int fill=switch(i){case 1->SurfaceStyle.mix(base,0xffffff,15);case 2->SurfaceStyle.mix(base,0x000000,22);case 3->SurfaceStyle.mix(base,0x525252,50);default->base;};
                    state.color=hex(fill);
                }
                if(mode==0||mode==2)state.border=p.border();
                if(mode==0){state.radius=p.radius();state.opacity=p.opacity();}
            }
        }
        if(("text".equals(e.type)||"button".equals(e.type))&&(mode==0||mode==3)){
            e.textColor=p.text();if(mode==0){e.textScale=p.scale();e.textBold=p.bold();}
        }
    }
}
