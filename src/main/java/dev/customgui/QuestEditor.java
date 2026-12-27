package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import static dev.customgui.Studio.*;

/** Direct editing of GUI-owned item delivery quests. */
final class QuestEditor extends ScaledScreen {
    final Editor owner;
    final Screen parent;
    final boolean placement;
    final Element linkedSlot;
    String id = "", title = "", item = "", qty = "1", reward = "", rewardQty = "1", status = "";
    QuestCatalog.Quest original;
    String kind = "delivery", dimension = "minecraft:overworld", npcName = "", npcUuid = "";
    int tx = 0, ty = 64, tz = 0, radius = 4;

    boolean location() {
        return "location".equals(kind);
    }

    boolean npc() {
        return "npc".equals(kind);
    }

    boolean delivery() {
        return "delivery".equals(kind);
    }

    String kindLabel() {
        return npc() ? "NPC 상호작용" : location() ? "좌표 도달" : "아이템 납품";
    }

    void chooseKind() {
        if (editable())
            minecraft.setScreen(new ChoiceMenu(this, "퀘스트 유형", List.of("아이템 납품", "좌표 도달", "NPC 상호작용"), npc() ? 2 : location() ? 1 : 0,
                i -> kind = List.of("delivery", "location", "npc").get(i)));
    }

    String targetLabel() {
        return dimension + " · " + tx + ", " + ty + ", " + tz + " · " + radius + "블록";
    }

    QuestEditor(Editor owner, Screen parent) {
        this(owner, parent, false, null);
    }

    QuestEditor(Editor owner, Screen parent, boolean placement, Element linkedSlot) {
        super(Component.literal("퀘스트 관리"));
        this.owner = owner;
        this.parent = parent;
        this.placement = placement;
        this.linkedSlot = linkedSlot;
        owner.apply();
        var list = quests();
        var q = linkedSlot == null ? (list.isEmpty() ? null : list.get(0)) : QuestSlots.find(owner.l, linkedSlot.questId);
        if (q == null)
            draft();
        else
            load(q);
        if (placement)
            status = "기존 퀘스트 선택 또는 새 퀘스트 등록 후 배치";
        if (linkedSlot != null && q == null)
            status = "연결 없음 · 퀘스트 선택 또는 새로 등록";
    }

    boolean slotMode() {
        return placement || linkedSlot != null;
    }

    boolean canPlace() {
        return placement ? owner.l.elements.size() < 500 : linkedSlot == null || owner.l.elements.contains(linkedSlot) && !linkedSlot.locked;
    }

    void finishSlot(QuestCatalog.Quest q, boolean checkpoint) {
        if (!editable() || !canPlace()) {
            status = "슬롯 여유 또는 잠금 상태 확인";
            return;
        }
        Element a = linkedSlot;
        if (placement)
            a = QuestSlots.create(owner.l, owner.currentPage, owner.cw(), owner.ch(), q, checkpoint ? owner::checkpoint : () -> {});
        else if (a != null) {
            if (checkpoint)
                owner.checkpoint();
            QuestSlots.bind(a, q);
        }
        if (a == null) {
            status = "슬롯 생성 실패";
            return;
        }
        owner.invalidateBindings();
        owner.select(a);
        owner.status = "퀘스트 슬롯 연결 · GUI 저장 필요";
        minecraft.setScreen(owner);
    }

    void placeSelected() {
        if (changed() || original == null) {
            status = "설정을 적용한 뒤 배치하세요.";
            return;
        }
        finishSlot(original, true);
    }

    List<QuestCatalog.Quest> quests() {
        return QuestCatalog.sanitize(owner.l.quests);
    }

    void load(QuestCatalog.Quest q) {
        original = q;
        id = q.id();
        title = q.title();
        kind = QuestCatalog.kind(q);
        item = delivery() ? q.itemId() : "minecraft:oak_log";
        qty = "" + q.quantity();
        reward = q.rewardId();
        rewardQty = "" + q.rewardQuantity();
        dimension = location() ? q.dimension() : "minecraft:overworld";
        tx = location() ? q.x() : 0;
        ty = location() ? q.y() : 64;
        tz = location() ? q.z() : 0;
        radius = location() ? q.radius() : 4;
        npcName = q.npcName() == null ? "" : q.npcName();
        npcUuid = q.npcUuid() == null ? "" : q.npcUuid();
    }

