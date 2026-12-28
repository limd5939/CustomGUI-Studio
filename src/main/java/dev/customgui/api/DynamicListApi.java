package dev.customgui.api;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side data provider and optional row action API. Called synchronously on the server thread when a GUI opens. */
public final class DynamicListApi {
    private DynamicListApi() {}

    public static final String DEMO = "customgui:demo";
    public static final int MAX_ROWS = 100;

    public record Context(UUID playerId, String playerName, String layout, String containerId) {}

    public record Row(String id, String title, String detail, String itemId, Map<String, String> fields) {
        public Row(String id, String title, String detail, String itemId) {
            this(id, title, detail, itemId, Map.of());
        }
    }

    public record Snapshot(List<Row> rows, String status, boolean selectable) {
        public Snapshot(List<Row> rows, String status) {
            this(rows, status, false);
        }
    }

    public record ClickResult(boolean accepted, String message, boolean refresh) {
        public static ClickResult ok(String message, boolean refresh) {
            return new ClickResult(true, message, refresh);
        }

        public static ClickResult reject(String message) {
            return new ClickResult(false, message, false);
        }
    }

    @FunctionalInterface
    public interface RowAction {
        ClickResult click(Context context, Row currentRow) throws Exception;
    }

    @FunctionalInterface
    public interface Provider {
        List<Row> rows(Context context) throws Exception;
    }

    public interface Registration extends AutoCloseable {
        @Override
        void close();
    }

    private record Entry(Provider provider, RowAction action) {}

    private static final Map<String, Entry> providers = new ConcurrentHashMap<>();

    public static boolean validKey(String key) {
        return key != null && key.matches("[a-z0-9_.-]{1,48}:[a-z0-9_./-]{1,64}");
    }

    public static Registration register(String key, Provider provider) {
        return register(key, provider, null);
    }

    public static Registration register(String key, Provider provider, RowAction action) {
        Objects.requireNonNull(provider);
        if (!validKey(key) || key.startsWith("customgui:"))
            throw new IllegalArgumentException("Invalid or reserved provider key");
        Entry entry = new Entry(provider, action);
        if (providers.putIfAbsent(key, entry) != null)
            throw new IllegalStateException("Provider already registered: " + key);
        return () -> providers.computeIfPresent(key, (k, current) -> current == entry ? null : current);
    }

    private static final Object DEMO_ID = new Object();
    /** Opaque server-side registration identity, valid only until the provider unregisters. */
    public static Object registrationIdentity(String key) {
        return DEMO.equals(key) ? DEMO_ID : validKey(key) ? providers.get(key) : null;
    }

    public static Set<String> registeredKeys() {
        return Set.copyOf(providers.keySet());
    }

    public static Snapshot resolve(String key, Context context, int limit) {
        if (DEMO.equals(key))
            return new Snapshot(demo(limit), "", true);
        Entry p = validKey(key) ? providers.get(key) : null;
        if (p == null)
            return new Snapshot(List.of(), "연결된 데이터 없음");
        try {
            return new Snapshot(sanitize(p.provider().rows(context), limit), "", p.action() != null);
        } catch (Exception e) {
            return new Snapshot(List.of(), "데이터 불러오기 실패");
        }
    }

    /** Re-read current rows before invoking an action. Provider must enforce its own permissions and state. */
    public static ClickResult activate(String key, Context context, String rowId, int limit) {
        if (rowId == null || !rowId.matches("[a-zA-Z0-9_.:/-]{1,80}"))
            return ClickResult.reject("항목 ID 오류");
        if (DEMO.equals(key))
            return demo(limit).stream().filter(r -> r.id().equals(rowId)).findFirst().map(r -> ClickResult.ok("선택: " + r.title(),
                true)).orElse(ClickResult.reject("항목이 변경되었습니다"));
        Entry e = validKey(key) ? providers.get(key) : null;
        if (e == null || e.action() == null)
            return ClickResult.reject("선택 기능 미등록");
        try {
            Row row = sanitize(e.provider().rows(context), limit).stream().filter(r -> r.id().equals(rowId)).findFirst().orElse(null);
            if (row == null || providers.get(key) != e)
                return ClickResult.reject("항목이 변경되었습니다. F6으로 갱신하세요.");
            ClickResult result = e.action().click(context, row);
            if (result == null)
                return ClickResult.reject("응답 없음");
            return new ClickResult(result.accepted(), clean(result.message(), 160), result.refresh());
        } catch (Exception ex) {
            return ClickResult.reject("항목 동작 실패");
        }
    }

