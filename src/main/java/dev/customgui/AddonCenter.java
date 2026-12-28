package dev.customgui;

import com.google.gson.JsonParser;
import dev.customgui.api.DynamicListApi;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static dev.customgui.Studio.*;

/** Project-wide source manager. A capability is recognized only from the current server's service catalog. */
final class AddonCenter extends ScaledScreen {
    final Editor owner;
    final Element selectedView;
    boolean openShopWhenReady;
    final List<DynamicRouter.Source> sources = new ArrayList<>();
    String selectedSource = "", status = "서버 애드온 확인 중...";
    int scope = 2;
    boolean fetched = false, pending = false;
    long requested;
    boolean displayedShop, displayedQuest;

    AddonCenter(Editor owner, boolean shop) {
        super(Component.literal("API / 애드온 관리"));
        this.owner = owner;
        openShopWhenReady = shop;
        Element v = owner.scrollTargetFor(owner.selected);
        if (v == null && !owner.activeFolder.isBlank())
            v = ScrollScene.marker(owner.l, owner.currentPage, owner.activeFolder);
        selectedView = v;
        selectedSource = Objects.toString(owner.l.apiDefaultSource, "");
    }

    boolean shopReady() {
        return AddonClient.shop() && fetched && !pending && sources.stream().anyMatch(s -> ShopCatalog.SOURCE.equals(s.key()) && ShopCatalog.CAPABILITY.equals(s.capability())
            && "Bukkit".equals(s.type()));
    }

    boolean questReady() {
        return AddonClient.state().contains(QuestCatalog.SOURCE) && fetched && !pending && sources.stream().anyMatch(s -> QuestCatalog.SOURCE.equals(s.key())
            && QuestCatalog.CAPABILITY.equals(s.capability()) && "Bukkit".equals(s.type()));
    }

    boolean available(String key) {
        return fetched && !pending && sources.stream().anyMatch(s -> s.key().equals(key) && !"중복".equals(s.type()) && (!ShopCatalog.SOURCE.equals(key)
            || shopReady()) && (!QuestCatalog.SOURCE.equals(key) || questReady()));
    }

    List<Element> targets() {
        return ApiAuthoring.targets(owner.l, scope, owner.currentPage, selectedView);
    }

    String scopeLabel() {
        return scope == 0 ? "선택 영역" : scope == 1 ? "현재 페이지" : "GUI 전체";
    }

    void request() {
        if (minecraft.player == null || !minecraft.player.hasPermissions(2)) {
            requested = System.nanoTime();
            status = "OP 권한이 필요한 기능입니다.";
            return;
        }
        long now = System.nanoTime();
        if (requested != 0 && now - requested < 1_000_000_000L)
            return;
        requested = now;
        pending = true;
        fetched = false;
        sources.clear();
        status = "서버 애드온 확인 중...";
        Sync.NET.sendToServer(new Sync.Packet(25, owner.name, 0, 0, new byte[0]));
        rebuildWidgets();
    }

    void receiveSources(byte[] data) {
        if (!pending || data.length > Sync.CHUNK)
            return;
        pending = false;
        try {
            var arr = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonArray();
            Set<String> seen = new HashSet<>();
            sources.clear();
            for (var v : arr) {
                if (sources.size() >= 128)
                    break;
                var s = v.getAsJsonObject();
                String key = s.get("key").getAsString(), type = s.get("type").getAsString(), cap = s.has("capability") ? s.get("capability").getAsString() : "";
                if (DynamicListApi.validKey(key) && seen.add(key))
                    sources.add(new DynamicRouter.Source(key, type, cap));
            }
            fetched = true;
            status = sources.size() + "개 API 소스 확인";
            if (!available(selectedSource))
                selectedSource = shopReady() ? ShopCatalog.SOURCE : sources.stream().filter(s -> available(s.key())).map(DynamicRouter.Source::key).findFirst().orElse("");
            if (openShopWhenReady) {
                openShopWhenReady = false;
                if (shopReady()) {
                    openShop();
                    return;
                }
                status = "상점 애드온 미설치 · 플러그인을 확인하세요.";
            }
        } catch (RuntimeException ex) {
            fetched = false;
            status = "API 목록 수신 실패";
        }
        rebuildWidgets();
    }

    @Override
    public void tick() {
        super.tick();
        AddonClient.poll();
        if (displayedShop != shopReady() || displayedQuest != questReady())
            rebuildWidgets();
        if (!fetched && !pending && requested == 0)
            request();
        if (pending && System.nanoTime() - requested > 5_000_000_000L) {
            pending = false;
            fetched = false;
            status = "응답 없음 · 서버 연결과 OP 권한 확인";
            rebuildWidgets();
        }
    }

    void chooseSource() {
        var valid = sources.stream().filter(s -> available(s.key())).toList();
        if (valid.isEmpty()) {
            status = "먼저 서버 API를 확인하세요.";
            return;
        }
        var labels = valid.stream().map(s -> s.key() + " · " + (ShopCatalog.CAPABILITY.equals(s.capability()) ? "코어 상점" : QuestCatalog.CAPABILITY.equals(s.capability()) ? "코어 퀘스트" : s.type())).toList();
        minecraft.setScreen(new ChoiceMenu(this, "서버 API 소스", labels, - 1, i -> {
            selectedSource = valid.get(i).key();
            status = "선택됨: " + selectedSource;
        }));
    }

