package dev.customgui;
import java.util.*;
public class GuiVariablesTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args){
        var defaults=new LinkedHashMap<>(Map.of("count","0","ready","false","name","%var_count%"));
        var a=new GuiVariables.Bank(defaults);var b=new GuiVariables.Bank(defaults);
        check(a.add("count","2")&&"2".equals(a.get("count"))&&"0".equals(b.get("count")),"isolation");
        check(!a.set("missing","test")&&!a.set("count","\n")&&!a.set("count","x".repeat(129)),"bounds");
        check(GuiVariables.expand("%var_name%:%var_count%:%var_unknown%",a.values()).equals("%var_count%:2:"),"one pass");
        check(a.matches(GuiVariables.branch("count|ge|2|1"))&&!a.matches(GuiVariables.branch("ready|eq|true|2")),"branch");
        check(GuiVariables.branch("count|ge|x|1")==null&&GuiVariables.branch("count|eq|2|32")==null,"branch invalid");
        check(ClickEventRules.valid("set_var","ready=true",0,1)&&ClickEventRules.valid("add_var","count=-1.5",0,1)&&!ClickEventRules.valid("add_var","count=foo",0,1),"event");
        check(ClickEventRules.valid("if_var","ready|eq|true|2",0,1)&&!ClickEventRules.valid("skip","32",0,1),"skip");
        var r=new VisibilityRules.Rule();r.type="var";r.key="count";r.op="ge";r.value="2";
        var c=new VisibilityRules.Context(false,true,false,false,100,"",Map.of(),a.values());
        check(VisibilityRules.matches(r,c),"variable visibility");
        var s=new FormInput.Spec();s.key="ready";s.type="check";
        check(FormInput.accepts(s,"true")&&!FormInput.accepts(s,"1"),"checkbox");
        s.type="select";check(FormInput.accepts(s,"항목 1")&&!FormInput.accepts(s,"x"),"options");
        s.choices.add("항목 1");check(!FormInput.valid(s),"duplicate choice");
        check(!GuiVariables.key("Bad")&&GuiVariables.sanitize(Map.of("bad key","v")).isEmpty(),"key");
        System.out.println("GuiVariablesTest PASS");
    }
}