    /** Built-in demo feedback, without a transaction or other side effect. */
    public static Snapshot markSelected(Snapshot snapshot, String selected) {
        if (selected == null || selected.isBlank())
            return snapshot;
        var rows = new ArrayList<Row>();
        for (Row r : snapshot.rows()) {
            if (r.id().equals(selected)) {
                Map<String, String> fields = new LinkedHashMap<>(r.fields());
                fields.put("selected", "yes");
                rows.add(new Row(r.id(), r.title(), clean("선택됨 · " + r.detail(), 192), r.itemId(), Map.copyOf(fields)));
            } else
                rows.add(r);
        }
        return new Snapshot(List.copyOf(rows), snapshot.status(), snapshot.selectable());
    }

    public static String clean(String value, int max) {
        if (value == null)
            return "";
        StringBuilder b = new StringBuilder(Math.min(max, value.length()));
        for (int i = 0; i < value.length() && i < max * 4 && b.length() < max; i++) {
            char c = value.charAt(i);
            if (!Character.isISOControl(c) && c != '§')
                b.append(c);
        }
        if (b.length() > 0 && Character.isHighSurrogate(b.charAt(b.length() - 1)))
            b.setLength(b.length() - 1);
        return b.toString();
    }

    public static List<Row> sanitize(List<Row> input, int limit) {
        if (input == null)
            return List.of();
        limit = Math.max(0, Math.min(MAX_ROWS, limit));
        if (limit == 0)
            return List.of();
        List<Row> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        int inspected = 0;
        for (Row r : input) {
            if (++ inspected > 1000 || out.size() >= limit)
                break;
            if (r == null || r.id() == null || !r.id().matches("[a-zA-Z0-9_.:/-]{1,80}") || !ids.add(r.id()))
                continue;
            String item = r.itemId();
            if (item == null || item.length() > 128 || !item.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                item = "minecraft:paper";
            Map<String, String> fields = new LinkedHashMap<>();
            if (r.fields() != null) {
                int checked = 0;
                for (var e : r.fields().entrySet()) {
                    if (++ checked > 64 || fields.size() >= 12)
                        break;
                    if (e.getKey() != null && e.getKey().matches("[a-z0-9_]{1,24}"))
                        fields.put(e.getKey(), clean(e.getValue(), 128));
                }
            }
            out.add(new Row(r.id(), clean(r.title(), 128), clean(r.detail(), 192), item, Map.copyOf(fields)));
        }
        return List.copyOf(out);
    }

    public static List<Row> demo(int count) {
        String[] id = {
            "diamond", "emerald", "iron_ingot", "gold_ingot", "amethyst_shard", "copper_ingot", "lapis_lazuli", "redstone", "quartz", "coal",
                "oak_log", "apple"
        };
        String[] title = {
            "다이아몬드", "에메랄드", "철 주괴", "금 주괴", "자수정 조각", "구리 주괴", "청금석", "레드스톤", "석영", "석탄", "참나무 원목", "사과"
        };
        var out = new ArrayList<Row>();
        for (int i = 0; i < Math.max(0, Math.min(MAX_ROWS, count)); i++) {
            int j = i % id.length;
            String price = (i + 1) * 25 + " G";
            out.add(new Row("demo-" + (i + 1), title[j], "예시 · " + price, "minecraft:" + id[j], Map.of("price", price, "progress",
                (i % 5) + "/5")));
        }
        return List.copyOf(out);
    }
}
