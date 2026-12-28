package dev.customgui;
import java.util.*;
import static dev.customgui.Studio.*;
class GroupMotionCheck {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void near(double a,double b){check(Math.abs(a-b)<.000001);}
 public static void main(String[] args){
  Layout l=new Layout();Folder f=new Folder();f.id="f";f.motion=new SceneMotion.Spec();f.motion.effect="custom";f.motion.x=20;f.motion.scale=50;f.motion.easing="linear";f.motion.duration=200;l.folders.add(f);
  Element a=new Element(),b=new Element();a.layerGroup=b.layerGroup="f";b.x=100;l.elements.add(a);l.elements.add(b);
  GroupMotionRuntime m=new GroupMotionRuntime();m.begin(1,l.elements,l,1000);
  var fa=m.frame(a,10,10);var fb=m.frame(b,110,10);near(fa.dx(),45);near(fb.dx(),-5);near(fa.scale(),.5);
  var c=GroupMotionRuntime.combine(fa,new ElementMotion.Frame(10,0,.8,true,true,.5));near(c.dx(),50);near(c.scale(),.4);near(c.opacity(),.5);near(c.inverseX(10+c.dx()+5*c.scale(),10),15);
  m.begin(1,l.elements,l,1200);check(!m.contains(a));m.begin(2,l.elements,l,1201);check(m.contains(a));
  Element sc=new Element();sc.type="scroll";sc.layerGroup="f";l.elements.add(sc);check(!GroupMotionRuntime.eligible(l,f));m.clear();m.begin(1,l.elements,l,1300);check(!m.contains(a));
  System.out.println("GroupMotionCheck PASS");
 }
}
