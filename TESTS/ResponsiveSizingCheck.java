package dev.customgui;
import java.util.*;
import static dev.customgui.Studio.*;
import static dev.customgui.ResponsiveLayout.*;
public class ResponsiveSizingCheck {
 static void check(boolean b){if(!b)throw new AssertionError("size / spacing invariant");}
 static Element e(String type,String id,int x,int y,int w,int h){var a=new Element();a.type=type;a.mediaId=id;a.x=x;a.y=y;a.w=w;a.h=h;return a;}
 public static void main(String[] args){
  var root=e("scroll","scroll",10,20,100,80);root.layerGroup="g";root.anchor=new Anchor();root.anchor.mode="center";root.anchor.stretchX=root.anchor.stretchY=true;
  var child=e("button","child",14,24,50,20);child.layerGroup="g";child.anchor=new Anchor();child.anchor.stretchX=true;
  var far=e("button","far",14,170,50,20);far.layerGroup="g";
  var follow=e("text","follow",120,110,30,10);follow.anchor=new Anchor();follow.anchor.mode="linked";follow.anchor.target="scroll";follow.anchor.followRight=follow.anchor.followBottom=true;
  var f=new Folder();f.id="g";var l=new Layout();l.folders.add(f);l.elements.addAll(List.of(root,child,far,follow));
  var sc=new ScrollScene();var blocks=sc.blocks(l,1);var rt=new ResponsiveRuntime();sc.placement=rt::shift;sc.sizing=rt::size;
  rt.prepare(blocks,200,100);
  var r=sc.region(blocks.get(0));check(r.outer.w()==300&&r.outer.h()==180&&r.outer.x()==-90&&r.outer.y()==-30);
  check(r.x(child)==-86&&r.y(child)==-26&&rt.size(child).w()==50);
  check(rt.shift(follow).equals(new Shift(100,50)));check(r.maxY==0);
  rt.prepare(blocks,-60,-40);r=sc.region(blocks.get(0));check(r.outer.w()==40&&r.outer.h()==40&&r.outer.x()==40&&r.outer.y()==40);
  check(rt.shift(follow).equals(new Shift(-30,-20)));check(r.maxY>0);check(sc.wheel(l,1,45,45,-1,false));check(sc.region(blocks.get(0)).offsetY==24);
  rt.prepare(blocks,0,0);check(sc.region(blocks.get(0)).outer.w()==100);check(root.w==100&&root.h==80&&child.w==50);
  check(size(root.anchor,"scroll",100,80,-1000,10000).equals(new Size(1,4096)));
  check(size(root.anchor,"text",100,80,100,100).equals(new Size(100,80)));
  check(root.anchor.clean().stretchX&&follow.anchor.clean().followRight);
  System.out.println("ResponsiveSizingCheck PASS");
 }
}
