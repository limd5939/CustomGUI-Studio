package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static dev.customgui.Studio.*;

/** Focus stays inside the existing preview/runtime screen. The surface uses the normal element renderer. */
final class InlineInput {
    final Editor owner;final Element element;final FormInput.Spec spec;final EditBox field;
    Matrix4f screenToLocal;boolean painted;
    InlineInput(Editor ed,Element a){
        owner=ed;element=a;spec=a.inputControl.copy();
        field=new EditBox(net.minecraft.client.Minecraft.getInstance().font,0,0,Math.max(8,a.w-8),10,Component.literal(a.value));
        field.setBordered(false);field.setMaxLength(spec.maxLength);
        if("number".equals(spec.type))field.setFilter(v->v.matches("-?[0-9]{0,18}(\\.[0-9]{0,8})?"));
        String v=ed.variables.get(spec.key);if(v==null)v="";
        field.setValue(v.substring(0,Math.min(v.length(),spec.maxLength)));field.setFocused(true);field.moveCursorToEnd();
    }
    void draw(GuiGraphics g,int x,int y,int w,int h){
        painted=true;
        field.setX(x+4);field.setY(y+Math.max(0,(h-8)/2));field.setWidth(Math.max(1,w-8));
        screenToLocal=new Matrix4f(g.pose().last().pose()).invert();
        field.render(g,-10000,-10000,0);
    }
    boolean mouse(double x,double y,int b,double factor){
        if(!painted||screenToLocal==null||b!=0)return false;
        var v=screenToLocal.transformPosition(new Vector3f((float)(x*factor),(float)(y*factor),0));
        if(!field.isMouseOver(v.x,v.y))return false;
        field.mouseClicked(v.x,v.y,b);return true;
    }
    boolean commit(){
        String v=field.getValue();
        if(!FormInput.accepts(spec,v)||!owner.variables.set(spec.key,v)){owner.dynamicNotice("입력값 형식 또는 범위를 확인하세요");return false;}
        return true;
    }
}
