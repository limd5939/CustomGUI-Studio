package dev.customgui;

/** Shared wire identifiers, independent of client classes. */
final class QuestSlotKey {
    static final String TYPE = "quest_slot";
    static final int MAX = 100;

    static boolean valid(String id) {
        return id != null && id.matches("[a-zA-Z0-9_-]{1,80}");
    }

    static String key(String id) {
        return "quest:" + id;
    }
}
