package dev.customgui;

import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

// Temporary loading screen; resource preparation currently precedes Editor creation.
final class MediaLoading extends Screen {
    final String name;
    final boolean playerView;
    final CompletableFuture<Studio.Layout> work;
    Studio.Layout layout;
    final Set<String> assets = new LinkedHashSet<>();
    String status = "GUI 여는 중...";
    boolean failed;

    MediaLoading(String name, boolean playerView, java.nio.file.Path payload) {
        super(Component.literal("GUI 준비 중"));
        this.name = name;
        this.playerView = playerView;
        work = CompletableFuture.supplyAsync(() -> {
            try {
                return Studio.G.fromJson(Sync.unpack(Studio.ROOT, name, payload, false), Studio.Layout.class);
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, MediaCache.IO);
    }

    @Override
    public void tick() {
        if (failed)
            return;
        try {
            if (layout == null) {
                if (!work.isDone())
                    return;
                layout = work.join();
                if (playerView)
                    DynamicLayout.expand(layout, false, a -> Studio.G.fromJson(Studio.G.toJson(a), Studio.Element.class));
                else {
                    layout.dynamicToken = "";
                    if (layout.dynamicSnapshots != null)
                        layout.dynamicSnapshots.clear();
                }
                for (var a : layout.elements)
                    for (String f : Studio.refs(a))
                        if (!f.isBlank())
                            assets.add(f);
            }
            int ready = 0;
            for (String f : assets) {
                var e = MediaCache.get(f, false);
                if (e.error != null) {
                    if (playerView)
                        throw new IllegalStateException(f + ": " + e.error);
                    ready++;
                } else if (e.id != null || e.gif != null)
                    ready++;
            }
            status = "GUI 리소스 준비 중: " + ready + " / " + assets.size();
            if (ready == assets.size() && minecraft.screen == this)
                minecraft.setScreen(new Studio.Editor(name, layout, playerView));
        } catch (Exception e) {
            failed = true;
            status = "리소스 오류: " + (e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
        }
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float dt) {
        renderBackground(g);
        g.drawCenteredString(font, font.plainSubstrByWidth(status, Math.max(1, width - 20)), width / 2, height / 2, 0xffffff);
        g.drawCenteredString(font, "ESC: 취소", width / 2, height / 2 + 18, 0xaaaaaa);
        super.render(g, x, y, dt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
