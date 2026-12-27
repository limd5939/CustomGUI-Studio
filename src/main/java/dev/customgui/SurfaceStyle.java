package dev.customgui;

import java.util.List;
import static dev.customgui.Studio.Element;

/** Shared default element surfaces. PNG artwork and transparent elements bypass these defaults. */
final class SurfaceStyle {
    static final List<String> MODES = List.of("modern", "glass", "accent", "legacy");
    static final List<String> LABELS = List.of("모던", "글라스", "포인트", "기존 방식");

    record Paint(int radius, int fill, int border, boolean legacy) {}

    static int limit(int n, int lo, int hi) {
        return Math.max(lo, Math.min(hi, n));
    }

    static String mode(Element e) {
        return e.surfaceStyle != null && MODES.contains(e.surfaceStyle) ? e.surfaceStyle : "modern";
    }

    static String label(Element e) {
        return LABELS.get(MODES.indexOf(mode(e)));
    }

    static int rgb(String value, int fallback) {
        if (value == null || value.length() != 6)
            return fallback & 0xffffff;
        int n = 0;
        for (int i = 0; i < 6; i++) {
            int digit = Character.digit(value.charAt(i), 16);
            if (digit < 0)
                return fallback & 0xffffff;
            n = (n << 4) | digit;
        }
        return n;
    }

    static int alpha(int rgb, int opacity) {
        return (Math.round(limit(opacity, 0, 100) * 255f / 100f) << 24) | (rgb & 0xffffff);
    }

    static int mix(int a, int b, int pct) {
        int result = 0;
        for (int i = 0; i < 24; i += 8)
            result |= (((a >>> i & 255) * (100 - pct) + (b >>> i & 255) * pct + 50) / 100) << i;
        return result;
    }

    static boolean hasArt(Element e) {
        return !e.normalImage.isBlank() || !e.hoverImage.isBlank() || !e.pressedImage.isBlank() || !e.playingImage.isBlank() || !e.pausedImage.isBlank()
            || !e.playingHover.isBlank() || !e.pausedHover.isBlank();
    }

    static boolean centerButton(Element e) {
        return !e.transparent && !hasArt(e) && !mode(e).equals("legacy");
    }

    static boolean eligible(Element e) {
        return e != null && List.of("button", "slot", "scroll", "quest_slot", "inventory", "player_model").contains(e.type);
    }

    static Paint paint(Element e, boolean hover, boolean pressed, boolean disabled) {
        String m = mode(e);
        boolean legacy = m.equals("legacy");
        int base = switch (m) {
            case "legacy" -> ("slot".equals(e.type) || QuestSlots.is(e)) ? 0x777777 : "scroll".equals(e.type) ? 0x292e38 : 0x555555;
            case "glass" -> 0x202b3a;
            case "accent" -> 0x2b4f73;
            default -> "scroll".equals(e.type) ? 0x1c2530 : 0x273341;
        };
        int border = switch (m) {
            case "glass" -> 0x6b829a;
            case "accent" -> 0x6a99cb;
            default -> 0x465c71;
        };
        base = rgb(e.surfaceColor, base);
        border = rgb(e.surfaceBorderColor, border);
        if (!legacy) {
            if (disabled) {
                base = mix(base, 0x222831, 65);
                border = mix(border, 0x333b46, 65);
            } else if (pressed) {
                base = mix(base, 0x0c1826, 30);
                border = mix(border, 0x8dbcf1, 25);
            } else if (hover) {
                base = mix(base, 0x76a7e0, 18);
                border = mix(border, 0x8cbceb, 55);
            }
        }
        return new Paint(legacy ? 0 : limit(e.surfaceRadius, 0, 16), alpha(base, e.surfaceOpacity), alpha(border, e.surfaceOpacity),
            legacy);
    }

    static int iconOffset(int extent, int itemSize, boolean centered) {
        return centered ? Math.max(0, (extent - itemSize) / 2) : 1;
    }

    static void newElement(Element e) {
        if ("button".equals(e.type)) {
            e.value = "버튼";
            e.layerName = "버튼";
            e.w = 80;
            e.h = 24;
        } else if ("slot".equals(e.type) || QuestSlots.is(e)) {
            e.value = QuestSlots.is(e) ? "minecraft:paper" : "minecraft:diamond";
            e.layerName = QuestSlots.is(e) ? "퀘스트 슬롯" : "아이템 표시";
            e.w = 26;
            e.h = 26;
            e.slotCentered = true;
        }
    }

    static void copySurface(Element from, Element to) {
        to.surfaceStyle = from.surfaceStyle;
        to.surfaceRadius = from.surfaceRadius;
        to.surfaceOpacity = from.surfaceOpacity;
        to.surfaceColor = from.surfaceColor;
        to.surfaceBorderColor = from.surfaceBorderColor;
    }
}
