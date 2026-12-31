package dev.customgui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import dev.customgui.api.DynamicListApi;
import static dev.customgui.Studio.*;

/** Inspect the exact bytes selected for import before any local save or server publication. */
final class SharedZipReview {
    final Layout layout;
    final Map<String, byte[]> assets;
    final Set<String> needed;
    final List<String> warnings;
    final int stripped;

    private SharedZipReview(Layout layout, Map<String, byte[]> assets, Set<String> needed, List<String> warnings, int stripped) {
        this.layout = layout;
        this.assets = assets;
        this.needed = Collections.unmodifiableSet(needed);
        this.warnings = List.copyOf(warnings);
        this.stripped = stripped;
    }

    static boolean safeTradeCommand(String s) {
        return s != null && s.matches("trade:(buy|sell|close|input|add:-?[0-9]{1,4}|set:[0-9]{1,4})");
    }

    static boolean hasRemovedActions(Element a) {
        return a.buy || a.sell || a.directTrade || a.eventClose || (a.command != null && !a.command.isBlank() && !safeTradeCommand(a.command))
                || (a.eventCommand != null && !a.eventCommand.isBlank()) || a.events != null && !a.events.isEmpty()
                || a.clickEvents != null && !a.clickEvents.isEmpty() || a.watchMode != null && !a.watchMode.equals("off");
    }

    static SharedZipReview inspect(InputStream input, Collection<String> available) throws IOException {
        var archive = SharedZipArchive.read(input);
        Layout l;
        try { l = G.fromJson(new String(archive.layout(), StandardCharsets.UTF_8), Layout.class); }
        catch (RuntimeException ex) { throw new IOException("layout.json 형식 오류", ex); }
        if (l == null || l.elements == null || l.elements.size() > 500 || l.pages < 1 || l.pages > 100
                || l.folders == null || l.folders.size() > 500)
            throw new IOException("GUI 페이지, 요소 또는 그룹 수 오류");
        var warnings = new ArrayList<String>();
        var needed = new LinkedHashSet<String>();
        var sources = new TreeSet<String>();
        var folders = new HashSet<String>();
        int badLinks = 0, badGroups = 0, badTemplates = 0, badQuestSlots = 0, stripped = 0;
        if (archive.ignored() > 0) warnings.add("기타 ZIP 파일 " + archive.ignored() + "개 무시");
        for (var f : l.folders) {
            if (f == null || f.id == null || f.id.isBlank() || f.name == null || f.parent == null)
                throw new IOException("잘못된 레이어 그룹");
            if (!folders.add(f.page + ":" + f.id)) badGroups++;
        }
        for (var f : l.folders)
            if (!f.parent.isBlank() && (!folders.contains(f.page + ":" + f.parent) || f.parent.equals(f.id))) badGroups++;
        var shops = ShopCatalog.sanitize(l.shopProducts);
        var quests = QuestCatalog.sanitize(l.quests);
        var questIds = new HashSet<String>();
        for (var q : quests) questIds.add(q.id());
        if (l.shopProducts != null && shops.size() != l.shopProducts.size()) warnings.add("잘못된/중복 상품 제외: " + (l.shopProducts.size() - shops.size()) + "개");
        if (l.quests != null && quests.size() != l.quests.size()) warnings.add("잘못된/중복 퀘스트 제외: " + (l.quests.size() - quests.size()) + "개");
        if (!shops.isEmpty()) {
            sources.add(ShopCatalog.SOURCE);
            if(shops.stream().anyMatch(ShopCatalog.Product::directTrade))warnings.add("즉시 거래 상품 포함: 저장 전 클릭 방식과 가격을 확인하세요");
            if (shops.stream().anyMatch(p -> !"emerald".equals(p.currency()) && !"internal".equals(p.currency())))
                warnings.add("화폐 거래: 서버 경제 연동은 저장 후 확인 필요");
        }
        if (!quests.isEmpty()) sources.add(QuestCatalog.SOURCE);
        if (l.apiDefaultSource != null && !l.apiDefaultSource.isBlank()) sources.add(l.apiDefaultSource);
        for (int i = 0; i < l.elements.size(); i++) {
            var a = l.elements.get(i);
            if (a == null || a.type == null || a.value == null
                    || !List.of("text", "button", "image", "slot", "slider", "scroll", "quest_slot", "inventory", "player_model").contains(a.type)
                    || a.w < 1 || a.h < 1 || a.w > 4096 || a.h > 4096 || a.layerGroup == null)
                throw new IOException("요소 " + (i + 1) + " 형식 오류");
            if (hasRemovedActions(a)) stripped++;
            // Negative pages are valid custom trade templates. 0 is global, -1/-2 are valid navigation actions.
            if (a.page > l.pages || a.targetPage > l.pages || a.targetPage < -2) badLinks++;
            if (!a.layerGroup.isBlank() && !folders.contains(a.page + ":" + a.layerGroup)) badGroups++;
            if (a.dynamicSource != null && !a.dynamicSource.isBlank()) {
                sources.add(a.dynamicSource);
                if ("scroll".equals(a.type) && (a.dynamicTemplate == null || !folders.contains(a.page + ":" + a.dynamicTemplate))) badTemplates++;
            }
            if (QuestSlotKey.TYPE.equals(a.type)) {
                sources.add(QuestCatalog.SOURCE);
                if (!questIds.contains(a.questId)) badQuestSlots++;
            }
            List<String> refs;
            try { refs = Studio.refs(a); }
            catch (RuntimeException ex) { throw new IOException("요소 " + (i + 1) + " 미디어 설정 오류", ex); }
            for (String f : refs) {
                if (!archive.assets().containsKey(f)) throw new IOException("ZIP 미디어 누락: " + f);
                needed.add(f);
            }
        }
        for (var entry : archive.assets().entrySet()) {
            try { Studio.validatePng(entry.getKey(), entry.getValue()); }
            catch (RuntimeException ex) { throw new IOException("미디어 검증 실패: " + entry.getKey(), ex); }
        }
        if (badLinks > 0) warnings.add("페이지 연결 확인: " + badLinks + "개 요소");
        if (badGroups > 0) warnings.add("레이어 그룹 연결 확인: " + badGroups + "개");
        if (badTemplates > 0) warnings.add("반복 카드 템플릿 확인: " + badTemplates + "개");
        if (badQuestSlots > 0) warnings.add("미등록 퀘스트 연결: " + badQuestSlots + "개");
        if (stripped > 0) warnings.add("직접 거래 플래그/명령/이벤트 비활성화: " + stripped + "개 요소");
        for (String source : sources)
            if (!DynamicListApi.DEMO.equals(source) && !available.contains(source))
                warnings.add("현재 API 연결 미확인: " + DynamicListApi.clean(source, 100));
        if (archive.assets().size() > needed.size()) warnings.add("사용하지 않는 미디어 " + (archive.assets().size() - needed.size()) + "개 제외");
        return new SharedZipReview(l, archive.assets(), needed, warnings, stripped);
    }
}