    void draft() {
        original = null;
        id = UUID.randomUUID().toString();
        title = "";
        item = "minecraft:oak_log";
        qty = "1";
        reward = "minecraft:emerald";
        rewardQty = "1";
        kind = "delivery";
        dimension = "minecraft:overworld";
        tx = 0;
        ty = 64;
        tz = 0;
        radius = 4;
        npcName = "";
        npcUuid = "";
    }

    boolean changed() {
        if (original == null)
            return !title.isBlank() || !item.equals("minecraft:oak_log") || !qty.equals("1") || !reward.equals("minecraft:emerald") || !rewardQty.equals("1")
                || !delivery();
        if (!kind.equals(QuestCatalog.kind(original)) || !title.equals(original.title()) || !reward.equals(original.rewardId()) || !rewardQty.equals("" + original.rewardQuantity()))
            return true;
        return npc() ? !npcName.equals(original.npcName()) || !npcUuid.equals(original.npcUuid()) : location() ? !dimension.equals(original.dimension())
            || tx != original.x() || ty != original.y() || tz != original.z() || radius != original.radius() : !item.equals(original.itemId()) || !qty.equals("" + original.quantity());
    }

    void openTarget() {
        if (editable())
            minecraft.setScreen(new QuestLocationEditor(this));
    }

    boolean editable() {
        return AddonClient.state().contains(QuestCatalog.SOURCE) && minecraft.player != null && minecraft.player.hasPermissions(2) && canPlace();
    }

    void choose() {
        if (changed()) {
            status = "먼저 적용 또는 되돌리기를 눌러 주세요.";
            return;
        }
        var list = quests();
        if (list.isEmpty()) {
            status = "등록된 퀘스트 없음";
            return;
        }
        minecraft.setScreen(new ChoiceMenu(this, "GUI 퀘스트", list.stream().map(q -> q.title() + " · " + (QuestCatalog.npc(q) ? "NPC 상호작용" : QuestCatalog.location(q) ? "좌표 도달" : q.quantity() + "개 납품")).toList(),
            list.indexOf(original), i -> {
            load(list.get(i));
            status = "퀘스트 선택";
        }));
    }

    void openPicker(boolean forReward) {
        if (!editable()) {
            status = "퀘스트 애드온 또는 권한 확인 필요";
            return;
        }
        minecraft.setScreen(new ItemPicker(this, forReward ? "보상 아이템 선택" : "납품 아이템 선택", forReward ? reward : item, QuestCatalog::item,
            this::editable, false, v -> selectItem(forReward, v.id(), v.name())));
    }

    void selectItem(boolean forReward, String key, String name) {
        if (!editable() || !QuestCatalog.item(key) || !exists(key))
            return;
        if (forReward)
            reward = key;
        else {
            item = key;
            if (title.isBlank())
                title = dev.customgui.api.DynamicListApi.clean(name + " 납품", 80);
        }
        status = (forReward ? "보상" : "납품") + ": " + name + " · 수량 유지";
    }

    String itemPreviewKey = "", rewardPreviewKey = "";
    ItemStack itemPreview = ItemStack.EMPTY, rewardPreview = ItemStack.EMPTY;

    void drawPickerIcons(GuiGraphics g, int x, int y) {
        if (!itemPreviewKey.equals(item)) {
            itemPreviewKey = item;
            itemPreview = ItemPicker.iconFor(item);
        }
        if (!rewardPreviewKey.equals(reward)) {
            rewardPreviewKey = reward;
            rewardPreview = ItemPicker.iconFor(reward);
        }
        if (delivery() && !itemPreview.isEmpty())
            g.renderItem(itemPreview, x, y);
        if (!rewardPreview.isEmpty())
            g.renderItem(rewardPreview, x, y + 34);
    }

