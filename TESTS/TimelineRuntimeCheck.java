package dev.customgui;
import java.util.List;
import static dev.customgui.Studio.Element;
class TimelineRuntimeCheck{
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void near(double a,double b){check(Math.abs(a-b)<.00001);}
 static Element element(String trigger){
  Element e=new Element();e.type="text";e.timeline=new TimelineMotion.Settings();e.timeline.enabled=true;e.timeline.trigger=trigger;
  var t=e.timeline.tracks[0];t.enabled=true;t.from=100;t.to=0;t.duration=1000;t.easing="linear";return e;
 }
 public static void main(String[] args){
  var self=element("self");var any=element("button");any.timeline.source="button1";var note=element("buy");var enter=element("enter");
  var button=new Element();button.type="button";button.mediaId="button1";
  var elements=List.of(self,any,note,enter,button);var m=new TimelineRuntime();
  m.begin(1,elements,1000);near(m.frame(enter).dx(),100);near(m.frame(self).dx(),0);
  check(m.click(button,1100));m.begin(1,elements,1200);near(m.frame(any).dx(),90);near(m.frame(self).dx(),0);
  check(m.click(self,1200));m.notice("buy",1200);m.begin(1,elements,1300);near(m.frame(self).dx(),90);near(m.frame(note).dx(),90);
  m.begin(2,elements,1400);near(m.frame(self).dx(),0);near(m.frame(note).dx(),0);near(m.frame(enter).dx(),100);
  m.begin(2,List.of(button),1500);check(!m.contains(self));var conditional=element("condition");conditional.timeline.condition.condition="sneaking";conditional.timeline.hideWhenFalse=true;
  var off=new ElementMotion.Context(true,false,100,"",false);var on=new ElementMotion.Context(true,false,100,"",true);
  m.begin(3,List.of(conditional),2000,()->off);check(!m.frame(conditional).draw());
  m.begin(3,List.of(conditional),2100,()->on);near(m.frame(conditional).dx(),100);
  m.begin(3,List.of(conditional),2300,()->on);near(m.frame(conditional).dx(),80);
  m.begin(3,List.of(conditional),2400,()->off);check(!m.frame(conditional).interactive());
  m.begin(3,List.of(conditional),2500,()->on);near(m.frame(conditional).dx(),100);
  System.out.println("TimelineRuntimeCheck PASS");
 }
}
