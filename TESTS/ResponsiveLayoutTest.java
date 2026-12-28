package dev.customgui;
import java.util.*;
import static dev.customgui.ResponsiveLayout.*;
public class ResponsiveLayoutTest {
 static void check(boolean a){if(!a)throw new AssertionError("responsive invariant");}
 static Anchor a(String mode,int x,int y,String target){var a=new Anchor();a.mode=mode;a.offsetX=x;a.offsetY=y;a.target=target;return a;}
 public static void main(String[] args){
  check(scale("legacy",800,400,500,344)==1);
  check(scale("legacy",600,400,500,344)==.6);
  check(scale("fit",1000,600,500,300)==2);
  check(scale("native",1000,600,500,300)==1);
  check(scale("fit",200,100,500,250)==.4);
  Map<String,Anchor> nodes=new LinkedHashMap<>();
  nodes.put("old",null);nodes.put("left",a("top_left",0,0,""));nodes.put("right",a("bottom_right",-5,10,""));
  nodes.put("linked",a("linked",3,-4,"right"));nodes.put("linked2",a("linked",2,5,"linked"));
  nodes.put("missing",a("linked",5,9,"absent"));nodes.put("cycle",a("linked",0,3,"cycle2"));nodes.put("cycle2",a("linked",1,2,"cycle"));nodes.put("cycle3",a("linked",10,20,"cycle"));
  var result=resolve(nodes,200,100);
  check(result.get("old").equals(Shift.ZERO));check(result.get("left").equals(new Shift(-100,-50)));
  check(result.get("right").equals(new Shift(95,60)));check(result.get("linked").equals(new Shift(98,56)));check(result.get("linked2").equals(new Shift(100,61)));
  for(String id:List.of("missing","cycle","cycle2","cycle3"))check(result.get(id).equals(Shift.ZERO));
  check(viewport(a("canvas",20,-10,""),100,200).equals(new Shift(20,-10)));
  Anchor b=a("linked",3,4,"right");remap(b,Map.of("right","new"));check(b.target.equals("new"));remap(b,Map.of());check(b.mode.equals("canvas")&&b.offsetX==0);
  check(a("invalid",100000,-100000,"").clean().offsetX==4096);
  System.out.println("ResponsiveLayoutTest PASS");
 }
}
