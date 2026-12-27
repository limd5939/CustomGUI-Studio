package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import java.util.*;
import static dev.customgui.Studio.*;

final class NpcLinkPanel extends ScaledScreen {
    final Editor owner;
    String id = "", name = "", layout, status = "";

    NpcLinkPanel(Editor owner) {
        super(Component.literal("NPC / GUI 연결"));
        this.owner = owner;
        layout = owner.name;
    }

    int pw() {
        return Math.min(390, width - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int py() {
        return Math.max(2, (height - 202) / 2);
    }

    void btn(String s, int x, int y, int w, Runnable r) {
        addRenderableWidget(new StudioButton(s, x, y, w, 20, r));
    }

    boolean allowed() {
        return minecraft.player != null && minecraft.player.hasPermissions(2) && AddonClient.state().contains(QuestCatalog.SOURCE);
    }

    void nearby() {
        var p = minecraft.player;
        if (!allowed() || p == null)
            return;
        var items = p.level().getEntities(p, p.getBoundingBox().inflate(16), e -> e.isAlive() && (e.hasCustomName() || e instanceof Player) && !QuestNpcEditor.displayName(e).isBlank()).stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(p))).limit(64).toList();
        if (items.isEmpty()) {
            status = "근처 NPC 후보가 없습니다.";
            return;
        }
        minecraft.setScreen(new ChoiceMenu(this, "근처 NPC 선택", items.stream().map(e -> QuestNpcEditor.displayName(e) + " · " + e.getUUID().toString().substring(0,
            8)).toList(), - 1, i -> {
            Entity e = items.get(i);
            id = e.getUUID().toString();
            name = QuestNpcEditor.displayName(e);
        }));
    }

    void send(String action) {
        if (!allowed() || minecraft.player.connection == null)
            return;
        if (!action.equals("list") && (id.isBlank() || !QuestCatalog.npcUuid(id))) {
            status = "NPC UUID를 확인하세요.";
            return;
        }
        if (action.equals("bind") && !layout.matches("[\\p{L}\\p{N}_-]{1,64}")) {
            status = "GUI 이름을 확인하세요.";
            return;
        }
        minecraft.player.connection.sendCommand("cguinpc " + action + (action.equals("list") ? "" : " " + id) + (action.equals("bind") ? " " + layout : ""));
        status = "서버에 요청 전송 · 채팅 결과 확인";
    }

    void field(String title, String value, int x, int y, int w, int max, java.util.function.Consumer<String> change) {
        var f = new StudioField(font, x, y, w, 18, Component.literal(title));
        f.setMaxLength(max);
        f.setValue(value);
        f.setResponder(change);
        addRenderableWidget(f);
    }

    @Override
    protected void init() {
        setupUi();
        int x = px() + 9, y = py(), w = pw() - 18, half = (w - 4) / 2;
        btn("근처 NPC 선택", x, y + 25, w, this::nearby);
        field("대상 UUID", id, x, y + 59, w, 36, v -> id = v);
        field("열 GUI 이름", layout, x, y + 91, w, 64, v -> layout = v);
        btn("연결 등록", x, y + 117, half, () -> send("bind"));
        btn("연결 해제", x + half + 4, y + 117, half, () -> send("unbind"));
        btn("서버 연결 목록 (채팅)", x, y + 141, w, () -> send("list"));
        btn("돌아가기", x, y + 176, w, this::onClose);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        int x = px() + 9, y = py(), w = pw() - 18;
        panel(g, px(), y, pw(), 202);
        g.drawCenteredString(font, "NPC / GUI 연결", width / 2, y + 7, 0xffe2edf8);
        g.drawString(font, font.plainSubstrByWidth("대상 UUID " + name, w), x, y + 48, 0xffb5cbdc, false);
        g.drawString(font, "서버에 저장된 GUI 이름", x, y + 80, 0xffb5cbdc, false);
        g.drawString(font, font.plainSubstrByWidth(status.isBlank() ? "GUI 저장 후 등록 · UUID 기준" : status, w), x, y + 164,
            0xffb5d4ed, false);
        renderControls(g, mx, my, dt);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(owner);
    }
}
