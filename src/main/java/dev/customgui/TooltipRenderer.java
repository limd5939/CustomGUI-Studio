package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import static dev.customgui.Studio.*;
import static dev.customgui.SurfaceStyle.*;

final class TooltipRenderer {
    static String content(Editor owner, Element e, DesignData.Tip t) {
        String text = Objects.toString(t.text, "");
        if (text.isBlank()) {
            if (QuestSlots.is(e))
                return e.questTitle + "\n" + e.questDetail + "\n보상: " + e.questReward + "\n" + e.questStatus;
            if ("slot".equals(e.type)) {
                try {
                    return stack(e).getHoverName().getString() + "\n" + e.layerName;
                } catch (Exception ignored) {}
            }
            return e.value == null ? "" : e.value;
        }
        var snapshot = owner.l.dynamicSnapshots == null ? null : owner.l.dynamicSnapshots.get(e.dynamicContainer);
        if (snapshot != null) {
            int n = 0;
            for (var r : snapshot.rows()) {
                n++;
                if (Objects.equals(r.id(), e.dynamicRowId)) {
                    text = BindingData.bind(text, r, n);
                    break;
                }
            }
        }
        long[] stock = owner.stockCache.get(owner.l.elements.indexOf(e));
        String remaining = e.personalLimit <= 0 && e.globalLimit <= 0 ? "무제한" : stock == null ? "조회 중" : Long.toString(Math.min(e.personalLimit > 0 ? stock[0] : Long.MAX_VALUE,
            e.globalLimit > 0 ? stock[1] : Long.MAX_VALUE));
        return text.replace("%stock%", remaining).replace("%name%", Objects.toString(e.layerName, "")).replace("%value%",
            Objects.toString(e.value, "")).replace("%quest_title%", Objects.toString(e.questTitle, "")).replace("%quest_detail%",
            Objects.toString(e.questDetail, "")).replace("%quest_reward%", Objects.toString(e.questReward, "")).replace("%quest_status%",
            Objects.toString(e.questStatus, "")).replace("%buy_price%", Long.toString(e.buyPrice)).replace("%sell_price%",
            Long.toString(e.sellPrice)).replace("%balance%", owner.balanceText());
    }

    static void draw(Editor owner, GuiGraphics g, Element e, int mx, int my, int ex, int ey, long since) {
        DesignData.Tip t = e.tooltipDesign;
        if (!t.enabled || System.nanoTime() - since < limit(t.delay, 0, 3000) * 1_000_000L)
            return;
        String v = content(owner, e, t);
        if (v.isBlank())
            return;
        int x = "element".equals(t.position) ? ex : mx, y = "element".equals(t.position) ? ey : my;
        if ("fixed".equals(t.position)) {
            x = 0;
            y = 0;
        }
        paint(g, net.minecraft.client.Minecraft.getInstance().font, t, v, x + limit(t.offsetX, - 4096, 4096), y + limit(t.offsetY,
            - 4096, 4096), owner.width, owner.height);
    }

    static void paint(GuiGraphics g, Font font, DesignData.Tip t, String text, int x, int y, int sw, int sh) {
        if (sw < 16 || sh < 16)
            return;
        float scale = limit(t.scale, 50, 200) / 100f;
        int padding = limit(t.padding, 2, 16), max = Math.max(1, (int)(Math.min(320, sw - 4) / scale) - 2 * padding);
        var lines = new ArrayList<String>();
        for (String line : text.substring(0, Math.min(text.length(), 1024)).replace("\\n", "\n").split("\n", 12)) {
            if (lines.size() >= 8)
                break;
            if (!line.isBlank())
                lines.add(font.plainSubstrByWidth(line, max));
        }
        int maxLines = Math.max(1, ((int)((sh - 4) / scale) - 2 * padding) / 12);
        if (lines.size() > maxLines)
            lines = new ArrayList<>(lines.subList(0, maxLines));
        if (lines.isEmpty())
            return;
        int wide = 1;
        for (String line : lines)
            wide = Math.max(wide, font.width(line));
        int w = wide + padding * 2, h = lines.size() * 12 + padding * 2;
        int dw = (int) Math.ceil(w * scale), dh = (int) Math.ceil(h * scale);
        x = Math.max(2, Math.min(sw - dw - 2, x));
        y = Math.max(2, Math.min(sh - dh - 2, y));
        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 350);
            g.pose().scale(scale, scale, 1);
            DesignRenderer.box(g, 0, 0, w, h, t.radius, t.opacity, t.stroke, t.shadow, t.color, t.border, "", t.image);
            Style style = Style.EMPTY;
            ResourceLocation f = ResourceLocation.tryParse(Objects.toString(t.font, "default"));
            if (f != null && !"default".equals(t.font))
                style = style.withFont(f);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                int xx = "center".equals(t.align) ? (w - font.width(line)) / 2 : padding;
                g.drawString(font, Component.literal(line).setStyle(style), xx, padding + i * 12, 0xff000000 | rgb(i == 0 ? t.titleColor : t.textColor,
                    0xffffff), false);
            }
        } finally {
            g.pose().popPose();
        }
    }
}
