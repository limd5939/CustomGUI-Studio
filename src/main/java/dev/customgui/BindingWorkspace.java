package dev.customgui;

import com.google.gson.*;
import dev.customgui.api.DynamicListApi;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static dev.customgui.Studio.*;

/** Visual data mapping for a single repeat-card. Only expressions and normal elements are saved. */
final class BindingWorkspace extends Studio.ScaledScreen {
    final Editor owner;
    final Screen parent;
    final Element view;
    Element target;
    String expression = "", status = "", nonce = "", lastField = "%row_title%";
    long requested;
    int demoIndex;
    BindingData.Sample demoCache;

    BindingWorkspace(Editor owner, Screen parent, Element view, Element selected) {
        super(Component.literal("데이터 연결 / 카드 편집"));
        this.owner = owner;
        this.parent = parent;
        this.view = view;
        demoIndex = owner.l.bindingDemoIndex.getOrDefault(DynamicLayout.key(view), 0);
        var items = elements();
        select(items.contains(selected) ? selected : items.stream().filter(e -> "text".equals(e.type)).findFirst().orElse(items.isEmpty() ? null : items.get(0)));
    }

    boolean allowed() {
        return ScrollAuthoring.valid(owner.l, view) && DynamicLayout.configured(view) && !DynamicLayout.template(owner.l,
            view, view.dynamicTemplate).isEmpty();
    }

    List<Element> elements() {
        return DynamicLayout.template(owner.l, view, view.dynamicTemplate).stream().filter(e -> List.of("text", "button",
            "slot").contains(e.type)).toList();
    }

    boolean editable() {
        return allowed() && target != null && elements().contains(target) && !target.locked;
    }

    boolean changed() {
        return target != null && !Objects.equals(target.value, expression);
    }

    void select(Element element) {
        target = element;
        expression = element == null ? "" : element.value;
    }

    boolean shop() {
        return ShopCatalog.SOURCE.equals(view.dynamicSource);
    }

    boolean quest() {
        return QuestCatalog.SOURCE.equals(view.dynamicSource);
    }

    boolean localCatalog() {
        return shop() || quest();
    }

    String catalogName() {
        return quest() ? "퀘스트" : "상품";
    }

    BindingData.Sample shopSample;

    BindingData.Sample actual() {
        if (localCatalog()) {
            if (shopSample == null)
                shopSample = DynamicLayout.authoringSample(owner.l, view, demoIndex);
            return shopSample;
        }
        return BindingData.sample(owner.l.bindingSamples, DynamicLayout.key(view), view.dynamicSource);
    }

    BindingData.Sample sample() {
        var s = actual();
        if (s != null)
            return s;
        if (demoCache == null || demoCache.index() != demoIndex || !demoCache.source().equals(view.dynamicSource))
            demoCache = BindingData.demo(view.dynamicSource, demoIndex);
        return demoCache;
    }

    String sampleLabel() {
        return localCatalog() ? "편집 " + catalogName() + " 데이터" : actual() == null ? "예시 데이터" : "서버 조회 데이터";
    }

    void moveRow(int delta) {
        var s = sample();
        int size = s.snapshot().rows().size();
        if (size == 0)
            return;
        int next = Math.floorMod(s.index() + delta, size);
        if (localCatalog() || actual() == null) {
            demoIndex = next;
            shopSample = null;
            String key = DynamicLayout.key(view);
            if (owner.l.bindingDemoIndex.size() >= 32 && !owner.l.bindingDemoIndex.containsKey(key))
                owner.l.bindingDemoIndex.remove(owner.l.bindingDemoIndex.keySet().iterator().next());
            owner.l.bindingDemoIndex.put(key, next);
        } else
            owner.l.bindingSamples.put(DynamicLayout.key(view), s.at(next));
        owner.invalidateBindings();
        rebuildWidgets();
    }

    void request() {
        if (!allowed() || minecraft.player == null || !minecraft.player.hasPermissions(2)) {
            status = "서버 관리자 권한이 필요합니다.";
            return;
        }
        if (localCatalog()) {
            shopSample = null;
            owner.invalidateBindings();
            status = "현재 코어 " + catalogName() + " 목록 · 조회 전용";
            rebuildWidgets();
            return;
        }
        long now = System.nanoTime();
        if (requested != 0 && now - requested < 1_500_000_000L)
            return;
        requested = now;
        nonce = UUID.randomUUID().toString();
        status = "서버 데이터 조회 중...";
        JsonObject j = new JsonObject();
        j.addProperty("source", view.dynamicSource);
        j.addProperty("group", view.layerGroup);
        j.addProperty("nonce", nonce);
        Sync.NET.sendToServer(new Sync.Packet(28, owner.name, 0, 0, j.toString().getBytes(StandardCharsets.UTF_8)));
    }

