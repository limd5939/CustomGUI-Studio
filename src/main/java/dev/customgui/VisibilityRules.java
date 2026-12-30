package dev.customgui;

import java.util.*;
import java.math.BigDecimal;

/** Pure, bounded display rules; they never grant permissions or authorize transactions. */
final class VisibilityRules {
    static final int MAX = 8;
    static final List<String> TYPES = List.of("op","survival","creative","sneaking","health","held","api","var");
    static final List<String> LABELS = List.of("관리자(OP 2+)","서바이벌","크리에이티브","웅크리기","체력 (%)","주 손 아이템","API 행 데이터","GUI 변수");
    static final List<String> OPS = List.of("eq","ne","ge","le");
    static final List<String> OP_LABELS = List.of("같음","다름","이상","이하");
    static class Rule {
        String type="op", key="", op="eq", value="true";
        Rule copy(){var r=new Rule();r.type=type;r.key=key;r.op=op;r.value=value;return r;}
    }
    static class Settings {
        boolean any;
        ArrayList<Rule> rules=new ArrayList<>();
        Settings copy(){var s=new Settings();s.any=any;if(rules!=null)for(var r:rules)if(r!=null&&s.rules.size()<MAX)s.rules.add(r.copy());return s;}
        boolean active(){return rules!=null&&!rules.isEmpty();}
    }
    record Context(boolean op,boolean survival,boolean creative,boolean sneaking,double health,String held,Map<String,String> row,Map<String,String> variables){
        Context(boolean op,boolean survival,boolean creative,boolean sneaking,double health,String held,Map<String,String> row){this(op,survival,creative,sneaking,health,held,row,Map.of());}
    }
    static boolean valid(Rule r){
        if(r==null||r.type==null||!TYPES.contains(r.type)||r.op==null||!OPS.contains(r.op)||r.value==null||r.value.length()>128)return false;
        if("api".equals(r.type)) {
            if(r.key==null||!r.key.matches("[a-z0-9_]{1,32}"))return false;
        }else if("var".equals(r.type)){
            if(!GuiVariables.key(r.key)||!GuiVariables.value(r.value))return false;
        }else if("held".equals(r.type)){
            if(!r.value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")||!List.of("eq","ne").contains(r.op))return false;
        }else if("health".equals(r.type)){
            if(number(r.value)==null||number(r.value).compareTo(BigDecimal.ZERO)<0||number(r.value).compareTo(BigDecimal.valueOf(100))>0)return false;
        }else return List.of("true","false").contains(r.value)&&List.of("eq","ne").contains(r.op);
        return !List.of("ge","le").contains(r.op)||number(r.value)!=null;
    }
    static BigDecimal number(String v){
        if(v==null||!v.matches("-?[0-9]{1,18}(\\.[0-9]{1,8})?"))return null;
        try{return new BigDecimal(v);}catch(NumberFormatException e){return null;}
    }
    static boolean matches(Rule r,Context c){
        if(!valid(r)||c==null||"health".equals(r.type)&&!Double.isFinite(c.health))return false;
        String actual=switch(r.type){
            case "op" -> ""+c.op;case "survival" -> ""+c.survival;case "creative" -> ""+c.creative;
            case "sneaking" -> ""+c.sneaking;case "health" -> BigDecimal.valueOf(c.health).toPlainString();
            case "var" -> c.variables==null?null:c.variables.get(r.key);case "held" -> c.held;case "api" -> c.row==null?null:c.row.get(r.key);default -> null;
        };
        if(actual==null)return false; // missing API value never satisfies even not-equal
        if("health".equals(r.type)||List.of("ge","le").contains(r.op)){
            BigDecimal a="health".equals(r.type)?BigDecimal.valueOf(c.health):number(actual),b=number(r.value);
            if(a==null||b==null)return false;
            int cmp=a.compareTo(b);return switch(r.op){case "ge"->cmp>=0;case "le"->cmp<=0;case "ne"->cmp!=0;default->cmp==0;};
        }
        return "ne".equals(r.op)?!actual.equals(r.value):actual.equals(r.value);
    }
    static boolean allowed(Settings s,Context c){
        if(s==null||!s.active())return true;
        if(s.rules.size()>MAX)return false;
        for(var r:s.rules)if(!valid(r))return false;
        for(var r:s.rules)if(matches(r,c)==s.any)return s.any;
        return !s.any;
    }
}
