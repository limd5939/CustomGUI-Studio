package dev.customgui;

import java.util.*;
import dev.customgui.api.DynamicListApi;
import static dev.customgui.Studio.*;

/** One saved element per quest, independent of repeating card layout. */
final class QuestSlots {
    static boolean is(Element e) {
        return e != null && QuestSlotKey.TYPE.equals(e.type);
    }

    static QuestCatalog.Quest find(Layout l, String id) {
        return QuestCatalog.sanitize(l.quests).stream().filter(q -> q.id().equals(id)).findFirst().orElse(null);
    }

    static void bind(Element a, QuestCatalog.Quest q) {
        a.questId = q.id();
        a.value = q.itemId();
        a.nbt = "";
        if (a.layerName.isBlank() || a.layerName.startsWith("퀘스트: ") || a.layerName.equals("퀘스트 슬롯"))
            a.layerName = "퀘스트: " + q.title();
        a.buy = a.sell = a.showStock = false;
        a.command = "";
        a.targetPage = 0;
    }

    static Element create(Layout l, int page, int cw, int ch, QuestCatalog.Quest q, Runnable checkpoint) {
        if (page < 1 || l.elements.size() >= 500 || !QuestCatalog.valid(q))
            return null;
        checkpoint.run();
        Element a = new Element();
        a.type = QuestSlotKey.TYPE;
        SurfaceStyle.newElement(a);
        a.page = page;
        a.x = Math.max(0, (cw - a.w) / 2);
        a.y = Math.max(0, (ch - a.h) / 2);
        if (!free(l, a, page, a.x, a.y)) {
            int tested = 0;
            outer : for (int y = 6; y + a.h <= ch && tested < 500; y += a.h + 6)
                for (int x = 6; x + a.w <= cw && tested++ < 500; x += a.w + 6)
                    if (free(l, a, page, x, y)) {
                        a.x = x;
                        a.y = y;
                        break outer;
                    }
        }
        bind(a, q);
        l.elements.add(a);
        return a;
    }

    private static boolean free(Layout l, Element a, int page, int x, int y) {
        for (Element e : l.elements)
            if (is(e) && e.page == page && (long) x + a.w + 4 > e.x && (long) e.x + e.w + 4 > x && (long) y + a.h + 4 > e.y && (long) e.y + e.h + 4 > y)
                return false;
        return true;
    }

    static void update(Layout l, QuestCatalog.Quest q) {
        for (Element a : l.elements)
            if (is(a) && q.id().equals(a.questId))
                bind(a, q);
    }

    static void unlink(Layout l, String id) {
        for (Element a : l.elements)
            if (is(a) && id.equals(a.questId))
                a.value = "minecraft:paper";
    }

    static void refresh(Layout l, boolean preview) {
        Map<String, DynamicListApi.Row> samples = new HashMap<>();
        if (preview)
            for (var r : QuestCatalog.preview(l.quests, QuestSlotKey.MAX).rows())
                samples.put(r.id(), r);
        for (Element e : l.elements)
            if (is(e)) {
                e.dynamicContainer = QuestSlotKey.key(e.questId);
                e.dynamicRowId = Objects.toString(e.questId, "");
                e.dynamicSelectable = false;
                var snap = l.dynamicSnapshots == null ? null : l.dynamicSnapshots.get(e.dynamicContainer);
                var row = preview ? samples.get(e.questId) : snap == null ? null : snap.rows().stream().filter(r -> e.dynamicRowId.equals(r.id())).findFirst().orElse(null);
                e.questTitle = row == null ? "연결된 퀘스트 없음" : row.title();
                e.questDetail = row == null ? (snap == null ? "퀘스트 애드온 또는 설정 확인" : snap.status()) : row.detail();
                e.questReward = row == null ? "" : row.fields().getOrDefault("reward", "");
                e.questStatus = row == null ? "" : row.fields().getOrDefault("status", "");
                e.dynamicSelectable = !preview && row != null && snap.selectable() && QuestSlotKey.valid(e.questId) && !"완료".equals(e.questStatus);
                if (row != null && QuestCatalog.item(row.itemId()))
                    e.value = row.itemId();
                else if (row == null)
                    e.value = "minecraft:paper";
            }
    }
}
