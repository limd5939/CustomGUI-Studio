package dev.customgui;

/** View-only camera. Stored layout coordinates, item identities and actions are never changed. */
final class RuntimeCanvas {
    static final class Settings {
        boolean enabled = false, pan = true, zoom = true, blankDrag = true, controls = true;
        int minZoom = 50, maxZoom = 250, initialZoom = 100;
        int panLimit = 1600, initialX = 0, initialY = 0;

        Settings sanitized() {
            Settings s = new Settings();
            s.enabled = enabled;
            s.pan = pan; s.zoom = zoom; s.blankDrag = blankDrag; s.controls = controls;
            s.minZoom = clamp(minZoom, 25, 400);
            s.maxZoom = clamp(maxZoom, s.minZoom, 400);
            s.initialZoom = clamp(initialZoom, s.minZoom, s.maxZoom);
            s.panLimit = clamp(panLimit, 0, 4096);
            s.initialX = clamp(initialX, -s.panLimit, s.panLimit);
            s.initialY = clamp(initialY, -s.panLimit, s.panLimit);
            return s;
        }
    }

    static int clamp(int n, int low, int high) { return Math.max(low, Math.min(high, n)); }
    static double clamp(double n, double low, double high) { return Math.max(low, Math.min(high, n)); }

    final Settings config;
    double zoom, x, y;
    int dragButton = -1;

    RuntimeCanvas(Settings s) {
        config = (s == null ? new Settings() : s).sanitized();
        reset();
    }

    void reset() {
        zoom = config.enabled ? config.initialZoom / 100.0 : 1;
        x = config.enabled ? config.initialX : 0;
        y = config.enabled ? config.initialY : 0;
        dragButton = -1;
    }

    void limit() {
        x = clamp(x, -config.panLimit, config.panLimit);
        y = clamp(y, -config.panLimit, config.panLimit);
    }

    boolean begin(int button) {
        if (!config.enabled || !config.pan || dragButton != -1) return false;
        dragButton = button;
        return true;
    }

    boolean drag(int button, double dx, double dy, double base) {
        if (dragButton != button || !Double.isFinite(dx) || !Double.isFinite(dy) || base <= 0) return false;
        x += dx / base;
        y += dy / base;
        limit();
        return true;
    }

    boolean release(int button) {
        if (dragButton != button) return false;
        dragButton = -1;
        return true;
    }

    void cancel() { dragButton = -1; }

    /** Preserve the logical point under the pointer except where movement limits clamp it. */
    void zoomAt(double next, double mouseX, double mouseY, double base, int screenW, int screenH,
                int canvasW, int canvasH) {
        if (!config.enabled || !config.zoom || dragButton != -1 || base <= 0 || !Double.isFinite(next)) return;
        double old = zoom;
        next = clamp(next, config.minZoom / 100.0, config.maxZoom / 100.0);
        if (next == old) return;
        double oldLeft = (screenW - canvasW * base * old) / 2 + x * base;
        double oldTop = (screenH - canvasH * base * old) / 2 + y * base;
        double lx = (mouseX - oldLeft) / (base * old);
        double ly = (mouseY - oldTop) / (base * old);
        zoom = next;
        if (config.pan) {
            x = (mouseX - lx * base * next - (screenW - canvasW * base * next) / 2) / base;
            y = (mouseY - ly * base * next - (screenH - canvasH * base * next) / 2) / base;
            limit();
        }
    }
}
