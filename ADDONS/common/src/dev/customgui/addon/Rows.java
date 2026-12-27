package dev.customgui.addon;

import java.util.*;

public final class Rows {
    private Rows() {}

    public static Map<String, Object> row(String id, String title, String detail, String item, Map<String, String> fields) {
        return Map.of("id", id, "title", title, "detail", detail, "itemId", item, "fields", fields);
    }

    public static Map<String, Object> result(boolean accepted, String message, boolean refresh) {
        return Map.of("accepted", accepted, "message", message, "refresh", refresh);
    }
}