    void receiveSample(byte[] data) {
        if (nonce.isBlank() || data.length > Sync.CHUNK || !allowed())
            return;
        try {
            var j = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!nonce.equals(j.get("nonce").getAsString()) || !view.dynamicSource.equals(j.get("source").getAsString()) || !view.layerGroup.equals(j.get("group").getAsString()))
                return;
            nonce = "";
            var snap = BindingData.safeSample(G.fromJson(j.get("snapshot"), DynamicListApi.Snapshot.class));
            if (owner.l.bindingSamples.size() >= 32 && !owner.l.bindingSamples.containsKey(DynamicLayout.key(view)))
                owner.l.bindingSamples.remove(owner.l.bindingSamples.keySet().iterator().next());
            owner.l.bindingSamples.put(DynamicLayout.key(view), new BindingData.Sample(view.dynamicSource, snap, 0));
            owner.invalidateBindings();
            status = snap.rows().isEmpty() ? (snap.status().isBlank() ? "표시할 데이터 없음" : snap.status()) : "서버 조회 완료 · " + snap.rows().size() + "개";
            rebuildWidgets();
        } catch (Exception e) {
            nonce = "";
            status = "서버 데이터 조회 실패";
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!nonce.isBlank() && System.nanoTime() - requested > 5_000_000_000L) {
            nonce = "";
            status = "응답 없음 · 서버 연결/권한을 확인하세요.";
        }
    }

    void useDemo() {
        if (localCatalog()) {
            status = catalogName() + "은 코어에서 편집한 목록을 사용합니다.";
            return;
        }
        nonce = "";
        owner.l.bindingSamples.remove(DynamicLayout.key(view));
        owner.invalidateBindings();
        status = "예시 데이터로 전환";
        rebuildWidgets();
    }

    String elementName(Element a) {
        return a.layerName.isBlank() ? a.type + " · " + a.value : a.layerName;
    }

    void chooseElement() {
        if (changed()) {
            status = "먼저 적용하거나 내용 되돌리기를 누르세요.";
            return;
        }
        var items = elements();
        if (items.isEmpty()) {
            status = "편집 가능한 카드 레이어 없음";
            return;
        }
        minecraft.setScreen(new ChoiceMenu(this, "카드 레이어", items.stream().map(e -> elementName(e) + (e.locked ? " · 잠김" : "")).toList(),
            items.indexOf(target), i -> {
            select(items.get(i));
            status = "레이어 선택됨";
        }));
    }

    void chooseField(boolean append) {
        if (!editable()) {
            status = "잠금 해제된 텍스트 / 아이템 레이어를 선택하세요.";
            return;
        }
        var s = sample();
        var fields = BindingData.fields(s.snapshot().rows());
        if (quest() && s.row() == null) {
            var list = new ArrayList<>(fields);
            for (String k : List.of("progress", "status", "reward"))
                list.add(new BindingData.Field(k, BindingData.label(k), "%row_field_" + k + "%"));
            fields = List.copyOf(list);
        }
        if ("slot".equals(target.type))
            fields = fields.stream().filter(f -> f.token().equals("%row_item%") || s.row() != null && BindingData.bind(f.token(),
                s.row(), s.index() + 1).matches("[a-z0-9_.-]+:[a-z0-9_./-]+")).toList();
        final var options = fields;
        var labels = options.stream().map(f -> f.label() + "  |  " + (s.row() == null ? "값 없음" : BindingData.bind(f.token(),
            s.row(), s.index() + 1))).toList();
        minecraft.setScreen(new ChoiceMenu(this, "데이터 필드 연결", labels, - 1, i -> {
            lastField = options.get(i).token();
            String next = append && !"slot".equals(target.type) ? expression + lastField : lastField;
            if (next.length() > 512) {
                status = "내용은 최대 512자";
                return;
            }
            expression = next;
            status = "필드 연결됨 · 적용을 눌러 주세요.";
        }));
    }

    void commit() {
        if (!editable()) {
            status = "레이어 잠금을 해제하세요.";
            return;
        }
        if ("slot".equals(target.type) && !BindingData.TOKEN.matcher(expression).matches() && !expression.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            status = "아이템 ID 또는 하나의 데이터 필드를 연결하세요.";
            return;
        }
        if (changed()) {
            owner.checkpoint();
            target.value = expression;
            owner.invalidateBindings();
        }
        status = "레이어에 연결 적용 완료";
        owner.select(target);
        owner.refreshEditorWidgets();
        rebuildWidgets();
    }

    void add(boolean icon) {
        if (changed()) {
            status = "먼저 현재 레이어 내용을 적용하세요.";
            return;
        }
        if (!allowed()) {
            status = "카드 템플릿을 먼저 생성하세요.";
            return;
        }
        var items = DynamicLayout.template(owner.l, view, view.dynamicTemplate);
        if (items.size() >= 12 || owner.l.elements.size() >= 500) {
            status = "카드 요소 최대 12개 / 전체 500개";
            return;
        }
        var folder = owner.l.folders.stream().filter(f -> f.id.equals(view.dynamicTemplate)).findFirst().orElse(null);
        if (folder == null)
            return;
        ScrollAuthoring.Unit u = new ScrollAuthoring.Unit();
        items.forEach(u::add);
        if (u.bottom > 999950) {
            status = "배치 범위 초과";
            return;
        }
        Element a = new Element();
        a.page = view.page;
        a.layerGroup = folder.id;
        a.layerGroupName = folder.name;
        a.type = icon ? "slot" : "text";
        a.value = icon ? "%row_item%" : lastField;
        a.layerName = icon ? "연결 아이템" : "연결 텍스트";
        a.x = u.x + 4;
        a.y = u.bottom + 4;
        a.w = icon ? 20 : Math.max(20, Math.min(4096, u.w() - 8));
        a.h = icon ? 20 : 14;
        a.transparent = icon;
        a.slotCentered = icon;
        a.builtinTrade = true;
        a.textShadow = false;
        a.textColor = "E4ECF4";
        owner.checkpoint();
        owner.l.elements.add(a);
        owner.invalidateBindings();
        select(a);
        owner.select(a);
        owner.refreshEditorWidgets();
        status = "카드에 레이어 추가 · 캔버스에서 위치 조절";
        rebuildWidgets();
    }

    int pw() {
        return Math.min(430, width - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int py() {
        return Math.max(3, (height - 248) / 2);
    }

    void btn(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(new StudioButton(label, x, y, w, 20, action));
    }

    @Override
    protected void init() {
        setupUi();
        int x = px() + 8, y = py(), w = pw() - 16, half = (w - 4) / 2, third = (w - 8) / 3;
        btn(localCatalog() ? catalogName() + " 데이터 갱신" : "서버 데이터 가져오기", x, y + 33, half, this::request);
        btn(localCatalog() ? catalogName() + " 목록 사용" : "예시 데이터", x + half + 4, y + 33, half, this::useDemo);
        btn("‹", x, y + 57, 24, () -> moveRow(- 1));
        btn("›", x + w - 24, y + 57, 24, () -> moveRow(1));
        btn("레이어: " + font.plainSubstrByWidth(target == null ? "선택 없음" : elementName(target), w - 65) + " ▾", x, y + 81,
            w, this::chooseElement);
        btn("필드 선택 / 교체", x, y + 105, half, () -> chooseField(false));
        btn("필드 뒤에 추가", x + half + 4, y + 105, half, () -> chooseField(true));
        EditBox field = new StudioField(font, x, y + 139, w, 18, Component.literal("연결 내용"));
        field.setMaxLength(512);
        field.setValue(expression);
        field.setEditable(editable());
        field.setResponder(v -> expression = v);
        addRenderableWidget(field);
        btn("내용 되돌리기", x, y + 187, third, () -> {
            select(target);
            rebuildWidgets();
        });
        btn("+ 연결 텍스트", x + third + 4, y + 187, third, () -> add(false));
        btn("+ 연결 아이템", x + 2 * (third + 4), y + 187, third, () -> add(true));
        btn("캔버스: " + (owner.l.bindingShowTokens ? "변수" : "값"), x, y + 225, third, () -> {
            owner.l.bindingShowTokens = !owner.l.bindingShowTokens;
            owner.invalidateBindings();
            rebuildWidgets();
        });
        btn("적용", x + third + 4, y + 225, third, this::commit);
        btn("돌아가기", x + 2 * (third + 4), y + 225, third, this::onClose);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        int x = px() + 8, y = py(), w = pw() - 16;
        panel(g, px(), y, pw(), 248);
        g.drawCenteredString(font, "데이터 연결 / 카드 편집", width / 2, y + 8, 0xffe2edf8);
        g.drawString(font, font.plainSubstrByWidth(view.dynamicSource, w), x, y + 21, 0xff93b6d5, false);
        var sample = sample();
        var row = sample.row();
        g.drawCenteredString(font, font.plainSubstrByWidth(sampleLabel() + " · " + (row == null ? "0/0" : (sample.index() + 1) + "/" + sample.snapshot().rows().size() + " · " + row.title()),
            w - 56), width / 2, y + 63, 0xffc0e1ef);
        g.drawString(font, "연결 내용 (일반 문구도 입력 가능)", x, y + 128, 0xffbacddd, false);
        g.fill(x, y + 162, x + w, y + 183, 0xff17232f);
        String display = row == null ? "데이터 없음" : BindingData.bind(expression, row, sample.index() + 1);
        int start = x + 5;
        if (target != null && "slot".equals(target.type) && row != null) {
            try {
                Element icon = new Element();
                icon.value = display;
                icon.dynamicGenerated = true;
                g.renderItem(stack(icon), x + 3, y + 164);
                start += 20;
            } catch (Exception ignored) {}
        }
        g.drawString(font, font.plainSubstrByWidth("표시: " + display, x + w - start - 4), start, y + 169, 0xffd9eaf7, false);
        g.drawString(font, font.plainSubstrByWidth(status.isBlank() ? "필드를 골라 연결하고 적용하세요. 실제 데이터는 조회 전용." : status, w),
            x, y + 212, 0xffa9cddd, false);
        renderControls(g, mx, my, dt);
    }

    @Override
    public void onClose() {
        nonce = "";
        owner.invalidateBindings();
        owner.refreshEditorWidgets();
        // Changes already applied stay in the editor; un-applied draft is discarded.
        minecraft.setScreen(parent);
    }
}
