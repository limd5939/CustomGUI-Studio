package dev.customgui;

import java.util.*;
import static dev.customgui.Studio.Element;

/** Opt-in design overrides. Missing fields preserve older layouts. */
// Optional surface states and tooltip configuration stored with each element.
final class DesignData {
    static final String[] LABELS = {
        "기본", "호버", "클릭", "비활성"
    };

    static class State {
        String color = "273341", border = "465C71", gradient = "", image = "";
        int radius = 5, opacity = 100, stroke = 1, shadow = 0;

        State copy() {
            State s = new State();
            s.color = color;
            s.border = border;
            s.gradient = gradient;
            s.image = image;
            s.radius = radius;
            s.opacity = opacity;
            s.stroke = stroke;
            s.shadow = shadow;
            return s;
        }
    }

    static class Tip {
        boolean enabled = true;
        String text = "", color = "252932", border = "647B95", titleColor = "E2EFFA", textColor = "B8C9D9", image = "", font = "default", position = "cursor",
            align = "left";
        int radius = 6, opacity = 96, stroke = 1, padding = 6, scale = 100, delay = 0, offsetX = 12, offsetY = 14, shadow = 1;

        Tip copy() {
            Tip t = new Tip();
            t.enabled = enabled;
            t.text = text;
            t.color = color;
            t.border = border;
            t.titleColor = titleColor;
            t.textColor = textColor;
            t.image = image;
            t.font = font;
            t.position = position;
            t.align = align;
            t.radius = radius;
            t.opacity = opacity;
            t.stroke = stroke;
            t.padding = padding;
            t.scale = scale;
            t.delay = delay;
            t.offsetX = offsetX;
            t.offsetY = offsetY;
            t.shadow = shadow;
            return t;
        }
    }

    static int index(boolean hover, boolean pressed, boolean disabled) {
        return disabled ? 3 : pressed ? 2 : hover ? 1 : 0;
    }

    static State state(Element e, int i) {
        return e.designStates == null || i < 0 || i >= e.designStates.length ? null : e.designStates[i];
    }

    static State active(Element e, boolean hover, boolean pressed, boolean disabled) {
        return state(e, index(hover, pressed, disabled));
    }

    static void set(Element e, int i, State s) {
        if (e.designStates == null || e.designStates.length != 4) {
            State[] a = new State[4];
            if (e.designStates != null)
                System.arraycopy(e.designStates, 0, a, 0, Math.min(4, e.designStates.length));
            e.designStates = a;
        }
        e.designStates[i] = s;
    }

    static void copy(Element from, Element to) {
        to.designStates = null;
        for (int i = 0; i < 4; i++) {
            State s = state(from, i);
            if (s != null)
                set(to, i, s.copy());
        }
        to.tooltipDesign = from.tooltipDesign == null ? null : from.tooltipDesign.copy();
    }

    static List<String> refs(Element e) {
        var out = new ArrayList<String>();
        for (int i = 0; i < 4; i++) {
            State s = state(e, i);
            if (s != null && ScrollSkin.png(s.image))
                out.add(s.image);
        }
        if (e.tooltipDesign != null && ScrollSkin.png(e.tooltipDesign.image))
            out.add(e.tooltipDesign.image);
        return out;
    }

    static void rewrite(Element e, Map<String, String> m) {
        for (int i = 0; i < 4; i++) {
            State s = state(e, i);
            if (s != null && m.containsKey(s.image))
                s.image = m.get(s.image);
        }
        if (e.tooltipDesign != null && m.containsKey(e.tooltipDesign.image))
            e.tooltipDesign.image = m.get(e.tooltipDesign.image);
    }
}