    void bulk() {
        if (!available(selectedSource)) {
            status = "사용 가능한 소스를 선택하세요.";
            return;
        }
        var list = targets();
        int n = (int) list.stream().filter(e -> !selectedSource.equals(e.dynamicSource)).count();
        if (n == 0) {
            status = list.isEmpty() ? "반복 카드 템플릿이 설정된 스크롤이 없습니다." : "이미 같은 소스가 연결되어 있습니다.";
            return;
        }
        owner.checkpoint();
        int changed = ApiAuthoring.apply(owner.l, list, selectedSource);
        owner.invalidateBindings();
        owner.refreshEditorWidgets();
        status = changed + "개 컨테이너 연결 적용 · Ctrl+Z 가능";
        rebuildWidgets();
    }

    void setDefault(boolean clear) {
        if (!clear && !available(selectedSource)) {
            status = "연결할 소스를 선택하세요.";
            return;
        }
        String value = clear ? "" : selectedSource;
        if (!Objects.equals(value, owner.l.apiDefaultSource)) {
            owner.checkpoint();
            owner.l.apiDefaultSource = value;
        }
        status = clear ? "새 카드 기본 소스 해제" : "새 카드 기본 소스 저장";
        rebuildWidgets();
    }

    void openShop() {
        if (!shopReady()) {
            status = "상점 애드온 설치 후 새로 확인하세요.";
            return;
        }
        minecraft.setScreen(new ShopEditor(this));
    }

    void createShop() {
        if (!shopReady()) {
            status = "상점 애드온을 먼저 설치하세요.";
            return;
        }
        if (owner.l.elements.size() > 495) {
            status = "스크롤과 카드 5개 요소의 여유가 필요합니다.";
            return;
        }
        AddonTools.createList(owner, ShopCatalog.SOURCE, "상점");
        minecraft.setScreen(owner);
    }

    int pw() {
        return Math.min(460, width - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int py() {
        return Math.max(3, (height - 248) / 2);
    }

    StudioButton btn(String text, int x, int y, int w, Runnable action, boolean enabled) {
        StudioButton b = new StudioButton(text, x, y, w, 20, action);
        b.active = enabled;
        addRenderableWidget(b);
        return b;
    }

    @Override
    protected void init() {
        setupUi();
        displayedShop = shopReady();
        displayedQuest = questReady();
        int x = px() + 8, y = py(), w = pw() - 16, half = (w - 4) / 2;
        btn("서버 새로 확인", x + w - 94, y + 26, 94, this::request, !pending);
        btn("소스: " + font.plainSubstrByWidth(selectedSource.isBlank() ? "선택 안 됨" : selectedSource, w - 55) + " ▾", x, y + 54,
            w, this::chooseSource, fetched && !pending);
        btn("범위: " + scopeLabel() + " ▾", x, y + 80, half, () -> {
            openChoices(List.of("선택 영역","현재 페이지","GUI 전체"),scope,x,y+80,half,20,k->{scope=k;rebuildWidgets();});
        }, true);
        btn("일괄 연결 적용 (" + targets().size() + ")", x + half + 4, y + 80, half, this::bulk, available(selectedSource));
        btn("새 카드 기본 소스 지정", x, y + 119, half, () -> setDefault(false), available(selectedSource));
        btn("기본 연결 해제", x + half + 4, y + 119, half, () -> setDefault(true), !Objects.toString(owner.l.apiDefaultSource,
            "").isBlank());
        if (shopReady()) {
            btn("상점 상품 관리", x, y + 150, half, this::openShop, true);
            btn("상점 목록 자동 생성", x + half + 4, y + 150, half, this::createShop, true);
        }
        if (questReady()) {
            int qy = shopReady() ? y + 176 : y + 150;
            btn("퀘스트 등록 / 편집", x, qy, half, () -> minecraft.setScreen(new QuestEditor(owner, this)), true);
            btn("퀘스트 슬롯 추가", x + half + 4, qy, half, () -> AddonTools.addQuestSlot(owner), true);
        }
        btn("돌아가기", x, y + 225, w, this::onClose, true);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        int x = px() + 8, y = py(), w = pw() - 16;
        panel(g, px(), y, pw(), 248);
        g.drawCenteredString(font, "API / 애드온 관리", width / 2, y + 8, 0xffe2edf8);
        g.drawString(font, font.plainSubstrByWidth(pending ? "연결 확인 중" : fetched ? "서버 연결 · API " + sources.size() + "개" : "서버 연결 미확인",
            w - 100), x, y + 32, fetched ? 0xff8ed3b3 : 0xffb7c4d2, false);
        g.drawString(font, "새 카드 기본: " + font.plainSubstrByWidth(Objects.toString(owner.l.apiDefaultSource, "").isBlank() ? "내장 예시" : owner.l.apiDefaultSource,
            w - 80), x, y + 106, 0xffb5cbdc, false);
        g.drawString(font, font.plainSubstrByWidth(status, w), x, y + 210, 0xffc2d9ee, false);
        renderControls(g, mx, my, dt);
    }

    @Override
    public void onClose() {
        owner.invalidateBindings();
        owner.refreshEditorWidgets();
        minecraft.setScreen(owner);
    }
}
