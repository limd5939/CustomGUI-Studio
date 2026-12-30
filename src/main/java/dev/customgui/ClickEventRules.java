package dev.customgui;

import java.util.List;

/** Shared validation for authored click sequences. No Minecraft dependency. */
final class ClickEventRules {
    static boolean target(String kind){return kind!=null&&List.of("show","hide","enable","disable","play","pause","stop").contains(kind);}
    static long due(long now,int seconds){return now+Math.max(0,Math.min(3600,seconds))*1_000_000_000L;}
    static boolean valid(String kind,String v,int delay,int pages){
        if(kind==null||v==null||delay<0||delay>3600||v.length()>512||v.contains("\n")||v.contains("\r"))return false;
        return switch(kind){
            case "set_var" -> GuiVariables.assignment(v)!=null;
            case "add_var" -> GuiVariables.assignment(v)!=null&&VisibilityRules.number(GuiVariables.assignment(v).value())!=null;
            case "if_var" -> GuiVariables.branch(v)!=null;
            case "skip" -> GuiVariables.skip(v)>0;
            case "close" -> true;
            case "page" -> {try{int n=Integer.parseInt(v);yield n>=1&&n<=pages;}catch(NumberFormatException ex){yield false;}}
            case "open" -> v.matches("[\\p{L}\\p{N}_-]{1,64}");
            case "player" -> !v.isBlank()&&v.length()<=256&&!v.startsWith("trade:");
            case "sound" -> v.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
            case "show","hide","enable","disable","play","pause","stop","chat","title" -> !v.isBlank();
            default -> false;
        };
    }
}
