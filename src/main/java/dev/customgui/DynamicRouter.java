package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.util.*;

/** Native providers take priority. Bukkit bindings retain exact registration identity until refresh. */
final class DynamicRouter {
    record Resolved(DynamicListApi.Snapshot snapshot, Object identity) {}

    record Source(String key, String type, String capability) {
        Source(String key, String type) {
            this(key, type, "");
        }
    }

    static final class Catalog {
        private BukkitBridge.Catalog bukkit;

        BukkitBridge.Catalog bukkit() {
            if (bukkit == null)
                bukkit = BukkitBridge.discover();
            return bukkit;
        }

        Resolved resolve(String key, DynamicListApi.Context context, int limit) {
            return resolve(key, context, limit, List.of());
        }

        Resolved resolve(String key, DynamicListApi.Context context, int limit, List<ShopCatalog.Product> products) {
            return resolve(key, context, limit, products, List.of());
        }

        Resolved resolve(String key, DynamicListApi.Context context, int limit, List<ShopCatalog.Product> products, List<QuestCatalog.Quest> quests) {
            if (QuestCatalog.SOURCE.equals(key)) {
                var b = bukkit();
                var binding = b.sources().get(key);
                if (!AddonModules.quest(b))
                    return empty("퀘스트 애드온 미설치 또는 중복");
                try {
                    var rows = binding.questRows(key, context, limit, quests);
                    return new Resolved(new DynamicListApi.Snapshot(rows, rows.isEmpty() ? "등록된 퀘스트 없음 또는 권한 없음" : "", binding.clickable(key)),
                        binding);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    return empty("퀘스트 데이터 조회 실패");
                }
            }
            if (AddonModules.shopKey(key) && !AddonModules.shop(bukkit()))
                return empty("상점 애드온 미설치");
            if (ShopCatalog.SOURCE.equals(key)) {
                var b = bukkit();
                var binding = b.sources().get(key);
                if (b.conflicts().contains(key))
                    return empty("상점 애드온 중복");
                if (binding == null || !ShopCatalog.CAPABILITY.equals(binding.capability(key)))
                    return empty("상점 애드온을 설치하세요");
                try {
                    var rows = binding.configuredRows(key, context, limit, products);
                    return new Resolved(new DynamicListApi.Snapshot(rows, rows.isEmpty() ? (products.isEmpty() ? "등록된 상품 없음" : "표시할 상품 없음") : "",
                        binding.clickable(key)), binding);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    return empty("상점 데이터 조회 실패");
                }
            }
            Object nativeId = DynamicListApi.registrationIdentity(key);
            if (nativeId != null)
                return new Resolved(DynamicListApi.resolve(key, context, limit), nativeId);
            if (!DynamicListApi.validKey(key) || key.startsWith("customgui:"))
                return empty("연결된 데이터 없음");
            var b = bukkit();
            if (b.conflicts().contains(key))
                return empty("중복 API 소스 ID");
            var binding = b.sources().get(key);
            if (binding == null)
                return empty(b.status().isBlank() ? "연결된 데이터 없음" : b.status());
            try {
                return new Resolved(new DynamicListApi.Snapshot(binding.rows(key, context, limit), "", binding.clickable(key)),
                    binding);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return empty("Bukkit 데이터 불러오기 실패");
            }
        }

        List<Source> sources() {
            Map<String, String> result = new TreeMap<>();
            result.put(DynamicListApi.DEMO, "내장");
            for (String k : DynamicListApi.registeredKeys())
                if (result.size() < 128 && !AddonModules.shopKey(k) && !QuestCatalog.SOURCE.equals(k))
                    result.put(k, "Forge");
            var b = bukkit();
            for (String k : b.sources().keySet())
                if (result.size() < 128 && (!AddonModules.shopKey(k) || AddonModules.shop(b)) && (!QuestCatalog.SOURCE.equals(k) || AddonModules.quest(b)))
                    result.putIfAbsent(k, "Bukkit");
            for (String k : b.conflicts())
                if (result.size() < 128)
                    result.putIfAbsent(k, "중복");
            return result.entrySet().stream().map(e -> {
                var binding = b.sources().get(e.getKey());
                String capability = binding != null && (ShopCatalog.SOURCE.equals(e.getKey()) || QuestCatalog.SOURCE.equals(e.getKey())) ? binding.capability(e.getKey()) : "";
                return new Source(e.getKey(), e.getValue(), capability);
            }).toList();
        }
    }

