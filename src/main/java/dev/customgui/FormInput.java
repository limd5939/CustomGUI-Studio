package dev.customgui;

import java.util.*;

/** Input controls reuse the existing button renderer. No network actions or command substitution. */
final class FormInput {
    static final List<String> TYPES=List.of("text","check","select");
    static final List<String> LABELS=List.of("텍스트 입력","체크박스","선택 목록");
    static final int MAX_CHOICES=16;
    static class Spec {
        String type="text",key="";
        int maxLength=64;
        ArrayList<String> choices=new ArrayList<>(List.of("항목 1","항목 2"));
        Spec copy(){var s=new Spec();s.type=type;s.key=key;s.maxLength=maxLength;s.choices=choices==null?new ArrayList<>():new ArrayList<>(choices);return s;}
    }
    static boolean valid(Spec s){
        if(s==null||s.type==null||!TYPES.contains(s.type)||!GuiVariables.key(s.key)||s.maxLength<1||s.maxLength>GuiVariables.LENGTH)return false;
        if(!"select".equals(s.type))return true;
        return s.choices!=null&&!s.choices.isEmpty()&&s.choices.size()<=MAX_CHOICES&&
            s.choices.stream().allMatch(v->GuiVariables.value(v)&&!v.isBlank()&&!v.contains("|"))&&new HashSet<>(s.choices).size()==s.choices.size();
    }
    static boolean accepts(Spec s,String value){
        if(!valid(s)||!GuiVariables.value(value))return false;
        return switch(s.type){case "check"->"true".equals(value)||"false".equals(value);case "select"->s.choices.contains(value);default->value.length()<=s.maxLength;};
    }
    static String label(Spec s,String label,String current){
        if(!valid(s))return label+" [설정 확인]";
        if(current==null)return label+" [변수 없음]";
        return switch(s.type){
            case "check"->("true".equals(current)?"[✓] ":"[ ] ")+label;
            case "select"->label+": "+current+" ▾";
            default->label+": "+(current.isEmpty()?"입력...":current);
        };
    }
}
