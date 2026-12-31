package dev.customgui;

import java.util.*;
import java.util.function.Function;
import dev.customgui.api.DynamicListApi;
import static dev.customgui.Studio.*;

/** Editor keeps a single card. Runtime expands copies once, without altering persisted indices. */
// Expands authored templates into transient runtime elements.
final class DynamicLayout {
    static final int MAX_GENERATED = 1200, MAX_TOTAL_ROWS = 240, MAX_CONTAINERS = 16;

    static boolean configured(Element e) {
        return ScrollScene.isScroll(e) && e.dynamicSource != null && !e.dynamicSource.isBlank();
    }

    static boolean hasConfigured(Layout l) {
        return l.elements.stream().anyMatch(e -> configured(e) || QuestSlots.is(e));
    }

    static String key(Element e) {
        return e.page + ":" + e.layerGroup;
    }

    static List<Folder> templates(Layout l, Element v) {
        return l.folders.stream().filter(f -> f != null && f.page == v.page && Objects.equals(f.parent, v.layerGroup) && !f.id.isBlank() && ScrollScene.marker(l,
            f.page, f.id) == null).toList();
    }

    static boolean under(String id, String target, Map<String, Folder> fs, int page) {
        Set<String> seen = new HashSet<>();
        while (id != null && !id.isBlank() && seen.add(id)) {
            if (id.equals(target))
                return true;
            Folder f = fs.get(id);
            if (f == null || f.page != page)
                return false;
            id = f.parent;
        }
        return false;
    }

    static List<Element> template(Layout l, Element v, String id) {
        if (id == null || id.isBlank() || templates(l, v).stream().noneMatch(f -> id.equals(f.id)))
            return List.of();
        var fs = ScrollScene.folders(l);
        var markers = ScrollScene.markers(l);
        return l.elements.stream().filter(e -> e.page == v.page && ScrollScene.owner(e, markers, fs) == v && under(e.layerGroup,
            id, fs, v.page)).toList();
    }

    static boolean usable(List<Element> list) {
        if (list.isEmpty() || list.size() > 12)
            return false;
        for (Element e : list) {
            if (e.inputControl!=null||!List.of("button", "slot", "text", "image").contains(e.type))
                return false;
            if ("image".equals(e.type) && !e.value.toLowerCase(Locale.ROOT).endsWith(".png"))
                return false;
            if ("button".equals(e.type))
                for (String art : List.of(e.normalImage, e.hoverImage, e.pressedImage))
                    if (!art.isBlank() && !art.toLowerCase(Locale.ROOT).endsWith(".png"))
                        return false;
        }
        return true;
    }

    static String bind(String value, DynamicListApi.Row r, int index) {
        return BindingData.bind(value, r, index);
    }

    static BindingData.Sample authoringSample(Layout l, Element v, int index) {
        if (ShopCatalog.SOURCE.equals(v.dynamicSource))
            return new BindingData.Sample(v.dynamicSource, ShopCatalog.preview(l.shopProducts, BindingData.MAX_SAMPLES),
                index);
        if (QuestCatalog.SOURCE.equals(v.dynamicSource))
            return new BindingData.Sample(v.dynamicSource, QuestCatalog.preview(l.quests, BindingData.MAX_SAMPLES), index);
        var sample = BindingData.sample(l.bindingSamples, key(v), v.dynamicSource);
        return sample == null ? BindingData.demo(v.dynamicSource, index) : sample;
    }

    static void safe(Element a) {
        a.dynamicGenerated = true;
        a.inputControl=null;
        a.command = "";
        a.events = new ArrayList<>();
        a.clickEvents = new ArrayList<>();
        a.eventCommand = "";
        a.eventClose = false;
        a.targetPage = 0;
        a.mediaAction = "none";
        a.mediaTarget = "";
        a.playingImage = a.pausedImage = a.playingHover = a.pausedHover = "";
        a.watchMode = "off";
        a.buy = a.sell = a.showStock = false;
        a.personalLimit = a.globalLimit = 0;
        a.stockId = "";
        a.tradePage = 0;
        a.directTrade = false;
        a.quickTarget = "";
        a.quickCatalogId = "";
        a.savedTradePage = 0;
        a.builtinTrade = true;
        a.nbt = "";
        a.locked = true;
        a.runtimeHidden = false;
        a.runtimeDisabled = false;
        a.mediaId = UUID.randomUUID().toString();
        a.anchor=null;
    }

