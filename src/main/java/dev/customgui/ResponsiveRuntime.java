package dev.customgui;

import java.util.*;
import static dev.customgui.Studio.Element;

/** Cached placement for page blocks. Scroll children inherit the marker translation. */
final class ResponsiveRuntime {
    private List<ScrollScene.Block> cached;
    private double ex,ey;
    private final IdentityHashMap<Element,ResponsiveLayout.Shift> shifts=new IdentityHashMap<>();
    void prepare(List<ScrollScene.Block> blocks,double extraX,double extraY){
        if(cached==blocks&&ex==extraX&&ey==extraY)return;
        cached=blocks;ex=extraX;ey=extraY;shifts.clear();
        Map<String,ResponsiveLayout.Anchor> anchors=new LinkedHashMap<>();
        boolean any=false;
        for(var b:blocks){
            Element a=b.element;
            if(a.dynamicGenerated||a.mediaId==null||a.mediaId.isBlank())continue;
            var spec=a.anchor==null?null:a.anchor.clean();anchors.putIfAbsent(a.mediaId,spec);
            any|=spec!=null&&(!"canvas".equals(spec.mode)||spec.offsetX!=0||spec.offsetY!=0);
        }
        if(!any)return;
        var positions=ResponsiveLayout.resolve(anchors,extraX,extraY);
        for(var b:blocks){
            var shift=positions.getOrDefault(b.element.mediaId,ResponsiveLayout.Shift.ZERO);
            if(!shift.equals(ResponsiveLayout.Shift.ZERO))shifts.put(b.element,shift);
            for(var child:b.children)if(!shift.equals(ResponsiveLayout.Shift.ZERO))shifts.put(child,shift);
        }
    }
    ResponsiveLayout.Shift shift(Element a){return shifts.getOrDefault(a,ResponsiveLayout.Shift.ZERO);}
}
