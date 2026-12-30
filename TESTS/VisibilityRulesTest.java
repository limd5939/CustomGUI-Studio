package dev.customgui;
import java.util.Map;
public class VisibilityRulesTest {
    static void check(boolean b,String text){if(!b)throw new AssertionError(text);}
    static VisibilityRules.Rule rule(String type,String op,String key,String value){var r=new VisibilityRules.Rule();r.type=type;r.op=op;r.key=key;r.value=value;return r;}
    public static void main(String[] args){
        var c=new VisibilityRules.Context(false,true,false,true,40,"minecraft:diamond",Map.of("stock","12","status","ready"));
        var s=new VisibilityRules.Settings();
        check(VisibilityRules.allowed(null,c)&&VisibilityRules.allowed(s,null),"legacy");
        s.rules.add(rule("survival","eq","","true"));s.rules.add(rule("op","eq","","true"));
        check(!VisibilityRules.allowed(s,c),"AND");s.any=true;check(VisibilityRules.allowed(s,c),"OR");
        s.any=false;s.rules.set(1,rule("health","le","","40"));check(VisibilityRules.allowed(s,c),"health");
        s.rules.add(rule("api","ge","stock","10"));check(VisibilityRules.allowed(s,c),"API stock");
        s.rules.add(rule("api","eq","status","ready"));check(VisibilityRules.allowed(s,c),"API text");
        s.rules.add(rule("api","ne","missing","foo"));check(!VisibilityRules.allowed(s,c),"missing not equal false");
        s.rules.remove(4);s.rules.add(rule("held","eq","","minecraft:diamond"));check(VisibilityRules.allowed(s,c),"held");
        var copy=s.copy();copy.rules.get(0).value="false";check(VisibilityRules.allowed(s,c),"copy");
        check(!VisibilityRules.allowed(s,null),"missing player");
        s.any=true;s.rules.add(rule("api","wat","stock","10"));check(!VisibilityRules.allowed(s,c),"invalid fail closed");
        System.out.println("VisibilityRulesTest PASS");
    }
}
