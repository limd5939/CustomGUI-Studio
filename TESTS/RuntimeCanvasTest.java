package dev.customgui;

public final class RuntimeCanvasTest {
    static void check(boolean condition) {
        if (!condition) throw new AssertionError("camera invariant");
    }
    static void close(double a, double b) { check(Math.abs(a - b) < .00001); }
    public static void main(String[] args) {
        var cfg = new RuntimeCanvas.Settings();
        var off = new RuntimeCanvas(cfg);
        close(off.zoom, 1);
        check(!off.begin(0));
        off.zoomAt(2, 40, 30, 1, 800, 600, 500, 400);
        close(off.zoom, 1);
        cfg.enabled = true;
        cfg.panLimit = 1000;
        cfg.initialX = 12;
        cfg.initialY = -5;
        var view = new RuntimeCanvas(cfg);
        close(view.x, 12);
        close(view.y, -5);
        double pX = 420, pY = 270, base = .5;
        double lx = (pX - ((800 - 500 * base * view.zoom) / 2 + view.x * base)) / (base * view.zoom);
        double ly = (pY - ((600 - 400 * base * view.zoom) / 2 + view.y * base)) / (base * view.zoom);
        view.zoomAt(2, pX, pY, base, 800, 600, 500, 400);
        close(pX, (800 - 500 * base * view.zoom) / 2 + view.x * base + lx * view.zoom * base);
        close(pY, (600 - 400 * base * view.zoom) / 2 + view.y * base + ly * view.zoom * base);
        view.zoomAt(99, pX, pY, base, 800, 600, 500, 400);
        close(view.zoom, 2.5);
        view.zoomAt(.01, pX, pY, base, 800, 600, 500, 400);
        close(view.zoom, .5);
        check(view.begin(2));
        check(!view.begin(0));
        check(!view.drag(0, 20, 20, base));
        check(view.drag(2, 100000, -100000, base));
        close(view.x, 1000); close(view.y, -1000);
        check(view.release(2));
        view.reset();
        close(view.zoom, 1); close(view.x, 12); close(view.y, -5);
        cfg.pan = false;
        view = new RuntimeCanvas(cfg);
        check(!view.begin(2));
        view.zoomAt(2, pX, pY, base, 800, 600, 500, 400);
        close(view.x, 12); close(view.y, -5);
        cfg.minZoom = -30; cfg.maxZoom = 999; cfg.panLimit = -9; cfg.initialX = Integer.MAX_VALUE;
        var fixed = cfg.sanitized();
        check(fixed.minZoom == 25 && fixed.maxZoom == 400 && fixed.panLimit == 0 && fixed.initialX == 0);
        System.out.println("RuntimeCanvas: PASS");
    }
}
