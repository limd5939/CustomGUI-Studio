package dev.customgui;
import java.util.List;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Original monochrome editor icon atlas; texture reused by menu and layer rows. */
final class EditorIcons {
    private static final ResourceLocation ATLAS=new ResourceLocation("customgui","textures/gui/menu_icons.png");
    private static final List<String> NAMES=List.of("folder","folder_open","folder_add","folder_remove","next","prev","down","save","export","import","close","redo","paste","align","scroll","link","zoom","focus","panel","canvas","surface","tooltip","motion","timeline","transition","group_motion","notice","anchor","components","resize","monitor","dock","undock","keyboard","ruler","inventory","player","duplicate","element_add");
    static boolean draw(GuiGraphics g,String name,int x,int y,int size){
        int i=NAMES.indexOf(name);if(i<0)return false;
        // The editor's box/item passes can leave blending disabled. Never draw
        // anti-aliased glyphs with that inherited state.
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1f,1f,1f,1f);
        try {
            g.blit(ATLAS,x,y,size,size,(i%8)*32f,(i/8)*32f,32,32,256,160);
        } finally {
            g.flush();
            g.setColor(1f,1f,1f,1f);
            RenderSystem.disableBlend();
        }
        return true;
    }
}
