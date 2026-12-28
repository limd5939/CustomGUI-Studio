package dev.customgui;

import java.util.List;

/** Persisted options and deterministic, client-independent transition math. */
final class ElementMotion {
    static final List<String> CURVES = List.of("smooth","linear","easeIn","easeOut","easeInOut");
    static final List<String> CURVE_LABELS = List.of("부드럽게","일정 속도","천천히 시작","천천히 끝","양끝 부드럽게");
    static String easing(String s){return CURVES.contains(s == null ? "" : s)?s:"smooth";}
    static double ease(String curve,double t){
        t=clamp(t,0,1);
        return switch(easing(curve)){
            case "linear" -> t;
            case "easeIn" -> t*t*t;
            case "easeOut" -> 1-Math.pow(1-t,3);
            case "easeInOut" -> t<.5?4*t*t*t:1-Math.pow(-2*t+2,3)/2;
            default -> smooth(t);
        };
    }

    static final List<String> EFFECTS = List.of("none", "up", "down", "left", "right", "zoom", "custom", "fade");
    static final List<String> CONDITIONS = List.of("always", "survival", "creative", "low_health", "holding", "sneaking");
    static final List<String> EFFECT_LABELS = List.of("없음", "아래에서 위로", "위에서 아래로", "오른쪽에서 왼쪽", "왼쪽에서 오른쪽", "확대 등장", "직접 이동 (X/Y)", "페이드");
    static final List<String> CONDITION_LABELS = List.of("항상 표시", "서바이벌", "크리에이티브", "체력 이하", "주 손 아이템", "웅크리기");

    static boolean supports(String type) {
        return type != null && switch (type) {
            case "image", "text", "button", "slot", "quest_slot" -> true;
            default -> false;
        };
    }
    static int clamp(int n, int min, int max) { return Math.max(min, Math.min(max, n)); }
    static double clamp(double n, double min, double max) { return Math.max(min, Math.min(max, n)); }
    static String option(String s, List<String> choices) { return s != null && choices.contains(s) ? s : choices.get(0); }
    static double smooth(double a) { a = clamp(a, 0, 1); return a * a * (3 - 2 * a); }

    static final class Settings {
        String easing = "smooth";
        String effect = "none", condition = "always", heldItem = "minecraft:diamond";
        int duration = 280, delay = 0, distance = 24, hover = 100, press = 100, pulse = 0, period = 1200, health = 50;
        // 0 preserves the legacy effect-dependent starting scale (zoom 72%, otherwise 100%).
        int startScale = 0, offsetX = 0, offsetY = 0;
        boolean fade = false, exit = false, invert = false;
        int initialScale() { return startScale == 0 ? ("zoom".equals(effect) ? 72 : 100) : clamp(startScale, 10, 250); }

        Settings sanitized() {
            Settings s = new Settings();
            s.easing = easing(easing); s.effect = option(effect, EFFECTS); s.condition = option(condition, CONDITIONS);
            s.heldItem = heldItem == null ? "" : heldItem.substring(0, Math.min(heldItem.length(), 128));
            s.duration = clamp(duration, 50, 2000); s.delay = clamp(delay, 0, 3000);
            s.distance = clamp(distance, 0, 2048);
            s.startScale = startScale == 0 ? 0 : clamp(startScale, 10, 250);
            s.offsetX = clamp(offsetX, -2048, 2048); s.offsetY = clamp(offsetY, -2048, 2048); s.fade = fade; s.hover = clamp(hover, 100, 130);
            s.press = clamp(press, 70, 100); s.pulse = clamp(pulse, 0, 15);
            s.period = clamp(period, 300, 5000); s.health = clamp(health, 1, 100);
            s.exit = exit; s.invert = invert;
            return s;
        }

        boolean active() {
            return !"none".equals(option(effect, EFFECTS)) || !"always".equals(option(condition, CONDITIONS))
                || hover > 100 || press < 100 || pulse > 0 || fade || startScale != 0 && startScale != 100;
        }
    }

