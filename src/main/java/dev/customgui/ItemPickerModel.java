package dev.customgui;

import java.util.Locale;

/** Shared, pure picker indexing rules. The UI renders only the current page. */
final class ItemPickerModel {
    static final int CELL = 24, INVENTORY_COLS = 9, INVENTORY_ROWS = 4;

    static String normalized(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replace('_', ' ').trim().replaceAll("\\s+", " ");
    }

    static String searchKey(String id, String name) {
        return normalized(id) + " " + normalized(name);
    }

    static String[] tokens(String query) {
        String q = normalized(query);
        return q.isEmpty() ? new String[0] : q.split(" ");
    }

    static boolean matches(String[] parts, String key) {
        for (String part : parts)
            if (!key.contains(part))
                return false;
        return true;
    }

    // Vanilla main storage indices 9..35 followed by the hotbar (0..8).
    static int inventoryIndex(int cell) {
        if (cell < 0 || cell >= 36)
            return - 1;
        return cell < 27 ? cell + 9 : cell - 27;
    }

    static int pages(int size, int capacity) {
        return Math.max(1, (Math.max(0, size) + Math.max(1, capacity) - 1) / Math.max(1, capacity));
    }

    static int clampPage(int page, int size, int capacity) {
        return Math.max(0, Math.min(pages(size, capacity) - 1, page));
    }

    record Grid(int x, int y, int cols, int rows) {
        int capacity() {
            return cols * rows;
        }

        int width() {
            return cols * CELL;
        }

        int height() {
            return rows * CELL;
        }

        int indexAt(double mx, double my) {
            if (mx < x || my < y || mx >= x + width() || my >= y + height())
                return - 1;
            int dx = (int)(mx - x), dy = (int)(my - y);
            // The 2 px cell gaps are not clickable.
            if (dx % CELL >= CELL - 2 || dy % CELL >= CELL - 2)
                return - 1;
            return dy / CELL * cols + dx / CELL;
        }
    }

    static Grid grid(int left, int top, int panelWidth, int panelHeight, boolean inventory) {
        int cols = inventory ? INVENTORY_COLS : Math.max(1, Math.min(16, (panelWidth - 24) / CELL));
        int rows = inventory ? INVENTORY_ROWS : Math.max(1, (panelHeight - 146) / CELL);
        int x = left + (panelWidth - cols * CELL) / 2;
        return new Grid(x, top + 80, cols, rows);
    }
}
