package dev.customgui;

import java.util.List;

/** Pure vanilla inventory slot mapping and layout; no inventory mutations. */
final class PlayerInventoryLayout {
    static final List<String> MODES = List.of("main", "hotbar", "all", "armor", "offhand", "single");
    static final List<String> LABELS = List.of("보관함 (27칸)", "핫바 (9칸)", "전체 (36칸)", "방어구 (4칸)", "보조 손", "한 칸");

    static int clamp(int n, int min, int max) {
        return Math.max(min, Math.min(max, n));
    }

    static String mode(String value) {
        return value != null && MODES.contains(value) ? value : "main";
    }

    static int count(String mode) {
        return switch (mode(mode)) {
            case "main" -> 27;
            case "hotbar" -> 9;
            case "all" -> 36;
            case "armor" -> 4;
            default -> 1;
        };
    }

    static int slot(String mode, int position, int singleIndex) {
        return switch (mode(mode)) {
            case "main" -> position + 9;
            case "all" -> (position + 9) % 36;
            case "armor" -> 39 - position;
            case "offhand" -> 40;
            case "single" -> clamp(singleIndex, 0, 40);
            default -> position;
        };
    }

    record Grid(int columns, int rows, int size, int gap, int x, int y) {
        int cellX(int i) { return x + i % columns * (size + gap); }
        int cellY(int i) { return y + i / columns * (size + gap); }
        boolean hit(int i, double mx, double my) {
            return mx >= cellX(i) && my >= cellY(i) && mx < cellX(i) + size && my < cellY(i) + size;
        }
    }

    static Grid grid(int x, int y, int w, int h, int count, int columns, int gap) {
        int cols = clamp(columns, 1, Math.min(9, count));
        int rows = (count + cols - 1) / cols;
        gap = clamp(gap, 0, 12);
        // Reduce gap first in tiny regions; do not draw outside the defined area.
        if (cols > 1) gap = Math.min(gap, Math.max(0, (w - cols) / (cols - 1)));
        if (rows > 1) gap = Math.min(gap, Math.max(0, (h - rows) / (rows - 1)));
        int size = Math.max(0, Math.min((w - (cols - 1) * gap) / cols, (h - (rows - 1) * gap) / rows));
        return new Grid(cols, rows, size, gap, x + (w - cols * size - (cols - 1) * gap) / 2,
            y + (h - rows * size - (rows - 1) * gap) / 2);
    }
}
