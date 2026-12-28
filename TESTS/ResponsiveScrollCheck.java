package dev.customgui;
import java.util.*;
import static dev.customgui.Studio.*;
public class ResponsiveScrollCheck {
 static void check(boolean b){if(!b)throw new AssertionError("anchored scroll invariant");}
 static Element el(String type,String group,int x,int y,int w,int h){Element a=new Element();a.type=type;a.layerGroup=group;a.x=x;a.y=y;a.w=w;a.h=h;return a;}
 public static void main(String[] args){
  Layout l=new Layout();Element root=el("scroll","g",10,20,100,80),child=el("button","g",14,24,50,20),far=el("button","g",14,170,50,20);
  Folder g=new Folder();g.id="g";l.folders.add(g);l.elements.addAll(List.of(root,child,far));
  root.anchor=new ResponsiveLayout.Anchor();root.anchor.mode="bottom_right";
  var sc=new ScrollScene();var rt=new ResponsiveRuntime();var blocks=sc.blocks(l,1);rt.prepare(blocks,200,100);sc.placement=rt::shift;
  var r=sc.region(blocks.get(0));check(r.outer.x()==110&&r.outer.y()==70);check(r.x(child)==114&&r.y(child)==74&&r.draws(child)&&!r.draws(far));
  check(!sc.wheel(l,1,20,40,-1,false));check(sc.wheel(l,1,140,100,-2,false));
  r=sc.region(blocks.get(0));check(r.offsetY==48&&r.y(child)==26);
  var thumb=r.vertical.thumb();check(sc.pressBar(r,thumb.x()+1,thumb.y()+1));check(sc.drag(l,1,1000,1000));check(sc.region(blocks.get(0)).offsetY==r.maxY);sc.release();
  rt.prepare(blocks,0,0);r=sc.region(blocks.get(0));check(r.outer.x()==10&&r.outer.y()==20);
  check(root.x==10&&root.y==20&&child.x==14&&child.y==24);
  System.out.println("ResponsiveScrollCheck PASS");
 }
}