    record Context(boolean survival, boolean creative, double healthPercent, String held, boolean sneaking) {}
    static boolean allowed(Settings s, Context c) {
        String type = option(s.condition, CONDITIONS);
        if ("always".equals(type)) return true;
        if (c == null) return false;
        boolean result = switch (type) {
            case "survival" -> c.survival;
            case "creative" -> c.creative;
            case "low_health" -> c.healthPercent <= clamp(s.health, 1, 100);
            case "holding" -> s.heldItem != null && !s.heldItem.isBlank() && s.heldItem.equals(c.held);
            case "sneaking" -> c.sneaking;
            default -> true;
        };
        return s.invert ? !result : result;
    }

    record Frame(double dx, double dy, double scale, boolean draw, boolean interactive, double opacity, double angle) {
        Frame(double dx,double dy,double scale,boolean draw,boolean interactive,double opacity){this(dx,dy,scale,draw,interactive,opacity,0);}
        Frame(double dx,double dy,double scale,boolean draw,boolean interactive){this(dx,dy,scale,draw,interactive,1);}

        static final Frame IDENTITY = new Frame(0, 0, 1, true, true);
        double inverseX(double x, double center) { return center + (x - center - dx) / scale; }
        double inverseY(double y, double center) { return center + (y - center - dy) / scale; }
        double[] inverse(double x,double y,double cx,double cy) {
            double a=Math.toRadians(angle), c=Math.cos(a),s=Math.sin(a);
            double u=(x-cx-dx)/scale,v=(y-cy-dy)/scale;
            return new double[]{cx+u*c+v*s,cy-u*s+v*c};
        }
    }

    static final class State {
        private boolean initialized, target;
        private double start, value, reaction = 1;
        private long changed, delayUntil, lastReaction;

        void update(Settings s, boolean show, long now) {
            if (!initialized) {
                initialized = true; target = show; changed = now;
                start = value = show && !transition(s) ? 1 : 0;
                delayUntil = now + (show ? s.delay : 0);
            } else if (target != show) {
                value = progress(s, now);
                start = value; target = show; changed = now;
                delayUntil = now + (show && value <= 0.000001 ? s.delay : 0); // do not delay a mid-transition reversal
            }
            value = progress(s, now);
        }

        private boolean transition(Settings s) {
            return !"none".equals(s.effect) || s.fade || s.initialScale() != 100;
        }

        private double progress(Settings s, long now) {
            if (!transition(s) || !target && !s.exit) return target ? 1 : 0;
            if (now < delayUntil) return start;
            double to = target ? 1 : 0;
            double travel = Math.abs(to - start);
            if (travel < 0.000001) return to;
            double t = (now - Math.max(changed, delayUntil)) / Math.max(1.0, s.duration * travel);
            return start + (to - start) * ease(s.easing,t);
        }

        private Frame geometry(Settings s, double reactionScale, long now) {
            double d = s.distance * (1 - value), x = 0, y = 0, k = s.initialScale() / 100.0 + (1 - s.initialScale() / 100.0) * value;
            switch (s.effect) {
                case "up" -> y = d;
                case "down" -> y = -d;
                case "left" -> x = d;
                case "right" -> x = -d;
                case "custom" -> { x = s.offsetX * (1-value); y = s.offsetY * (1-value); }
                default -> {}
            }
            if (target && value >= .999999 && s.pulse > 0)
                k *= 1 + (s.pulse / 100.0) * (.5 - .5 * Math.cos(2 * Math.PI * (Math.floorMod(Math.max(0, now - delayUntil - (transition(s) ? s.duration : 0)), s.period) / (double)s.period)));
            double alpha = s.fade || "fade".equals(s.effect) ? value : 1;
            return new Frame(x, y, clamp(k * reactionScale, .07, 3.8), value > 0, target && value > 0 && alpha >= .08, alpha);
        }

        Frame base(Settings s, long now) { return geometry(s, 1, now); }

        Frame frame(Settings s, boolean hover, boolean pressed, long now) {
            double wanted = hover && target ? (pressed ? s.press : s.hover) / 100.0 : 1;
            long elapsed = lastReaction == 0 ? 16 : clampMillis(now - lastReaction);
            reaction += (wanted - reaction) * Math.min(1, elapsed / 100.0);
            if (Math.abs(wanted - reaction) < .001) reaction = wanted;
            lastReaction = now;
            return geometry(s, reaction, now);
        }

        private long clampMillis(long n) { return Math.max(0, Math.min(100, n)); }
    }
}
