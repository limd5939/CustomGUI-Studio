package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Addon toolbar tools. Generic providers get direct list creation and binding, no repeated API setup. */
final class AddonTools extends ScaledScreen {
    final Editor owner;
    String id, source = "", status = "";

    AddonTools(Editor owner, String id) {
        super(Component.literal("애드온 도구"));
        this.owner = owner;
        this.id = id;
        chooseDefault();
    }

    static String label(String id) {
        return switch (id) {
            case AddonModules.SHOP -> "상점";
            case AddonModules.QUEST -> "퀘스트";
            default -> id;
        };
    }

    static String iconId(String id) {
        return switch (id) {
            case AddonModules.SHOP -> "slot";
            case AddonModules.QUEST -> "quest";
            default -> "addon";
        };
    }

    void chooseDefault() {
        var keys = AddonClient.sources(id);
        if (!keys.contains(source))
            source = keys.contains(QuestCatalog.SOURCE) ? QuestCatalog.SOURCE : keys.isEmpty() ? "" : keys.get(0);
    }

    boolean shop() {
        return AddonModules.SHOP.equals(id);
    }

    boolean quest() {
        return AddonModules.QUEST.equals(id) && AddonClient.state().contains(QuestCatalog.SOURCE);
    }

    boolean available() {
        return AddonClient.namespaces().contains(id);
    }

    int w() {
        return Math.min(width - 20, 300);
    }

    int x() {
        return (width - w()) / 2;
    }

    int y() {
        return Math.max(4, (height - 240) / 2);
    }

    void btn(String name, int row, Runnable action) {
        addRenderableWidget(new StudioButton(name, x() + 10, y() + 32 + row * 26, w() - 20, 22, action));
    }

    static void addProduct(Editor e) {
        if (!e.shopEnabled() || e.tradeRoot != null || e.l.elements.size() >= 500)
            return;
        e.apply();
        e.checkpoint();
        Element a = new Element();
        a.type = "slot";
        a.value = "minecraft:diamond";
        a.layerName = "상품";
        a.page = e.currentPage;
        a.buy = true;
        a.sell = false;
        a.builtinTrade = true;
        SurfaceStyle.newElement(a);
        a.layerName = "상품 슬롯";
        e.l.elements.add(a);
        e.select(a);
        var dialog = new Studio.Properties(e, a);
        dialog.tab = 3;
        net.minecraft.client.Minecraft.getInstance().setScreen(dialog);
    }

    static void addQuestSlot(Editor owner) {
        if (!AddonClient.state().contains(QuestCatalog.SOURCE) || owner.tradeRoot != null || owner.l.elements.size() >= 500) {
            owner.status = "퀘스트 애드온 또는 요소 여유 확인";
            return;
        }
        owner.apply();
        net.minecraft.client.Minecraft.getInstance().setScreen(new QuestEditor(owner, owner, true, null));
    }

    static void editQuestSlot(Editor owner, Element slot) {
        if (!QuestSlots.is(slot) || slot.locked || !owner.l.elements.contains(slot) || !AddonClient.state().contains(QuestCatalog.SOURCE)) {
            owner.status = "퀘스트 연결 또는 잠금 확인";
            return;
        }
        owner.apply();
        net.minecraft.client.Minecraft.getInstance().setScreen(new QuestEditor(owner, owner, false, slot));
    }

    static void createList(Editor owner, String key, String title) {
        if (!AddonClient.state().contains(key) || owner.tradeRoot != null) {
            owner.status = "연결 상태를 다시 확인하세요.";
            return;
        }
        if (owner.l.elements.size() > 495) {
            owner.status = "요소 여유 5개 필요";
            return;
        }
        owner.apply();
        Element view = DynamicLayout.createList(owner.l, owner.currentPage, owner.cw(), owner.ch(), key, title, owner::checkpoint);
        if (view == null) {
            owner.status = "목록 생성 실패";
            return;
        }
        owner.select(view);
        owner.invalidateBindings();
        owner.status = title + " 목록 생성 · 스크롤 및 카드 편집 가능";
        owner.refreshEditorWidgets();
    }

