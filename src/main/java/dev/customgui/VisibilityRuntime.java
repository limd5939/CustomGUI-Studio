package dev.customgui;

import java.util.*;
import net.minecraft.client.Minecraft;
import static dev.customgui.Studio.*;

final class VisibilityRuntime {
    static void refresh(Layout l,Map<String,String> variables){
        var p=Minecraft.getInstance().player;
        var gm=Minecraft.getInstance().gameMode;
        for(var a:l.elements){
            if(a.visibility==null||!a.visibility.active()){a.conditionHidden=false;continue;}
            var c=p==null?null:new VisibilityRules.Context(p.hasPermissions(2),
                gm!=null&&gm.getPlayerMode()==net.minecraft.world.level.GameType.SURVIVAL,
                p.isCreative(),p.isShiftKeyDown(),100.0*p.getHealth()/Math.max(1,p.getMaxHealth()),
                p.getMainHandItem().isEmpty()?"":net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString(),a.conditionRow,variables);
            a.conditionHidden=!VisibilityRules.allowed(a.visibility,c);
        }
    }
    static boolean hidden(Element a){return a.runtimeHidden||a.conditionHidden;}
}
