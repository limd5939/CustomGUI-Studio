package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import java.util.Comparator;
import java.util.List;
import static dev.customgui.Studio.*;

/** Draft-only NPC selector. The server alone records interactions. */
final class QuestNpcEditor extends ScaledScreen {
    final QuestEditor parent;
    String name, uuid, status = "";

    QuestNpcEditor(QuestEditor parent) {
        super(Component.literal("NPC 대상 설정"));
        this.parent = parent;
        name = parent.npcName;
        uuid = parent.npcUuid;
    }

    int pw() {
        return Math.min(390, width - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int py() {
        return Math.max(3, (height - 220) / 2);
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

    static String displayName(Entity e) {
        return QuestCatalog.npcName((e.getCustomName() != null ? e.getCustomName() : e.getName()).getString());
    }

    void nearby() {
        var p = minecraft.player;
        if (p == null || !parent.editable())
            return;
        var candidates = p.level().getEntities(p, p.getBoundingBox().inflate(16), e -> e.isAlive() && (e.hasCustomName() || e instanceof Player)
            && !displayName(e).isBlank()).stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(p))).limit(64).toList();
        if (candidates.isEmpty()) {
            status = "16블록 안에 이름이 있는 NPC 후보가 없습니다.";
            return;
        }
        minecraft.setScreen(new ChoiceMenu(this, "근처 NPC 후보", candidates.stream().map(e -> displayName(e) + " · " + e.getUUID().toString().substring(0,
            8)).toList(), - 1, i -> {
            Entity e = candidates.get(i);
            name = displayName(e);
            uuid = e.getUUID().toString();
            status = "개체 선택 · 이름만 비교하려면 UUID 지우기";
        }));
    }

    void applyTarget() {
        if (!parent.editable())
            return;
        String n = QuestCatalog.npcName(name), u = uuid.trim().toLowerCase(java.util.Locale.ROOT);
        if (n.isBlank() || !QuestCatalog.npcUuid(u)) {
            status = "NPC 이름 또는 UUID 형식을 확인하세요.";
            return;
        }
        parent.npcName = n;
        parent.npcUuid = u;
        parent.status = "NPC 대상 설정 · 퀘스트 적용 필요";
        minecraft.setScreen(parent);
    }

    @Override
    protected void init() {
        setupUi();
        int x = px() + 10, y = py(), w = pw() - 20, half = (w - 4) / 2;
        field("NPC 이름", name, x, y + 39, w, 80, v -> name = v);
        field("UUID (선택)", uuid, x, y + 73, w, 36, v -> uuid = v);
        btn("근처 NPC 선택", x, y + 100, half, this::nearby);
        btn("UUID 지우기", x + half + 4, y + 100, half, () -> {
            uuid = "";
            status = "같은 이름의 NPC 허용";
            rebuildWidgets();
        });
        btn("취소", x, y + 192, half, this::onClose);
        btn("NPC 적용", x + half + 4, y + 192, half, this::applyTarget);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float d) {
        renderBackground(g);
        int x = px() + 10, y = py(), w = pw() - 20;
        panel(g, px(), y, pw(), 220);
        g.drawCenteredString(font, "NPC 대상 설정", width / 2, y + 8, 0xffe2edf8);
        g.drawString(font, "NPC 이름 (표시 이름)", x, y + 27, 0xffb5cbdc, false);
        g.drawString(font, "개체 UUID (비우면 이름으로 확인)", x, y + 61, 0xffb5cbdc, false);
        g.drawString(font, font.plainSubstrByWidth("UUID 지정: 선택 개체만 · 일반 플레이어 제외", w), x, y + 133, 0xffa8b8c8, false);
        g.drawString(font, font.plainSubstrByWidth("NPC 우클릭 후 10분 안에 퀘스트 슬롯 선택", w), x, y + 147, 0xffa8b8c8, false);
        g.drawString(font, font.plainSubstrByWidth(status, w), x, y + 175, 0xffb5d4ed, false);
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
