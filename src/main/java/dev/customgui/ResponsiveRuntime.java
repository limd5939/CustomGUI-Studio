package dev.customgui;

import java.util.*;
import static dev.customgui.Studio.Element;

/** Cached placement for page blocks. Scroll children inherit the marker translation. */
final class ResponsiveRuntime {
    private List<ScrollScene.Block> cached;
    private double ex,ey;
    private final IdentityHashMap<Element,ResponsiveLayout.Shift> shifts=new IdentityHashMap<>();
    private final IdentityHashMap<Element,ResponsiveLayout.Size> sizes=new IdentityHashMap<>();
    void prepare(List<ScrollScene.Block> blocks,double extraX,double extraY){
        if(cached==blocks&&ex==extraX&&ey==extraY)return;
        cached=blocks;ex=extraX;ey=extraY;shifts.clear();sizes.clear();
        Map<String,ResponsiveLayout.Anchor> anchors=new LinkedHashMap<>();
        boolean any=false;
        Map<String,ResponsiveLayout.Shift> corrections=new HashMap<>();
        Map<String,ResponsiveLayout.Size> growth=new HashMap<>();
        for(var b:blocks){
            Element a=b.element;
            if(a.dynamicGenerated||a.mediaId==null||a.mediaId.isBlank())continue;
            var spec=a.anchor==null?null:a.anchor.clean();anchors.putIfAbsent(a.mediaId,spec);
            var size=ResponsiveLayout.size(spec,a.type,a.w,a.h,extraX,extraY);
            int dw=size.w()-a.w,dh=size.h()-a.h;
            if(dw!=0||dh!=0){
                sizes.put(a,size);
                growth.put(a.mediaId,new ResponsiveLayout.Size(dw,dh));
                corrections.put(a.mediaId,ResponsiveLayout.sizeCorrection(spec,dw,dh));
            }
            any|=spec!=null&&(!"canvas".equals(spec.mode)||spec.offsetX!=0||spec.offsetY!=0||dw!=0||dh!=0);
        }
        if(!any)return;
        var positions=ResponsiveLayout.resolve(anchors,extraX,extraY,corrections,growth);
        for(var b:blocks){
            var shift=positions.getOrDefault(b.element.mediaId,ResponsiveLayout.Shift.ZERO);
            if(!shift.equals(ResponsiveLayout.Shift.ZERO))shifts.put(b.element,shift);
            for(var child:b.children)if(!shift.equals(ResponsiveLayout.Shift.ZERO))shifts.put(child,shift);
        }
    }
    ResponsiveLayout.Size size(Element a){var z=sizes.get(a);return z==null?new ResponsiveLayout.Size(a.w,a.h):z;}
    ResponsiveLayout.Shift shift(Element a){return shifts.getOrDefault(a,ResponsiveLayout.Shift.ZERO);}
}