    void create() {
        String key = shop() ? ShopCatalog.SOURCE : source;
        createList(owner, key, label(id));
        minecraft.setScreen(owner);
    }

    void editSelected() {
        if (!available())
            return;
        if (quest() && QuestSlots.is(owner.selected)) {
            editQuestSlot(owner, owner.selected);
            return;
        }
        var view = owner.scrollTargetFor(owner.selected);
        if (view != null && AddonClient.sources(id).contains(view.dynamicSource) && DynamicLayout.configured(view)) {
            owner.openBindings(view, owner, owner.selected);
            return;
        }
        if (shop() && owner.selected != null && "slot".equals(owner.selected.type) && !owner.selected.locked) {
            owner.apply();
            var prop = new Studio.Properties(owner, owner.selected);
            prop.tab = 3;
            minecraft.setScreen(prop);
            return;
        }
        status = shop() ? "편집할 상품 슬롯 또는 상점 목록을 선택하세요." : "이 애드온에 연결된 목록을 선택하세요.";
    }

    @Override
    protected void init() {
        setupUi();
        chooseDefault();
        if (id.isBlank() || !available()) {
            if (!id.isBlank()) {
                status = "연결 변경";
                id = "";
            }
            btn("설치된 애드온 선택", 0, () -> {
                var ids = AddonClient.namespaces();
                if (ids.isEmpty())
                    return;
                minecraft.setScreen(new ChoiceMenu(this, "설치된 애드온", ids.stream().map(AddonTools::label).toList(), - 1, i -> {
                    id = ids.get(i);
                    chooseDefault();
                }));
            });
        } else if (shop()) {
            btn("상품 슬롯 추가", 0, () -> addProduct(owner));
            btn("선택 상품 / 목록 편집", 1, this::editSelected);
            btn("공용 거래창 디자인", 2, () -> owner.editTemplate(null, - 1));
            btn("상점 목록 자동 생성", 3, this::create);
            btn("목록형 상점 상품 관리", 4, () -> owner.openAddonCenter(true));
        } else if (quest()) {
            btn("퀘스트 슬롯 추가", 0, () -> addQuestSlot(owner));
            btn("선택 퀘스트 / 목록 편집", 1, this::editSelected);
            btn("퀘스트 전체 등록 / 편집", 2, () -> minecraft.setScreen(new QuestEditor(owner, this)));
            btn("목록형 (스크롤) 자동 생성", 3, () -> {
                source = QuestCatalog.SOURCE;
                create();
            });
            btn("NPC / GUI 연결", 4, () -> {
                owner.apply();
                minecraft.setScreen(new NpcLinkPanel(owner));
            });
            if (AddonClient.state().contains("cgui_quest:quests"))
                btn("데모 퀘스트 목록 (스크롤)", 5, () -> {
                    createList(owner, "cgui_quest:quests", "데모 퀘스트");
                    minecraft.setScreen(owner);
                });
        } else {
            btn("연결 소스: " + font.plainSubstrByWidth(source, w() - 100), 0, () -> {
                var keys = AddonClient.sources(id);
                if (!keys.isEmpty())
                    minecraft.setScreen(new ChoiceMenu(this, "API 소스", keys, keys.indexOf(source), i -> source = keys.get(i)));
            });
            btn(label(id) + " 목록 자동 생성", 1, this::create);
            btn("선택 목록 / 카드 편집", 2, this::editSelected);
            btn("GUI 전체 API 연결", 3, () -> {
                owner.apply();
                var center = new AddonCenter(owner, false);
                center.selectedSource = source;
                minecraft.setScreen(center);
            });
        }
        btn("돌아가기", 6, this::onClose);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        panel(g, x(), y(), w(), 240);
        g.drawCenteredString(font, id.isBlank() ? "애드온 도구" : label(id) + " · 편집 도구", width / 2, y() + 11, 0xffe0eafa);
        if (!quest())
            g.drawString(font, font.plainSubstrByWidth(status, w() - 20), x() + 10, y() + 166, 0xffa8c7dd, false);
        renderControls(g, mx, my, dt);
    }

    @Override
    public void tick() {
        AddonClient.poll();
        if (!id.isBlank() && !available())
            onClose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(owner);
    }
}