    static void addStatus(Layout l, Element v, int x, int y, String status) {
        Element a = new Element();
        a.type = "text";
        a.value = status;
        a.x = x;
        a.y = y;
        a.w = Math.max(1, v.w - 20);
        a.h = 18;
        a.page = v.page;
        a.layerGroup = v.layerGroup;
        a.textColor = "B5C7D8";
        a.textShadow = false;
        a.textScale = 85;
        a.textWrap = true;
        safe(a);
        l.elements.add(a);
    }

    static void expand(Layout l, boolean preview, Function<Element, Element> copy) {
        int generated = 0, total = 0, containers = 0;
        List<Element> views = l.elements.stream().filter(DynamicLayout::configured).toList();
        for (Element v : views) {
            List<Element> all = template(l, v, v.dynamicTemplate);
            // Leave original indices intact, but don't paint or interact with the authoring card.
            for (Element e : all) {
                e.runtimeHidden = true;
                e.dynamicTemplateHidden = true;
            }
            List<Element> items = all.stream().filter(e -> !e.editorHidden).toList();
            int pad = ScrollScene.clamp(v.dynamicPadding, 0, 64), gap = ScrollScene.clamp(v.dynamicGap, 0, 64);
            boolean horizontal = "horizontal".equals(v.scrollDirection);
            int x = ScrollScene.coord(v.x) + pad, y = ScrollScene.coord(v.y) + pad;
            for (Element e : ScrollAuthoring.children(l, v))
                if (!all.contains(e) && !e.editorHidden) {
                    var b = ScrollScene.bounds(e, e.x, e.y, false);
                    if (horizontal)
                        x = Math.max(x, b.right() + gap);
                    else
                        y = Math.max(y, b.bottom() + gap);
                }
            if (++ containers > MAX_CONTAINERS)
                continue;
            if (!usable(items)) {
                addStatus(l, v, x, y, "반복 카드 템플릿을 확인하세요");
                continue;
            }
            ScrollAuthoring.Unit u = new ScrollAuthoring.Unit();
            items.forEach(u::add);
            int limit = ScrollScene.clamp(v.dynamicLimit, 1, DynamicListApi.MAX_ROWS);
            DynamicListApi.Snapshot snapshot = preview ? new DynamicListApi.Snapshot(DynamicListApi.demo(Math.min(limit,
                ScrollScene.clamp(v.dynamicPreviewRows, 1, 100))), "", true) : (l.dynamicSnapshots == null ? null : l.dynamicSnapshots.get(key(v)));
            if (preview) {
                BindingData.Sample sample = BindingData.sample(l.bindingSamples, key(v), v.dynamicSource);
                if (ShopCatalog.SOURCE.equals(v.dynamicSource))
                    snapshot = ShopCatalog.preview(l.shopProducts, Math.min(limit, ScrollScene.clamp(v.dynamicPreviewRows,
                        1, 100)));
                else if (QuestCatalog.SOURCE.equals(v.dynamicSource))
                    snapshot = QuestCatalog.preview(l.quests, Math.min(limit, ScrollScene.clamp(v.dynamicPreviewRows, 1,
                        100)));
                else if (sample != null && !DynamicListApi.DEMO.equals(v.dynamicSource))
                    snapshot = new DynamicListApi.Snapshot(DynamicListApi.sanitize(sample.snapshot().rows(), Math.min(limit,
                        ScrollScene.clamp(v.dynamicPreviewRows, 1, 100))), sample.snapshot().status(), false);
                else
                    snapshot = DynamicListApi.markSelected(snapshot, l.demoSelections.get(key(v)));
            }
            List<DynamicListApi.Row> rows = snapshot == null ? List.of() : DynamicListApi.sanitize(snapshot.rows(), Math.min(limit,
                Math.max(0, MAX_TOTAL_ROWS - total)));
            if (rows.isEmpty()) {
                addStatus(l, v, x, y, snapshot == null ? "연결된 데이터 없음" : snapshot.status() == null || snapshot.status().isBlank() ? "표시할 항목이 없습니다" : DynamicListApi.clean(snapshot.status(),
                    100));
                continue;
            }
            int cols = horizontal ? 100 : ScrollScene.clamp(v.dynamicColumns, 1, 8);
            if (!horizontal && ((long) pad + Math.min(cols, rows.size()) * (u.w() + gap) - gap + pad > v.w - ("hidden".equals(v.scrollBars) ? 0 : ScrollScene.clamp(v.scrollThickness,
                3, 20))))
                v.scrollDirection = "both";
            int count = 0;
            for (var row : rows) {
                if (generated + items.size() > MAX_GENERATED || total >= MAX_TOTAL_ROWS)
                    break;
                long xx = (long) x + (count % cols) * (u.w() + gap), yy = (long) y + (count / cols) * (u.h() + gap);
                if (xx + u.w() > v.x + (long) ScrollScene.LIMIT || yy + u.h() > v.y + (long) ScrollScene.LIMIT || xx < - 1000000 || yy < - 1000000
                    || xx + u.w() > 1000000 || yy + u.h() > 1000000)
                    break;
                for (Element t : items) {
                    Element a = copy.apply(t);
                    a.x = t.x + (int) xx - u.x;
                    a.y = t.y + (int) yy - u.y;
                    a.layerGroup = v.layerGroup;
                    a.layerGroupName = v.layerGroupName;
                    safe(a);
                    a.dynamicContainer = key(v);
                    a.dynamicRowId = row.id();
                    var conditionRow = new LinkedHashMap<String,String>(row.fields());
                    conditionRow.put("title", row.title()); conditionRow.put("detail",row.detail());
                    conditionRow.put("id",row.id()); conditionRow.put("item",row.itemId());
                    conditionRow.put("index",Integer.toString(count+1));
                    a.conditionRow = Map.copyOf(conditionRow);
                    a.dynamicSelectable = v.dynamicClickable && snapshot.selectable();
                    if ("text".equals(a.type) || "button".equals(a.type) || "slot".equals(a.type))
                        a.value = bind(a.value, row, count + 1);
                    if (a.tooltipDesign != null)
                        a.tooltipDesign.text = bind(a.tooltipDesign.text, row, count + 1);
                    if ("slot".equals(a.type) && !a.value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                        a.value = "minecraft:paper";
                    l.elements.add(a);
                    generated++;
                }
                count++;
                total++;
            }
            if (count == 0)
                addStatus(l, v, x, y, "표시 범위를 확인하세요");
        }
        QuestSlots.refresh(l, preview);
        if (l.dynamicSnapshots != null) {
            if (!preview)
                l.appliedDynamicSnapshots = AppliedRows.capture(l.dynamicSnapshots);
            l.dynamicSnapshots.clear();
        }
    }

    static void refresh(Layout l, boolean preview, Function<Element, Element> copy) {
        l.elements.removeIf(e -> e.dynamicGenerated);
        expand(l, preview, copy);
    }

    static int refreshSeconds(Layout l) {
        int seconds = l.elements.stream().filter(DynamicLayout::configured).mapToInt(e -> e.dynamicRefreshSeconds).filter(n -> n >= 5 && n <= 60).min().orElse(0);
        return l.elements.stream().anyMatch(QuestSlots::is) ? seconds == 0 ? 5 : Math.min(seconds, 5) : seconds;
    }

    // Create the entire tree before any editor selection/widget refresh.
    static Element createList(Layout l, int page, int cw, int ch, String source, String title, Runnable checkpoint) {
        if (page < 1 || l.elements.size() > 495 || !DynamicListApi.validKey(source))
            return null;
        checkpoint.run();
        int ne = l.elements.size(), nf = l.folders.size();
        Folder f = new Folder();
        f.id = UUID.randomUUID().toString();
        f.page = page;
        f.name = title + " 컨테이너";
        f.folded = false;
        l.folders.add(f);
        Element v = new Element();
        v.type = "scroll";
        v.value = "";
        v.page = page;
        v.layerName = title + " 목록";
        v.layerGroup = f.id;
        v.layerGroupName = f.name;
        v.w = Math.max(30, Math.min(190, cw - 12));
        v.h = Math.max(30, Math.min(126, ch - 12));
        v.x = (cw - v.w) / 2;
        v.y = (ch - v.h) / 2;
        v.transparent = true;
        v.scrollSmooth = true;
        v.dynamicSource = source;
        v.dynamicLimit = 100;
        v.dynamicPreviewRows = 100;
        l.elements.add(v);
        if (createTemplate(l, v) && template(l, v, v.dynamicTemplate).size() == 4)
            return v;
        l.elements.subList(ne, l.elements.size()).clear();
        l.folders.subList(nf, l.folders.size()).clear();
        return null;
    }

    static boolean createTemplate(Layout l, Element v) {
        if (!ScrollAuthoring.valid(l, v) || l.elements.size() > 496 || !template(l, v, v.dynamicTemplate).isEmpty())
            return false;
        int pad = ScrollScene.clamp(v.dynamicPadding, 0, 64), gap = ScrollScene.clamp(v.dynamicGap, 0, 64), cols = ScrollScene.clamp(v.dynamicColumns,
            1, 8);
        int w = Math.max(76, Math.min(4096, (v.w - 2 * pad - ScrollScene.clamp(v.scrollThickness, 3, 20) - (cols - 1) * gap) / cols));
        Folder f = new Folder();
        f.id = UUID.randomUUID().toString();
        f.name = "반복 카드 템플릿";
        f.parent = v.layerGroup;
        f.page = v.page;
        f.folded = false;
        l.folders.add(f);
        var root = ScrollScene.folders(l).get(v.layerGroup);
        root.folded = false;
        int x = v.x + pad, y = v.y + pad;
        for (Element e : ScrollAuthoring.children(l, v)) {
            var b = ScrollScene.bounds(e, e.x, e.y, false);
            if ("horizontal".equals(v.scrollDirection))
                x = Math.max(x, b.right() + gap);
            else
                y = Math.max(y, b.bottom() + gap);
        }
        Element bg = new Element();
        bg.type = "button";
        bg.value = "";
        bg.layerName = "카드 배경";
        bg.x = x;
        bg.y = y;
        bg.w = w;
        bg.h = 38;
        bg.surfaceRadius = 6;
        Element icon = new Element();
        icon.type = "slot";
        icon.value = "%row_item%";
        icon.layerName = "데이터 아이템";
        icon.x = x + 6;
        icon.y = y + 10;
        icon.w = 20;
        icon.h = 20;
        icon.transparent = true;
        icon.slotCentered = true;
        icon.builtinTrade = true;
        Element title = new Element();
        title.value = "%row_title%";
        title.layerName = "데이터 이름";
        title.x = x + 30;
        title.y = y + 6;
        title.w = w - 34;
        title.h = 13;
        title.textWrap = false;
        title.textShadow = false;
        title.textColor = "E4ECF4";
        Element detail = new Element();
        detail.value = "%row_detail%";
        detail.layerName = "데이터 설명";
        detail.x = x + 30;
        detail.y = y + 22;
        detail.w = w - 34;
        detail.h = 12;
        detail.textScale = 80;
        detail.textWrap = false;
        detail.textShadow = false;
        detail.textColor = "A8BBD1";
        for (Element a : List.of(bg, icon, title, detail)) {
            a.page = v.page;
            a.layerGroup = f.id;
            a.layerGroupName = f.name;
            l.elements.add(a);
        }
        v.dynamicTemplate = f.id;
        if (v.dynamicSource.isBlank())
            v.dynamicSource = ApiAuthoring.defaultSource(l);
        v.scrollContentW = v.scrollContentH = 0;
        v.scrollBars = "auto";
        v.scrollSmooth = true;
        return true;
    }
}
