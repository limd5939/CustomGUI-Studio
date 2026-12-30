package dev.customgui;
import java.util.*;

/** A preset contains only validated display colors and shape/typography values. */
record StylePalette(String name,String background,String border,String text,int radius,int opacity,int scale,boolean bold) {
    static final List<StylePalette> BUILTINS=List.of(
        new StylePalette("슬레이트","273341","556D84","E6EFF9",5,100,100,false),
        new StylePalette("오션","163247","4D99BA","E0F4FF",6,100,100,false),
        new StylePalette("포레스트","203A32","608D78","E4EEDC",6,100,100,false),
        new StylePalette("샌드","4D3A2A","C29A58","FFE5B6",5,100,100,false),
        new StylePalette("바이올렛","382A49","946AB0","F2E3FF",8,100,100,false),
        new StylePalette("모노","292C32","80858D","F4F5F7",2,100,100,true));
    static boolean hex(String s){return s!=null&&s.matches("[0-9A-Fa-f]{6}");}
    static boolean validName(String s){return s!=null&&!s.isBlank()&&s.length()<=32&&!s.contains("|")&&s.chars().noneMatch(Character::isISOControl);}
    boolean valid(){return validName(name)&&hex(background)&&hex(border)&&hex(text)&&radius>=0&&radius<=16&&opacity>=0&&opacity<=100&&scale>=10&&scale<=800;}
    String encode(){return String.join("|",name,background,border,text,Integer.toString(radius),Integer.toString(opacity),Integer.toString(scale),Boolean.toString(bold));}
    static StylePalette decode(String raw){
        if(raw==null||raw.length()>128)return null;
        try{
            String[] s=raw.split("\\|",-1);if(s.length!=8||!List.of("true","false").contains(s[7]))return null;
            var p=new StylePalette(s[0],s[1],s[2],s[3],Integer.parseInt(s[4]),Integer.parseInt(s[5]),Integer.parseInt(s[6]),Boolean.parseBoolean(s[7]));
            return p.valid()?p:null;
        }catch(RuntimeException e){return null;}
    }
}
