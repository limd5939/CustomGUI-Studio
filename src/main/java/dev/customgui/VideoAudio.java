package dev.customgui;

import java.nio.file.Path;
import javax.sound.sampled.*;

final class VideoAudio implements AutoCloseable {
    final double offset;
    final Path path;
    final int speed;
    volatile int volume;
    final boolean loop;
    volatile boolean closed, paused, finished;
    volatile long completedFrames;

    synchronized long playedNanos() {
        SourceDataLine l = line;
        return (completedFrames + (l != null && l.isOpen() ? l.getLongFramePosition() : 0)) * 1_000_000_000L / 48000;
    }

    synchronized void pause(boolean value) {
        paused = value;
        SourceDataLine l = line;
        if (l != null && l.isOpen()) {
            if (value)
                l.stop();
            else
                l.start();
        }
        notifyAll();
    }

    synchronized void awaitPlaying() throws InterruptedException {
        while (paused && !closed)
            wait();
    }

    volatile Process process;
    volatile SourceDataLine line;

    VideoAudio(Path path, int speed, int volume, boolean loop, double offset) {
        this.offset = offset;
        this.path = path;
        this.speed = speed;
        this.volume = Math.max(0, Math.min(100, volume));
        this.loop = loop;
        Thread t = new Thread(this::run, "CustomGUI MP4 audio");
        t.setDaemon(true);
        t.start();
    }

    void setVolume(int v) {
        volume = Math.max(0, Math.min(100, v));
    }

    void run() {
        try {
            do {
                if (closed)
                    return;
                Process p = VideoDecoder.audio(path, speed, completedFrames == 0 ? offset : 0);
                process = p;
                if (closed) {
                    p.destroyForcibly();
                    return;
                }
                boolean any = false;
                try (var in = p.getInputStream()) {
                    byte[] b = new byte[3840];
                    int n = in.readNBytes(b, 0, b.length);
                    if (n == 0)
                        return;
                    AudioFormat fmt = new AudioFormat(48000, 16, 2, true, false);
                    SourceDataLine l = AudioSystem.getSourceDataLine(fmt);
                    l.open(fmt, 19200);
                    line = l;
                    if (closed)
                        return;
                    synchronized (this) {
                        if (!paused)
                            l.start();
                    } while (n > 0 && !closed) {
                        awaitPlaying();
                        if (closed)
                            return;
                        n -= n % 4;
                        int gain = volume;
                        for (int i = 0; i < n; i += 2) {
                            int sample = (short)((b[i] & 255) | (b[i + 1] << 8));
                            sample = sample * gain / 100;
                            b[i] = (byte) sample;
                            b[i + 1] = (byte)(sample >> 8);
                        }
                        if (n > 0) {
                            any = true;
                            l.write(b, 0, n);
                        }
                        n = in.readNBytes(b, 0, b.length);
                    }
                    if (!closed) {
                        awaitPlaying();
                        if (!closed)
                            l.drain();
                    }
                } finally {
                    p.destroyForcibly();
                    process = null;
                    SourceDataLine l = line;
                    if (l != null) {
                        synchronized (this) {
                            completedFrames += l.getLongFramePosition();
                            line = null;
                        }
                        l.close();
                    }
                }
                if (!any)
                    return;
            } while (loop && !closed);
        } catch (Exception e) {
            if (!closed)
                System.err.println("CustomGUI MP4 audio: " + e);
        } finally {
            finished = true;
        }
    }

    public void close() {
        synchronized (this) {
            closed = true;
            notifyAll();
        }
        Process p = process;
        if (p != null)
            p.destroyForcibly();
        SourceDataLine l = line;
        if (l != null) {
            l.stop();
            l.flush();
            l.close();
        }
    }
}
