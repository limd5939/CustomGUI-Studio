package dev.customgui;

import java.util.List;

/** Per-layout notification presentation; never participates in transaction decisions. */
final class NoticeStyle {
    static final List<String> KINDS = List.of("buy", "sell", "quest", "success", "error", "info");
    static final List<String> LABELS = List.of("구매 성공", "판매 성공", "퀘스트 완료", "기타 성공", "실패 / 거절", "일반 안내");
    static final List<String> ANCHORS = List.of("bottom", "center", "top");
    static final List<String> ANCHOR_LABELS = List.of("하단", "중앙", "상단");
    boolean enabled = true;
    String anchor = "bottom", background = "23303E", foreground = "E2EFFF";
    int duration = 2000, offsetX = 0, offsetY = 0, opacity = 91, radius = 5, scale = 100;
    String buy = "%message%", sell = "%message%", quest = "%message%", success = "%message%", error = "%message%", info = "%message%";

    static String bounded(String s, int n) {
        if (s == null) return "";
        s = s.replaceAll("[\\p{Cntrl}]", " ");
        return s.substring(0, Math.min(n, s.length()));
    }
    static String hex(String s, String fallback) {
        return s != null && s.matches("[0-9a-fA-F]{6}") ? s : fallback;
    }
    NoticeStyle sanitized() {
        var n = new NoticeStyle();
        n.enabled = enabled; n.anchor = ElementMotion.option(anchor, ANCHORS);
        n.background = hex(background, n.background); n.foreground = hex(foreground, n.foreground);
        n.duration = ElementMotion.clamp(duration, 500, 10000);
        n.offsetX = ElementMotion.clamp(offsetX, -2048, 2048); n.offsetY = ElementMotion.clamp(offsetY, -2048, 2048);
        n.opacity = ElementMotion.clamp(opacity, 0, 100); n.radius = ElementMotion.clamp(radius, 0, 24);
        n.scale = ElementMotion.clamp(scale, 50, 250);
        for (String k : KINDS) n.set(k, get(k));
        return n;
    }
    String get(String kind) {
        String s = switch (kind) {
            case "buy" -> buy; case "sell" -> sell; case "quest" -> quest;
            case "success" -> success; case "error" -> error; default -> info;
        };
        return s == null ? "%message%" : s;
    }
    void set(String kind, String s) {
        s = bounded(s, 240);
        switch (kind) {
            case "buy" -> buy = s; case "sell" -> sell = s; case "quest" -> quest = s;
            case "success" -> success = s; case "error" -> error = s; default -> info = s;
        }
    }
    String format(String kind, String message, String title, String count) {
        if (!enabled) return "";
        kind = kind != null && KINDS.contains(kind) ? kind : "info";
        // One-pass expansion prevents server text containing a token from being expanded twice.
        String template = get(kind);
        var matcher = java.util.regex.Pattern.compile("%(message|title|count)%").matcher(template);
        var out = new StringBuffer();
        while (matcher.find()) {
            String value = switch (matcher.group(1)) {
                case "title" -> bounded(title, 100);
                case "count" -> bounded(count, 20);
                default -> bounded(message, 160);
            };
            matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return bounded(out.toString(), 400);
    }
    static NoticeStyle from(NoticeStyle s) { return s == null ? new NoticeStyle() : s.sanitized(); }
}
