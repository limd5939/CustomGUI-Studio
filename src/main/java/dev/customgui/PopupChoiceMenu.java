package dev.customgui;

import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import org.lwjgl.glfw.GLFW;

/** Popup choice list. One active menu per screen; pointer and keyboard never fall through. */
final class PopupChoiceMenu {
    private final List<String> labels;
    private final IntConsumer chosen;
    private final int selected,x,y,w,rows;
    private int first,focus;
    static final int ROW=19;
    PopupChoiceMenu(List<String> choices,int selected,int ax,int ay,int aw,int ah,int sw,int sh,Font font,IntConsumer chosen){
        labels=List.copyOf(choices);this.chosen=chosen;this.selected=selected;
        focus=Math.max(0,Math.min(labels.size()-1,selected));
        rows=Math.min(labels.size(),Math.max(1,Math.min(9,(sh-12)/ROW)));
        int max=aw;
        for(String s:labels)max=Math.max(max,font.width(s)+28);
        w=Math.min(Math.max(1,sw-8),Math.max(100,max));
        x=Math.max(4,Math.min(ax,sw-w-4));
        int h=rows*ROW+8;
        y=Math.max(4,Math.min(ay+ah+2+h<=sh-4?ay+ah+2:ay-h-2,sh-h-4));
        first=Math.max(0,Math.min(focus-rows/2,labels.size()-rows));
    }
    boolean inside(double mx,double my){return mx>=x&&mx<x+w&&my>=y&&my<y+rows*ROW+8;}
    int hit(double mx,double my){
        if(!inside(mx,my)||my<y+4||my>=y+4+rows*ROW)return -1;
        return first+(int)((my-y-4)/ROW);
    }
    void choose(int i){if(i>=0&&i<labels.size())chosen.accept(i);}
    void scroll(double delta){first=Math.max(0,Math.min(labels.size()-rows,first+(delta<0?1:-1)));focus=Math.max(first,Math.min(first+rows-1,focus));}
    void move(int d){focus=Math.max(0,Math.min(labels.size()-1,focus+d));if(focus<first)first=focus;if(focus>=first+rows)first=focus-rows+1;}
    int key(int key){
        if(key==GLFW.GLFW_KEY_ESCAPE)return -2;
        if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER)return focus;
        if(key==GLFW.GLFW_KEY_UP)move(-1);
        if(key==GLFW.GLFW_KEY_DOWN)move(1);
        if(key==GLFW.GLFW_KEY_HOME)move(-labels.size());
        if(key==GLFW.GLFW_KEY_END)move(labels.size());
        return -1;
    }
    void draw(GuiGraphics g,Font font,int mx,int my){
        Studio.panel(g,x,y,w,rows*ROW+8);
        int over=hit(mx,my);
        for(int i=0;i<rows;i++){
            int index=first+i,yy=y+4+i*ROW;
            if(index==selected||index==focus||index==over)EditorTheme.rounded(g,x+4,yy,w-8,ROW-1,4,index==over?0xff405b77:index==selected?0xff36517a:0xff303e4e);
            if(index==selected)g.drawString(font,"✓",x+10,yy+5,0xffabd3ff,false);
            String label=font.plainSubstrByWidth(labels.get(index),w-35);
            g.drawString(font,label,x+23,yy+5,0xffe4e8ef,false);
        }
        if(labels.size()>rows){
            int h=rows*ROW,thumb=Math.max(8,h*rows/labels.size()),pos=(h-thumb)*first/Math.max(1,labels.size()-rows);
            g.fill(x+w-4,y+4,x+w-2,y+4+h,0xff354352);
            g.fill(x+w-4,y+4+pos,x+w-2,y+4+pos+thumb,0xff9cb5d2);
        }
    }
}
