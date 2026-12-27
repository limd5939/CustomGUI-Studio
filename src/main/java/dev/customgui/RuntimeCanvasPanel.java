package dev.customgui;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Per-GUI settings, committed together to preserve undo and existing save workflow. */
final class RuntimeCanvasPanel extends Studio.ScaledScreen {
    private final Studio.Editor owner;
    private final RuntimeCanvas.Settings draft;
    private final Map<String, EditBox> fields = new LinkedHashMap<>();
    private String status = "";

    RuntimeCanvasPanel(Studio.Editor owner) {
        super(Component.literal("사용자 캔버스 설정"));
        this.owner = owner;
        this.draft = (owner.l.runtimeCanvas == null ? new RuntimeCanvas.Settings() : owner.l.runtimeCanvas).sanitized();
    }

    int pw() { return Math.min(310, width - 16); }
    int px() { return (width - pw()) / 2; }
    int py() { return Math.max(4, (height - 250) / 2); }

    void btn(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(new StudioButton(text, x, y, w, 20, action));
    }

    void field(String text, int number, int x, int y, int w) {
        EditBox box = new StudioField(font, x, y, w, 18, Component.literal(text));
        box.setMaxLength(5);
        box.setValue(Integer.toString(number));
        fields.put(text, box);
        addRenderableWidget(box);
    }

    int number(String key, int min, int max) {
        int n = Integer.parseInt(fields.get(key).getValue());
        if (n < min || n > max) throw new IllegalArgumentException(key);
        return n;
    }

    boolean read() {
        try {
            int min = number("최소 %", 25, 400), max = number("최대 %", min, 400);
            int initial = number("초기 %", min, max);
            int limit = number("이동 한계", 0, 4096);
            int x = number("초기 X", -limit, limit), y = number("초기 Y", -limit, limit);
            draft.minZoom = min; draft.maxZoom = max; draft.initialZoom = initial;
            draft.panLimit = limit; draft.initialX = x; draft.initialY = y;
            return true;
        } catch (IllegalArgumentException e) {
            status = "배율 / 이동 범위를 확인하세요.";
            return false;
        }
    }

    String flag(boolean b) { return b ? "ON" : "OFF"; }

    void toggle(Runnable r) {
        if (!read()) return;
        r.run();
        rebuildWidgets();
    }

    @Override protected void init() {
        setupUi();
        fields.clear();
        int x = px() + 10, y = py(), w = pw() - 20, half = (w - 4) / 2;
        int third = (w - 8) / 3;
        btn("사용자 캔버스: " + flag(draft.enabled), x, y + 24, w, () -> toggle(() -> draft.enabled = !draft.enabled));
        btn("드래그 이동: " + flag(draft.pan), x, y + 48, half, () -> toggle(() -> draft.pan = !draft.pan));
        btn("휠 확대: " + flag(draft.zoom), x + half + 4, y + 48, half, () -> toggle(() -> draft.zoom = !draft.zoom));
        btn("빈 영역 드래그: " + flag(draft.blankDrag), x, y + 72, half, () -> toggle(() -> draft.blankDrag = !draft.blankDrag));
        btn("조작 버튼: " + flag(draft.controls), x + half + 4, y + 72, half, () -> toggle(() -> draft.controls = !draft.controls));
        field("최소 %", draft.minZoom, x, y + 111, third);
        field("최대 %", draft.maxZoom, x + third + 4, y + 111, third);
        field("초기 %", draft.initialZoom, x + 2 * (third + 4), y + 111, third);
        field("이동 한계", draft.panLimit, x, y + 144, third);
        field("초기 X", draft.initialX, x + third + 4, y + 144, third);
        field("초기 Y", draft.initialY, x + 2 * (third + 4), y + 144, third);
        btn("취소", x, y + 226, half, this::onClose);
        btn("적용", x + half + 4, y + 226, half, () -> {
            if (!read()) return;
            owner.checkpoint();
            owner.l.runtimeCanvas = draft.sanitized();
            onClose();
        });
    }

    @Override protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        int y = py();
        panel(g, px(), y, pw(), 250);
        g.drawCenteredString(font, "사용자 캔버스 설정", width / 2, y + 8, 0xffe4e8ef);
        for (var e : fields.entrySet())
            g.drawString(font, e.getKey(), e.getValue().getX(), e.getValue().getY() - 11, 0xffb8c5d4);
        g.drawString(font, "가운데 버튼 드래그 / 빈 영역 왼쪽 드래그", px() + 10, y + 174, 0xffaab8c8);
        g.drawString(font, "Ctrl+휠: 확대 · Home: 초기 위치", px() + 10, y + 187, 0xffaab8c8);
        g.drawString(font, status, px() + 10, y + 210, 0xffffba80);
        renderControls(g, mx, my, dt);
    }

    @Override public void onClose() { minecraft.setScreen(owner); }
}
