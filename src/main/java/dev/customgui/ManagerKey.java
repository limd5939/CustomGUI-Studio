package dev.customgui;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = "customgui", value = Dist.CLIENT)
public final class ManagerKey {
    private static boolean held;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END)
            return;
        var mc = Minecraft.getInstance();
        long w = mc.getWindow().getWindow();
        boolean down = Studio.prefs.managerKey != 0 && (GLFW.glfwGetKey(w, 341) == 1 || GLFW.glfwGetKey(w, 345) == 1) && GLFW.glfwGetKey(w,
            340) == 1 && GLFW.glfwGetKey(w, Studio.prefs.managerKey) == 1;
        boolean fire = down && !held;
        held = down;
        if (fire && mc.screen == null && mc.player != null && mc.player.hasPermissions(2))
            ClientSync.manage();
    }
}
