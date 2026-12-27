package dev.customgui;

final class Playback {
    private java.lang.ref.WeakReference<Object> screen = new java.lang.ref.WeakReference<>(null);
    private long start;

    long time(Object current, boolean auto, boolean loop, int speed, long duration) {
        long now = System.nanoTime();
        if (screen.get() != current) {
            screen = new java.lang.ref.WeakReference<>(current);
            start = now;
        }
        if (!auto || duration <= 0)
            return 0;
        long t = (long)((now - start) / 1_000_000.0 * Math.max(25, Math.min(200, speed)) / 100.0);
        return loop ? t % duration : Math.min(t, duration - 1);
    }
}