    boolean exists(String key) {
        var rid = ResourceLocation.tryParse(key);
        return rid != null && BuiltInRegistries.ITEM.containsKey(rid);
    }

    void save() {
        if (!editable()) {
            status = "퀘스트 애드온 또는 권한 확인 필요";
            return;
        }
        try {
            var q = new QuestCatalog.Quest(id, dev.customgui.api.DynamicListApi.clean(title.trim(), 80), npc() ? "minecraft:name_tag" : location() ? "minecraft:compass" : item.trim().toLowerCase(Locale.ROOT),
                delivery() ? Integer.parseInt(qty.trim()) : 1, reward.trim().toLowerCase(Locale.ROOT), Integer.parseInt(rewardQty.trim()),
                kind, dimension, tx, ty, tz, radius, false, npc() ? QuestCatalog.npcName(npcName) : "", npc() ? npcUuid.trim().toLowerCase(Locale.ROOT) : "");
            if (!QuestCatalog.valid(q) || !exists(q.itemId()) || !exists(q.rewardId())) {
                status = "이름, 조건, 아이템 ID, 수량 1~64를 확인하세요.";
                return;
            }
            var list = new ArrayList<>(quests());
            int index = - 1;
            for (int i = 0; i < list.size(); i++)
                if (list.get(i).id().equals(id)) {
                    index = i;
                    break;
                }
            if (index < 0 && list.size() >= QuestCatalog.MAX_QUESTS) {
                status = "퀘스트 최대 100개";
                return;
            }
            owner.checkpoint();
            if (index < 0)
                list.add(q);
            else
                list.set(index, q);
            owner.l.quests = list;
            QuestSlots.update(owner.l, q);
            owner.invalidateBindings();
            load(q);
            if (slotMode()) {
                finishSlot(q, false);
                return;
            }
            status = "적용 완료 · GUI 저장 필요";
            rebuildWidgets();
        } catch (NumberFormatException e) {
            status = "수량은 1~64의 정수로 입력하세요.";
        }
    }

    void remove() {
        if (!editable() || original == null)
            return;
        var list = new ArrayList<>(quests());
        if (!list.removeIf(q -> q.id().equals(id)))
            return;
        owner.checkpoint();
        owner.l.quests = list;
        QuestSlots.unlink(owner.l, id);
        owner.invalidateBindings();
        if (list.isEmpty())
            draft();
        else
            load(list.get(0));
        status = "삭제 완료 · Ctrl+Z 가능";
        rebuildWidgets();
    }

    void examples() {
        if (!editable() || changed() || !quests().isEmpty()) {
            status = "비어 있는 목록에서만 예시 추가 가능";
            return;
        }
        owner.checkpoint();
        owner.l.quests = new ArrayList<>(QuestCatalog.examples());
        owner.invalidateBindings();
        load(owner.l.quests.get(0));
        status = "예시 3개 추가 · GUI 저장 필요";
        rebuildWidgets();
    }