    static Resolved empty(String status) {
        return new Resolved(new DynamicListApi.Snapshot(List.of(), status), null);
    }

    static DynamicListApi.ClickResult activate(String key, DynamicListApi.Context c, String rowId, int limit, Object identity) {
        return activate(key, c, rowId, limit, identity, List.of());
    }

    static DynamicListApi.ClickResult activate(String key, DynamicListApi.Context c, String rowId, int limit, Object identity,
        List<ShopCatalog.Product> products) {
        return activate(key, c, rowId, limit, identity, products, List.of());
    }

    static DynamicListApi.ClickResult activate(String key, DynamicListApi.Context c, String rowId, int limit, Object identity,
        List<ShopCatalog.Product> products, List<QuestCatalog.Quest> quests) {
        if (QuestCatalog.SOURCE.equals(key)) {
            if (!(identity instanceof BukkitBridge.Binding binding))
                return DynamicListApi.ClickResult.reject("퀘스트 애드온 미설치");
            try {
                var current = BukkitBridge.discover().sources().get(key);
                if (!binding.same(current) || !current.active() || !QuestCatalog.CAPABILITY.equals(current.capability(key)) || !current.clickable(key))
                    return DynamicListApi.ClickResult.reject("퀘스트 애드온 변경 · 다시 열어 주세요");
                if (quests.stream().noneMatch(q -> q.id().equals(rowId)) || current.questRows(key, c, limit, quests).stream().noneMatch(r -> r.id().equals(rowId)))
                    return DynamicListApi.ClickResult.reject("퀘스트가 변경되었습니다");
                return current.questClick(key, c, rowId, quests);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return DynamicListApi.ClickResult.reject("퀘스트 처리 실패");
            }
        }
        if (AddonModules.shopKey(key) && !AddonModules.shop())
            return DynamicListApi.ClickResult.reject("상점 애드온 비활성화");
        if (ShopCatalog.SOURCE.equals(key)) {
            if (!(identity instanceof BukkitBridge.Binding binding))
                return DynamicListApi.ClickResult.reject("상점 애드온 미설치");
            try {
                var current = BukkitBridge.discover().sources().get(key);
                if (!binding.same(current) || !current.active() || !ShopCatalog.CAPABILITY.equals(current.capability(key)) || !current.clickable(key))
                    return DynamicListApi.ClickResult.reject("상점 애드온 변경 · 다시 열어 주세요");
                if (products.stream().noneMatch(p -> p.id().equals(rowId)) || current.configuredRows(key, c, limit, products).stream().noneMatch(r -> r.id().equals(rowId)))
                    return DynamicListApi.ClickResult.reject("상품이 변경되었습니다");
                return current.configuredClick(key, c, rowId, products);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return DynamicListApi.ClickResult.reject("상점 처리 실패");
            }
        }
        if (identity instanceof BukkitBridge.Binding binding) {
            if (DynamicListApi.registrationIdentity(key) != null)
                return DynamicListApi.ClickResult.reject("API 소스 변경 · F6 갱신 필요");
            try {
                var live = BukkitBridge.discover();
                var current = live.sources().get(key);
                if (!binding.same(current) || !current.active() || !current.clickable(key))
                    return DynamicListApi.ClickResult.reject("애드온 변경 또는 비활성화 · F6 갱신 필요");
                if (current.rows(key, c, limit).stream().noneMatch(r -> r.id().equals(rowId)))
                    return DynamicListApi.ClickResult.reject("항목이 변경되었습니다 · F6 갱신 필요");
                return current.click(key, c, rowId);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return DynamicListApi.ClickResult.reject("Bukkit 항목 동작 실패");
            }
        }
        if (identity == null || DynamicListApi.registrationIdentity(key) != identity)
            return DynamicListApi.ClickResult.reject("API 소스 변경 · F6 갱신 필요");
        return DynamicListApi.activate(key, c, rowId, limit);
    }
}
