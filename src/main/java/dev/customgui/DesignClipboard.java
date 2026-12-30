package dev.customgui;
import static dev.customgui.Studio.Element;

/** Visual-only clipboard. Never copies identity, geometry, actions, item or variable data. */
final class DesignClipboard {
    static boolean compatible(Element from,Element to){
        return from!=null&&to!=null&&from.type.equals(to.type);
    }
    static void paste(Element f,Element t){
        if(!compatible(f,t))return;
        SurfaceStyle.copySurface(f,t);
        var oldTip=t.tooltipDesign;
        DesignData.copy(f,t);
        if(t.tooltipDesign==null&&oldTip!=null)t.tooltipDesign=new DesignData.Tip();
        if(t.tooltipDesign!=null){
            t.tooltipDesign.enabled=oldTip!=null&&oldTip.enabled;
            t.tooltipDesign.text=oldTip==null?"":oldTip.text;
        }
        t.transparent=f.transparent;
        t.textScale=f.textScale;t.textScaleX=f.textScaleX;t.textOpacity=f.textOpacity;
        t.textSpacing=f.textSpacing;t.textLineGap=f.textLineGap;t.textRotation=f.textRotation;t.textPadding=f.textPadding;
        t.textGradientEnd=f.textGradientEnd;t.textGradientAngle=f.textGradientAngle;
        t.textColor=f.textColor;t.textOutlineColor=f.textOutlineColor;t.textShadowColor=f.textShadowColor;
        t.textFont=f.textFont;t.textAlign=f.textAlign;t.textVertical=f.textVertical;t.textEffect=f.textEffect;
        t.textBold=f.textBold;t.textItalic=f.textItalic;t.textUnderline=f.textUnderline;t.textStrike=f.textStrike;
        t.textShadow=f.textShadow;t.textWrap=f.textWrap;t.textOutline=f.textOutline;t.textOutlineSaved=f.textOutlineSaved;
        t.textGlow=f.textGlow;t.textGlowColor=f.textGlowColor;
        if("button".equals(f.type)){
            t.normalImage=f.normalImage;t.hoverImage=f.hoverImage;t.pressedImage=f.pressedImage;
            t.playingImage=f.playingImage;t.pausedImage=f.pausedImage;t.playingHover=f.playingHover;t.pausedHover=f.pausedHover;
        }
        if("scroll".equals(f.type)){
            t.scrollBackgroundImage=f.scrollBackgroundImage;t.scrollTrackImage=f.scrollTrackImage;t.scrollThumbImage=f.scrollThumbImage;
            t.scrollTrackColor=f.scrollTrackColor;t.scrollThumbColor=f.scrollThumbColor;t.scrollBarRadius=f.scrollBarRadius;
            t.scrollTrackOpacity=f.scrollTrackOpacity;t.scrollThumbOpacity=f.scrollThumbOpacity;t.scrollBackgroundHover=f.scrollBackgroundHover;
        }
    }
}
