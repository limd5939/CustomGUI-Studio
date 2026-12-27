package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The editor may show an explicit loading screen; player runtime never uses it. */
final class MediaLoading extends Screen {
    final GuiPreparation preparation;

    MediaLoading(String name, boolean playerView, java.nio.file.Path payload) {
        super(Component.literal("GUI 준비 중"));
        preparation = new GuiPreparation(name, playerView, payload);
    }

    @Override
    public void tick() {
        if (preparation.advance() && minecraft.screen == this)
            minecraft.setScreen(new Studio.Editor(preparation.name, preparation.layout, preparation.playerView));
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float dt) {
        renderBackground(g);
        g.drawCenteredString(font, font.plainSubstrByWidth(preparation.status, Math.max(1, width - 20)), width / 2, height / 2, 0xffffff);
        g.drawCenteredString(font, "ESC: 취소", width / 2, height / 2 + 18, 0xaaaaaa);
        super.render(g, x, y, dt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
