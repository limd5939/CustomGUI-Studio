package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.util.*;
import java.util.regex.*;

/** Pure field discovery, expressions and session-only data samples; no server action calls. */
final class BindingData {
    static final Pattern TOKEN = Pattern.compile("%row_([a-z0-9_]{1,32})%");
    static final int MAX_SAMPLES = 8;

    record Field(String key, String label, String token) {}

    record Sample(String source, DynamicListApi.Snapshot snapshot, int index) {
        Sample {
            index = Math.max(0, Math.min(index, Math.max(0, snapshot.rows().size() - 1)));
        }

        DynamicListApi.Row row() {
            return snapshot.rows().isEmpty() ? null : snapshot.rows().get(index);
        }

        Sample at(int i) {
            return new Sample(source, snapshot, i);
        }
    }

    static boolean hasToken(String s) {
        return s != null && TOKEN.matcher(s).find();
    }

    static String label(String key) {
        return switch (key) {
            case "title" -> "이름";
            case "detail" -> "설명";
            case "item" -> "아이템 ID";
            case "id" -> "항목 ID";
            case "index" -> "순번";
            case "price" -> "가격";
            case "quantity" -> "수량";
            case "balance" -> "보유량";
            case "currency" -> "화폐 단위";
            case "buy_price" -> "구매가";
            case "sell_price" -> "판매가";
            case "personal_stock" -> "인당 남은 재고";
            case "server_stock" -> "서버 남은 재고";
            case "trade_mode" -> "거래 방식";
            case "trade_hint" -> "거래 클릭 안내";
            case "side" -> "거래 방향";
            case "progress" -> "진행도";
            case "status" -> "상태";
            case "reward" -> "보상";
            case "target" -> "목표 위치";
            case "selected" -> "선택 여부";
            default -> key;
        };
    }

    static List<Field> fields(List<DynamicListApi.Row> rows) {
        List<Field> out = new ArrayList<>();
        for (String k : List.of("title", "detail", "item", "id", "index"))
            out.add(new Field(k, label(k), "%row_" + k + "%"));
        Set<String> extra = new TreeSet<>();
        for (var r : rows)
            if (r.fields() != null)
                for (String k : r.fields().keySet())
                    if (k != null && k.matches("[a-z0-9_]{1,24}"))
                        extra.add(k);
        for (String k : extra) {
            if (out.size() >= 69)
                break;
            out.add(new Field(k, label(k) + " · " + k, "%row_field_" + k + "%"));
        }
        return List.copyOf(out);
    }

    static String bind(String value, DynamicListApi.Row r, int index) {
        if (value == null)
            return "";
        if (r == null || !hasToken(value))
            return value.length() > 512 ? value.substring(0, 512) : value;
        Matcher m = TOKEN.matcher(value);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String k = m.group(1);
            String s = switch (k) {
                case "title" -> r.title();
                case "detail" -> r.detail();
                case "id" -> r.id();
                case "index" -> "" + index;
                case "item" -> r.itemId();
                default -> r.fields().getOrDefault(k.startsWith("field_") ? k.substring(6) : k, "");
            };
            m.appendReplacement(b, Matcher.quoteReplacement(s));
            if (b.length() > 512)
                return b.substring(0, 512);
        }
        m.appendTail(b);
        return b.length() > 512 ? b.substring(0, 512) : b.toString();
    }

    static Sample demo(String source, int index) {
        return new Sample(source, new DynamicListApi.Snapshot(DynamicListApi.demo(MAX_SAMPLES), "예시 데이터", true), index);
    }

    static Sample sample(Map<String, Sample> cache, String key, String source) {
        Sample s = cache.get(key);
        return s != null && Objects.equals(s.source(), source) ? s : null;
    }

    static DynamicListApi.Snapshot safeSample(DynamicListApi.Snapshot s) {
        return new DynamicListApi.Snapshot(DynamicListApi.sanitize(s.rows(), MAX_SAMPLES), DynamicListApi.clean(s.status(),
            160), false);
    }
}
