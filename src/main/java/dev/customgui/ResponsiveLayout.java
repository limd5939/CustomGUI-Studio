package dev.customgui;

import java.util.*;

/** Pure viewport geometry. Never changes authored coordinates or element identity. */
final class ResponsiveLayout {
    static final List<String> MODES=List.of("legacy","fit","native");
    static final List<String> MODE_LABELS=List.of("기존 배율","화면에 맞춤","원본 크기 우선");
    static final List<String> ANCHORS=List.of("canvas","top_left","top","top_right","left","center","right","bottom_left","bottom","bottom_right","linked");
    static final List<String> ANCHOR_LABELS=List.of("기존 캔버스 위치","왼쪽 위","위 중앙","오른쪽 위","왼쪽 중앙","화면 중앙","오른쪽 중앙","왼쪽 아래","아래 중앙","오른쪽 아래","다른 요소에 연결");
    static final class Settings {
        String mode="legacy";
        Settings clean(){var s=new Settings();s.mode=MODES.contains(mode==null?"":mode)?mode:"legacy";return s;}
    }
    static final class Anchor {
        String mode="canvas",target="";
        int offsetX,offsetY;
        boolean stretchX,stretchY,followRight,followBottom;
        Anchor clean(){
            Anchor a=new Anchor();a.mode=ANCHORS.contains(mode==null?"":mode)?mode:"canvas";
            a.target=target==null?"":target.substring(0,Math.min(128,target.length()));
            a.offsetX=clamp(offsetX,-4096,4096);a.offsetY=clamp(offsetY,-4096,4096);
            a.stretchX=stretchX;a.stretchY=stretchY;a.followRight=followRight;a.followBottom=followBottom;return a;
        }
    }
    record Shift(int x,int y){static final Shift ZERO=new Shift(0,0);}
    record Size(int w,int h) {}
    static boolean canStretch(String type){return "image".equals(type)||"button".equals(type)||"scroll".equals(type);}
    static Size size(Anchor a,String type,int w,int h,double ex,double ey){
        if(a==null||!canStretch(type))return new Size(w,h);
        return new Size(a.stretchX?clamp(bounded(w+ex),1,4096):w,a.stretchY?clamp(bounded(h+ey),1,4096):h);
    }
    static Shift sizeCorrection(Anchor a,int dw,int dh){
        if(a==null)return Shift.ZERO;
        int fx=switch(a.mode){case "top_right","right","bottom_right"->2;case "top_left","left","bottom_left","canvas","linked"->0;default->1;};
        int fy=switch(a.mode){case "bottom_left","bottom","bottom_right"->2;case "top_left","top","top_right","canvas","linked"->0;default->1;};
        return new Shift(bounded(-dw*fx/2.0),bounded(-dh*fy/2.0));
    }
    static int clamp(int n,int lo,int hi){return Math.max(lo,Math.min(hi,n));}
    static double scale(String mode,int screenW,int screenH,int canvasW,int canvasH){
        double fit=Math.min(Math.max(1,screenW)/(double)Math.max(1,canvasW),Math.max(1,screenH)/(double)Math.max(1,canvasH));
        return switch(mode==null?"legacy":mode){
            case "fit"->Math.min(4,fit);
            case "native"->Math.min(1,fit);
            default->Math.min(1,Math.min(Math.max(1,screenW-300)/(double)Math.max(1,canvasW),Math.max(1,screenH-56)/(double)Math.max(1,canvasH)));
        };
    }
    static Shift viewport(Anchor a,double extraX,double extraY){
        if(a==null||"linked".equals(a.mode))return Shift.ZERO;
        int fx=switch(a.mode){case "top_left","left","bottom_left"->-1;case "top_right","right","bottom_right"->1;default->0;};
        int fy=switch(a.mode){case "top_left","top","top_right"->-1;case "bottom_left","bottom","bottom_right"->1;default->0;};
        return new Shift(bounded(fx*extraX/2+a.offsetX),bounded(fy*extraY/2+a.offsetY));
    }
    private static int bounded(double v){return (int)Math.round(Math.max(-1000000,Math.min(1000000,v)));}
    /** Resolve only the current page's top-level elements. Missing targets or cycles fall back to canvas. */
    static Map<String,Shift> resolve(Map<String,Anchor> anchors,double extraX,double extraY){
        return resolve(anchors,extraX,extraY,Map.of(),Map.of());
    }
    static Map<String,Shift> resolve(Map<String,Anchor> anchors,double extraX,double extraY,Map<String,Shift> correction,Map<String,Size> growth){
        Map<String,Shift> out=new HashMap<>();
        Set<String> invalidIds=new HashSet<>();
        for(String id:anchors.keySet()){
            if(out.containsKey(id))continue;
            List<String> chain=new ArrayList<>();
            Set<String> seen=new HashSet<>();
            String cursor=id;Shift base=Shift.ZERO;boolean invalid=false;
            while(true){
                if(out.containsKey(cursor)){base=out.get(cursor);invalid=invalidIds.contains(cursor);break;}
                if(!anchors.containsKey(cursor)||!seen.add(cursor)){invalid=true;break;}
                Anchor a=anchors.get(cursor);
                if(a==null||!"linked".equals(a.mode)){base=viewport(a,extraX,extraY);Shift fix=correction.getOrDefault(cursor,Shift.ZERO);base=new Shift(bounded((double)base.x+fix.x),bounded((double)base.y+fix.y));out.put(cursor,base);break;}
                chain.add(cursor);cursor=a.target;
                if(cursor==null||cursor.isBlank()){invalid=true;break;}
            }
            for(int i=chain.size()-1;i>=0;i--){
                String item=chain.get(i);Anchor a=anchors.get(item);
                if(!invalid){
                    Size delta=growth.getOrDefault(a.target,new Size(0,0));
                    base=new Shift(bounded((double)base.x+a.offsetX+(a.followRight?delta.w:0)),bounded((double)base.y+a.offsetY+(a.followBottom?delta.h:0)));
                }
                out.put(item,invalid?Shift.ZERO:base);if(invalid)invalidIds.add(item);
            }
        }
        return out;
    }
    static void remap(Anchor a,Map<String,String> ids){
        if(a!=null&&"linked".equals(a.mode)&&a.target!=null){
            if(ids.containsKey(a.target))a.target=ids.get(a.target);
            else {a.mode="canvas";a.target="";a.offsetX=a.offsetY=0;a.followRight=a.followBottom=false;}
        }
    }
}
