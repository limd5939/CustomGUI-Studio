package dev.customgui;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Shared confirmation dialog. Closing or Escape always follows the cancel path. */
class StudioConfirm extends Studio.ScaledScreen {
    private final Consumer<Boolean> result;
    private final Component message;
    private final String yes, no;
    private boolean finished;

    StudioConfirm(Consumer<Boolean> result, Component title, Component message) {
        this(result, title, message, "확인", "취소");
    }

    StudioConfirm(Consumer<Boolean> result, Component title, Component message, String yes, String no) {
        super(title);
        this.result = result;
        this.message = message;
        this.yes = yes;
        this.no = no;
    }

    static final int PANEL_WIDTH = 300, PADDING = 14;
    private int pw() { return Math.min(PANEL_WIDTH, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private int ph() { return Math.min(height - 16, Math.max(110, 83 + font.split(message, pw() - PADDING * 2).size() * 11)); }
    private int py() { return (height - ph()) / 2; }

    @Override protected void init() {
        setupUi();
        int x = px() + PADDING, y = py() + ph() - 34;
        int half = (pw() - PADDING * 2 - 6) / 2;
        addRenderableWidget(new Studio.StudioButton(no, x, y, half, 22, () -> finish(false)));
        var confirm = new Studio.StudioButton(yes, x + half + 6, y, half, 22, () -> finish(true));
        confirm.primaryAction = true;
        addRenderableWidget(confirm);
    }

    @Override protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        int x = px(), y = py(), w = pw();
        Studio.panel(g, x, y, w, ph());
        g.drawString(font, font.plainSubstrByWidth(title.getString(), w - PADDING * 2), x + PADDING, y + 15, EditorTheme.TEXT, false);
        g.fill(x + PADDING, y + 32, x + w - PADDING, y + 33, EditorTheme.BORDER);
        scaledScissor(g, x + PADDING, y + 40, x + w - PADDING, y + ph() - 38);
        try {
            g.drawWordWrap(font, message, x + PADDING, y + 41, w - PADDING * 2, 0xffb8c5d4);
        } finally {
            g.disableScissor();
        }
        renderControls(g, mx, my, dt);
    }

    private void finish(boolean accepted) {
        if (finished) return;
        finished = true;
        result.accept(accepted);
    }

    @Override public void onClose() { finish(false); }
}
