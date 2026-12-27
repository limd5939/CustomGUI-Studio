package dev.customgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.ItemStack;

/** Client-only live projections of the viewing player's existing state. */
final class PlayerElements {
    static boolean is(Studio.Element e) {
        return e != null && is(e.type);
    }

    static boolean is(String type) {
        return "inventory".equals(type) || "player_model".equals(type);
    }

    static void defaults(Studio.Element e) {
        e.value = "";
        e.layerName = "inventory".equals(e.type) ? "내 인벤토리" : "플레이어 3D 모델";
        e.w = "inventory".equals(e.type) ? 180 : 80;
        e.h = "inventory".equals(e.type) ? 60 : 110;
        e.transparent = "player_model".equals(e.type);
        e.surfaceRadius = 3;
    }

    static void copySettings(Studio.Element from, Studio.Element to) {
        to.inventoryMode = from.inventoryMode;
        to.inventoryIndex = from.inventoryIndex;
        to.inventoryColumns = from.inventoryColumns;
        to.inventoryGap = from.inventoryGap;
        to.inventoryCount = from.inventoryCount;
        to.inventoryTooltip = from.inventoryTooltip;
        to.modelFollowMouse = from.modelFollowMouse;
        to.modelYaw = from.modelYaw;
        to.modelPitch = from.modelPitch;
        to.modelScale = from.modelScale;
        to.inventoryHotbarClick = from.inventoryHotbarClick;
        to.inventorySelectedOutline = from.inventorySelectedOutline;
        to.inventoryCompactTip = from.inventoryCompactTip;
        to.modelFollowInside = from.modelFollowInside;
        to.modelOffsetX = from.modelOffsetX;
        to.modelOffsetY = from.modelOffsetY;
        to.modelSensitivity = from.modelSensitivity;
    }

    /** Returns the hovered stack only for tooltip rendering, never changes its contents. */
    static ItemStack inventory(GuiGraphics g, Studio.Element e, int x, int y, double mx, double my, boolean hoverAllowed) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return ItemStack.EMPTY;
        String mode = PlayerInventoryLayout.mode(e.inventoryMode);
        int count = PlayerInventoryLayout.count(mode);
        var grid = PlayerInventoryLayout.grid(x, y, e.w, e.h, count, e.inventoryColumns, e.inventoryGap);
        if (grid.size() < 2) return ItemStack.EMPTY;
        ItemStack hovered = ItemStack.EMPTY;
        for (int i = 0; i < count; i++) {
            int cx = grid.cellX(i), cy = grid.cellY(i), size = grid.size();
            boolean hover = hoverAllowed && grid.hit(i, mx, my);
            SurfaceRenderer.draw(g, e, cx, cy, size, size, hover, false, false);
            int slot = PlayerInventoryLayout.slot(mode, i, e.inventoryIndex);
            if (e.inventorySelectedOutline && slot < 9 && slot == mc.player.getInventory().selected)
                g.renderOutline(cx, cy, size, size, EditorTheme.ACCENT);
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (stack.isEmpty()) continue;
            if (hover && e.inventoryTooltip) hovered = stack;
            int pad = Math.min(3, size / 5);
            int icon = Math.max(1, size - pad * 2);
            g.pose().pushPose();
            try {
                g.pose().translate(cx + pad, cy + pad, 0);
                g.pose().scale(icon / 16f, icon / 16f, 1);
                g.renderItem(stack, 0, 0);
                if (e.inventoryCount)
                    g.renderItemDecorations(mc.font, stack, 0, 0);
            } finally {
                g.pose().popPose();
            }
        }
        return hovered;
    }

    private static final DesignData.Tip COMPACT_TIP = new DesignData.Tip();

    static void tooltip(GuiGraphics g, Font font, ItemStack stack, Studio.Element e,
                        int mx, int my, int width, int height) {
        if (e == null || !e.inventoryCompactTip) {
            g.renderTooltip(font, stack, mx, my);
            return;
        }
        // Compact presentation is intentionally an alternative to the full vanilla tooltip.
        String name = stack.getHoverName().getString().replace('\n', ' ');
        String info = name + "\n수량: " + stack.getCount();
        TooltipRenderer.paint(g, font, COMPACT_TIP, info, mx + 12, my + 14, width, height);
    }

    static void model(GuiGraphics g, Studio.Element e, int x, int y, double mx, double my, boolean hoverAllowed) {
        var player = Minecraft.getInstance().player;
        if (player == null || e.w < 4 || e.h < 4) return;
        SurfaceRenderer.draw(g, e, x, y, e.w, e.h, false, false, false);
        int cx = x + e.w / 2 + Math.round(e.w * PlayerInventoryLayout.clamp(e.modelOffsetX, -100, 100) / 100f);
        int cy = y + e.h - 3 + Math.round(e.h * PlayerInventoryLayout.clamp(e.modelOffsetY, -100, 100) / 100f);
        int size = PlayerInventoryLayout.clamp((int)(Math.min(e.w / 1.25, e.h / 2.2)
            * PlayerInventoryLayout.clamp(e.modelScale, 25, 200) / 100.0), 1, 256);
        float dx = PlayerInventoryLayout.clamp(e.modelYaw, -180, 180);
        float dy = PlayerInventoryLayout.clamp(e.modelPitch, -90, 90);
        if (e.modelFollowMouse && hoverAllowed
            && (!e.modelFollowInside || (mx >= x && mx < x + e.w && my >= y && my < y + e.h))) {
            double sensitivity = PlayerInventoryLayout.clamp(e.modelSensitivity, 0, 200) / 100.0;
            dx += Math.max(-120, Math.min(120, (cx - mx) * sensitivity));
            dy += Math.max(-120, Math.min(120, (cy - e.h / 2.0 + 3 - my) * sensitivity));
        }
        // Convert the requested look offsets into vanilla's mouse-follow input.
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx, cy, size, dx, dy, player);
    }
}
