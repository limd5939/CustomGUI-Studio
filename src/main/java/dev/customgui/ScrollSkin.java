package dev.customgui;

import java.util.*;
import static dev.customgui.Studio.Element;

/** Independent viewport/background and scrollbar art; no change to drag/hit geometry. */
final class ScrollSkin {
    static final List<String> KEYS = List.of("scrollBackgroundImage", "scrollTrackImage", "scrollThumbImage");

    static List<String> refs(Element a) {
        if (!"scroll".equals(a.type))
            return List.of();
        return Arrays.asList(a.scrollBackgroundImage, a.scrollTrackImage, a.scrollThumbImage).stream().filter(s -> s != null && !s.isBlank()).toList();
    }

    private static final java.util.regex.Pattern PNG = java.util.regex.Pattern.compile("[\\p{L}\\p{N}_. -]{1,128}\\.png");

    static boolean png(String name) {
        return name != null && !name.isBlank() && !name.contains("..") && PNG.matcher(name).matches();
    }

    static void copy(Element from, Element to) {
        to.scrollBackgroundImage = from.scrollBackgroundImage;
        to.scrollTrackImage = from.scrollTrackImage;
        to.scrollThumbImage = from.scrollThumbImage;
        to.scrollTrackColor = from.scrollTrackColor;
        to.scrollThumbColor = from.scrollThumbColor;
        to.scrollBarRadius = from.scrollBarRadius;
        to.scrollTrackOpacity = from.scrollTrackOpacity;
        to.scrollThumbOpacity = from.scrollThumbOpacity;
        to.scrollSmooth = from.scrollSmooth;
        to.scrollBackgroundHover = from.scrollBackgroundHover;
    }

    static void preset(Element e, int i) {
        e.transparent = false;
        e.scrollTrackColor = switch (i) {
            case 1 -> "334657";
            case 2 -> "203952";
            case 3 -> "373737";
            default -> "20252D";
        };
        e.scrollThumbColor = switch (i) {
            case 1 -> "91BCC8";
            case 2 -> "7FB9F2";
            case 3 -> "A0A0A0";
            default -> "839DBA";
        };
        e.scrollBarRadius = i == 3 ? 0 : 3;
        e.scrollTrackOpacity = i == 1 ? 50 : 70;
        e.scrollThumbOpacity = 100;
    }
}
