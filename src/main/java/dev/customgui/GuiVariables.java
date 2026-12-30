package dev.customgui;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;

/** Authored defaults are persisted; the live bank belongs only to a single open GUI. */
final class GuiVariables {
    static final int MAX=64, LENGTH=128;
    static final Pattern KEY=Pattern.compile("[a-z][a-z0-9_]{0,31}");
    static final Pattern TOKEN=Pattern.compile("%var_([a-z][a-z0-9_]{0,31})%");
    static boolean key(String s){return s!=null&&KEY.matcher(s).matches();}
    static boolean value(String s){return s!=null&&s.length()<=LENGTH&&s.chars().noneMatch(Character::isISOControl);}
    static LinkedHashMap<String,String> sanitize(Map<String,String> data){
        var out=new LinkedHashMap<String,String>();
        if(data!=null)for(var e:data.entrySet()){
            if(out.size()>=MAX)break;
            if(key(e.getKey())&&value(e.getValue()))out.put(e.getKey(),e.getValue());
        }
        return out;
    }
    static Set<String> persistent(Collection<String> keys,Map<String,String> defaults){
        var valid=sanitize(defaults);var out=new LinkedHashSet<String>();if(keys!=null)for(String k:keys)if(key(k)&&valid.containsKey(k)&&out.size()<MAX)out.add(k);return out;
    }
    static String nextKey(Map<String,String> data){
        for(int i=1;i<=MAX;i++){String k="input_"+i;if(!data.containsKey(k))return k;}
        return "";
    }
    static String expand(String text,Map<String,String> values){
        if(text==null)return "";
        var m=TOKEN.matcher(text);
        if(!m.find())return text;
        var b=new StringBuffer();
        do{
            String v=values==null?null:values.get(m.group(1));
            m.appendReplacement(b,Matcher.quoteReplacement(v==null?"":v));
            if(b.length()>512)return b.substring(0,512);
        }while(m.find());
        m.appendTail(b);return b.length()>512?b.substring(0,512):b.toString();
    }
    static Set<String> references(String text){
        var out=new LinkedHashSet<String>();
        if(text!=null){var m=TOKEN.matcher(text);while(m.find())out.add(m.group(1));}
        return out;
    }
    static boolean compare(String actual,String op,String expected){
        if(actual==null||expected==null||op==null)return false;
        if("eq".equals(op))return actual.equals(expected);
        if("ne".equals(op))return !actual.equals(expected);
        BigDecimal a=VisibilityRules.number(actual),b=VisibilityRules.number(expected);
        if(a==null||b==null)return false;
        return switch(op){case "ge"->a.compareTo(b)>=0;case "le"->a.compareTo(b)<=0;default->false;};
    }
    record Assignment(String key,String value){}
    record Branch(String key,String op,String expected,int skip){}
    static Assignment assignment(String text){
        if(text==null)return null;int at=text.indexOf('=');
        if(at<=0)return null;String k=text.substring(0,at).trim(),v=text.substring(at+1);
        return key(k)&&value(v)?new Assignment(k,v):null;
    }
    static int skip(String s){
        if(s==null||!s.matches("[0-9]{1,2}"))return -1;
        int n=Integer.parseInt(s);return n>=1&&n<=31?n:-1;
    }
    static Branch branch(String text){
        if(text==null)return null;String[] f=text.split("\\|",-1);if(f.length!=4)return null;
        String k=f[0].trim(),op=f[1].trim(),v=f[2];int n=skip(f[3].trim());
        return key(k)&&VisibilityRules.OPS.contains(op)&&value(v)&&n>0&&
            (!(op.equals("ge")||op.equals("le"))||VisibilityRules.number(v)!=null)?new Branch(k,op,v,n):null;
    }
    static final class Bank {
        private final LinkedHashMap<String,String> values;
        Bank(Map<String,String> defaults){values=sanitize(defaults);}
        Map<String,String> values(){return Collections.unmodifiableMap(values);}
        String get(String k){return values.get(k);}
        boolean set(String k,String v){if(!values.containsKey(k)||!value(v))return false;values.put(k,v);return true;}
        boolean add(String k,String delta){
            var a=VisibilityRules.number(get(k));var b=VisibilityRules.number(delta);
            if(a==null||b==null)return false;
            String result=a.add(b).stripTrailingZeros().toPlainString();
            return VisibilityRules.number(result)!=null&&set(k,result);
        }
        boolean matches(Branch b){return b!=null&&compare(get(b.key),b.op,b.expected);}
    }
}