    int pw() {
        return Math.min(440, width - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int py() {
        return Math.max(3, (height - 248) / 2);
    }

    void btn(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(new StudioButton(text, x, y, w, 20, action));
    }

    void field(String label, String value, int x, int y, int w, int max, Consumer<String> change) {
        EditBox f = new StudioField(font, x, y, w, 18, Component.literal(label));
        f.setMaxLength(max);
        f.setValue(value);
        f.setResponder(change);
        addRenderableWidget(f);
    }

    @Override
    protected void init() {
        setupUi();
        int x = px() + 8, y = py(), w = pw() - 16, third = (w - 8) / 3, iw = w - 136;
        btn((original == null ? "새 퀘스트" : font.plainSubstrByWidth(original.title(), w - 85)) + " ▾ (" + quests().size() + "/100)",
            x, y + 23, w, this::choose);
        field("퀘스트 이름", title, x, y + 57, w, 80, v -> title = v);
        btn("유형: " + kindLabel() + " ▾", x, y + 79, w, this::chooseKind);
        if (location())
            btn(font.plainSubstrByWidth("좌표 설정 · " + targetLabel(), w - 12), x, y + 115, w, this::openTarget);
        else if (npc())
            btn(font.plainSubstrByWidth("NPC 설정 · " + (npcName.isBlank() ? "미지정" : npcName), w - 12), x, y + 115, w, () -> {
                if (editable())
                    minecraft.setScreen(new QuestNpcEditor(this));
            });
        else {
            field("납품 아이템 ID", item, x, y + 116, iw, 100, v -> item = v);
            field("납품 수량", qty, x + iw + 4, y + 116, 42, 2, v -> qty = v);
            btn("   아이템 선택", x + w - 86, y + 115, 86, () -> openPicker(false));
        }
        field("보상 아이템 ID", reward, x, y + 150, iw, 100, v -> reward = v);
        field("보상 수량", rewardQty, x + iw + 4, y + 150, 42, 2, v -> rewardQty = v);
        btn("   아이템 선택", x + w - 86, y + 149, 86, () -> openPicker(true));
        btn(slotMode() ? (placement ? "적용 / 배치" : "적용 / 연결") : "적용", x, y + 174, third, this::save);
        btn("되돌리기", x + third + 4, y + 174, third, () -> {
            if (original == null)
                draft();
            else
                load(original);
            rebuildWidgets();
        });
        btn("삭제", x + 2 * (third + 4), y + 174, third, () -> {
            if (original != null)
                minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(ok -> {
                    minecraft.setScreen(this);
                    if (ok)
                        remove();
                }, Component.literal("퀘스트 삭제"), Component.literal("선택 퀘스트를 삭제할까요? 기존 완료 기록은 남습니다.")));
        });
        btn("+ 새 퀘스트", x, y + 198, third, () -> {
            if (changed()) {
                status = "먼저 적용하거나 되돌리세요.";
                return;
            }
            draft();
            status = "새 퀘스트 편집";
            rebuildWidgets();
        });
        if (slotMode())
            btn(placement ? "선택 퀘스트 배치" : "선택 퀘스트 연결", x + third + 4, y + 198, third, this::placeSelected);
        else
            btn("예시 3개 추가", x + third + 4, y + 198, third, this::examples);
        btn("돌아가기", x + 2 * (third + 4), y + 198, third, this::onClose);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float d) {
        renderBackground(g);
        int x = px() + 8, y = py(), w = pw() - 16, iw = w - 136;
        panel(g, px(), y, pw(), 248);
        g.drawCenteredString(font, "퀘스트 관리 · " + kindLabel(), width / 2, y + 8, 0xffe2edf8);
        g.drawString(font, "퀘스트 이름", x, y + 46, 0xffb5cbdc, false);
        g.drawString(font, npc() ? "상호작용 대상" : location() ? "목표 위치 / 완료 반경" : "납품 아이템 ID", x, y + 104, 0xffb5cbdc, false);
        if (delivery())
            g.drawString(font, "수량", x + iw + 4, y + 104, 0xffb5cbdc, false);
        g.drawString(font, "보상 아이템 ID", x, y + 139, 0xffb5cbdc, false);
        g.drawString(font, "수량", x + iw + 4, y + 139, 0xffb5cbdc, false);
        g.drawString(font, font.plainSubstrByWidth(status.isBlank() ? "적용 후 GUI 저장 · 플레이어당 1회" : status, w), x, y + 226,
            0xffb5d4ed, false);
        renderControls(g, mx, my, d);
        drawPickerIcons(g, x + w - 82, y + 117);
    }

    @Override
    public void tick() {
        super.tick();
        AddonClient.poll();
        if (!AddonClient.state().contains(QuestCatalog.SOURCE)) {
            owner.status = "퀘스트 애드온 연결 해제";
            owner.invalidateBindings();
            minecraft.setScreen(owner);
        }
    }

    @Override
    public void onClose() {
        if (changed()) {
            status = "미적용 내용이 있습니다. 적용 또는 되돌리기를 눌러 주세요.";
            return;
        }
        owner.invalidateBindings();
        minecraft.setScreen(parent);
    }
}
