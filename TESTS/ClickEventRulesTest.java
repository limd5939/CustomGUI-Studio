package dev.customgui;
public class ClickEventRulesTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args){
        check(ClickEventRules.valid("page","2",0,2),"valid page");
        check(!ClickEventRules.valid("page","0",0,2)&&!ClickEventRules.valid("page","3",0,2),"page bounds");
        check(ClickEventRules.valid("open","광물_거래소",1,2),"open");
        check(!ClickEventRules.valid("open","../test",1,2),"invalid open");
        check(!ClickEventRules.valid("console","op x",0,2),"console disabled");
        check(!ClickEventRules.valid("player","a\nb",0,2),"command line");
        check(!ClickEventRules.valid("player","",0,2),"empty");
        check(!ClickEventRules.valid("chat","hi",3601,2),"delay cap");
        check(ClickEventRules.target("hide")&&!ClickEventRules.target("chat"),"target remap");
        check(ClickEventRules.due(10,2)==2000000010L&&ClickEventRules.due(10,0)==10,"sequence time");
        System.out.println("ClickEventRulesTest PASS");
    }
}
