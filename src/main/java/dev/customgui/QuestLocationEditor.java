package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Draft-only target editor, no packet nor player teleport. */
final class QuestLocationEditor extends ScaledScreen {
    final QuestEditor parent;
    String dimension, x, y, z, radius, status = "";

    QuestLocationEditor(QuestEditor parent) {
        super(Component.literal("퀘스트 목표 위치"));
        this.parent = parent;
        dimension = parent.dimension;
        x = "" + parent.tx;
        y = "" + parent.ty;
        z = "" + parent.tz;
        radius = "" + parent.radius;
    }

    int pw() {
        return Math.min(340, width - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int py() {
        return (height - 213) / 2;
    }

    void btn(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(new StudioButton(label, x, y, w, 20, action));
    }

    void field(String label, String value, int x, int y, int w, int max, java.util.function.Consumer<String> change) {
        EditBox f = new StudioField(font, x, y, w, 18, Component.literal(label));
        f.setMaxLength(max);
        f.setValue(value);
        f.setResponder(change);
        addRenderableWidget(f);
    }

    void capture() {
        if (minecraft.player == null)
            return;
        var p = minecraft.player;
        var pos = p.blockPosition();
        dimension = p.level().dimension().location().toString();
        x = "" + pos.getX();
        y = "" + pos.getY();
        z = "" + pos.getZ();
        status = "현재 위치를 입력했습니다.";
        rebuildWidgets();
    }

    void applyTarget() {
        if (!parent.editable())
            return;
        try {
            int nx = Integer.parseInt(x.trim()), ny = Integer.parseInt(y.trim()), nz = Integer.parseInt(z.trim()), r = Integer.parseInt(radius.trim());
            String dim = dimension.trim();
            if (!QuestCatalog.target(dim, nx, ny, nz, r)) {
                status = "차원, 좌표, 반경 1~64 확인";
                return;
            }
            parent.dimension = dim;
            parent.tx = nx;
            parent.ty = ny;
            parent.tz = nz;
            parent.radius = r;
            parent.status = "목표 위치 설정 · 퀘스트 적용 필요";
            minecraft.setScreen(parent);
        } catch (NumberFormatException ex) {
            status = "좌표와 반경을 정수로 입력하세요.";
        }
    }

    @Override
    protected void init() {
        setupUi();
        int a = px() + 10, b = py(), w = pw() - 20, third = (w - 8) / 3, half = (w - 4) / 2;
        field("차원", dimension, a, b + 42, w, 193, v -> dimension = v);
        field("X", x, a, b + 76, third, 10, v -> x = v);
        field("Y", y, a + third + 4, b + 76, third, 10, v -> y = v);
        field("Z", z, a + 2 * (third + 4), b + 76, third, 10, v -> z = v);
        field("완료 반경", radius, a, b + 110, half, 2, v -> radius = v);
        btn("현재 위치 가져오기", a + half + 4, b + 109, half, this::capture);
        btn("취소", a, b + 183, half, this::onClose);
        btn("좌표 적용", a + half + 4, b + 183, half, this::applyTarget);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float d) {
        renderBackground(g);
        int a = px() + 10, b = py(), w = pw() - 20, third = (w - 8) / 3;
        panel(g, px(), b, pw(), 213);
        g.drawCenteredString(font, "퀘스트 목표 위치", width / 2, b + 9, 0xffe2edf8);
        g.drawString(font, "차원 ID", a, b + 30, 0xffb5cbdc, false);
        g.drawString(font, "X", a, b + 64, 0xffb5cbdc, false);
        g.drawString(font, "Y", a + third + 4, b + 64, 0xffb5cbdc, false);
        g.drawString(font, "Z", a + 2 * (third + 4), b + 64, 0xffb5cbdc, false);
        g.drawString(font, "완료 반경 (1~64 블록)", a, b + 98, 0xffb5cbdc, false);
        g.drawString(font, font.plainSubstrByWidth("목표 반경 안에서 퀘스트 카드를 클릭하면 완료", w), a, b + 142, 0xffa8b8c8, false);
        g.drawString(font, font.plainSubstrByWidth(status, w), a, b + 161, 0xffb5d4ed, false);
        renderControls(g, mx, my, d);
    }

    @Override
    public void tick() {
        super.tick();
        AddonClient.poll();
        if (!parent.editable())
            minecraft.setScreen(parent);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
