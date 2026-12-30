package dev.customgui;
import java.util.*;
public class InteractiveInputsTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 public static void main(String[] args){
    var s=new FormInput.Spec();s.key="number";s.type="number";s.min="-2.5";s.max="5";
    check(FormInput.accepts(s,"-2.5")&&FormInput.accepts(s,"5")&&!FormInput.accepts(s,"5.1")&&!FormInput.accepts(s,"abc"),"range");
    s.max="-3";check(!FormInput.valid(s),"reversed range");
    s.type="radio";s.key="choice";s.radioValue="blue";
    check(FormInput.accepts(s,"blue")&&!FormInput.accepts(s,"red")&&FormInput.initialCompatible(s,"red"),"radio shared variable");
    check(FormInput.label(s,"blue","red").startsWith("(○)")&&FormInput.label(s,"blue","blue").startsWith("(●)"),"radio display");
    check(GuiVariables.persistent(List.of("name","missing","bad key"),Map.of("name","hello")).equals(Set.of("name")),"opt-in only");
    check(!new FormInput.Spec().inline,"old popup compatibility");
    System.out.println("InteractiveInputsTest PASS");
 }
}
