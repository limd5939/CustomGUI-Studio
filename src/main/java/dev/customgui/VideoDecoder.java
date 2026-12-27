package dev.customgui;

import java.io.*;
import java.nio.file.*;
import java.util.*;

final class VideoDecoder {
    static final int W = 640, H = 360, FPS = 30;

    static Process open(Path path, boolean thumb) throws IOException {
        return open(path, thumb, W, H, FPS);
    }

    static Process open(Path path, boolean thumb, int w, int h, int fps) throws IOException {
        return open(path, thumb, w, h, fps, 0);
    }

    static Process open(Path path, boolean thumb, int w, int h, int fps, double offset) throws IOException {
        String exe = BundledFFmpeg.resolve();
        var args = new ArrayList<>(List.of(exe, "-nostdin", "-hide_banner", "-loglevel", "error", "-protocol_whitelist",
            "file,pipe", "-threads", "2", "-ss", Double.toString(offset), "-f", "mov", "-i", path.toAbsolutePath().toString(),
            "-map", "0:v:0", "-an", "-sn", "-dn", "-filter_threads", "1", "-vf", "fps=" + fps + ",scale=" + w + ":" + h + ":flags=bicubic:force_original_aspect_ratio=decrease,pad=" + w + ":" + h + ":(ow-iw)/2:(oh-ih)/2",
            "-pix_fmt", "rgba", "-threads", "1"));
        if (thumb)
            args.addAll(List.of("-frames:v", "1"));
        args.addAll(List.of("-f", "rawvideo", "pipe:1"));
        return new ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    }

    static Process audio(Path path, int speed) throws IOException {
        return audio(path, speed, 0);
    }

    static Process audio(Path path, int speed, double offset) throws IOException {
        String exe = BundledFFmpeg.resolve();
        double rate = Math.max(25, Math.min(100, speed)) / 100.0;
        String filter = rate < 0.5 ? "atempo=0.5,atempo=" + (rate * 2) : "atempo=" + rate;
        return new ProcessBuilder(exe, "-nostdin", "-hide_banner", "-loglevel", "error", "-protocol_whitelist", "file,pipe",
            "-threads", "1", "-ss", Double.toString(offset), "-f", "mov", "-i", path.toAbsolutePath().toString(), "-map",
            "0:a:0", "-vn", "-sn", "-dn", "-af", filter, "-ac", "2", "-ar", "48000", "-f", "s16le", "pipe:1").redirectError(ProcessBuilder.Redirect.DISCARD).start();
    }

    static byte[] frame(InputStream in) throws IOException {
        return frame(in, W, H);
    }

    static byte[] frame(InputStream in, int w, int h) throws IOException {
        byte[] b = in.readNBytes(w * h * 4);
        return b.length == w * h * 4 ? b : null;
    }

    static byte[] thumbnail(Path p) throws IOException {
        Process proc = open(p, true);
        try {
            byte[] b = frame(proc.getInputStream());
            if (b == null)
                throw new IOException("MP4 디코딩 실패");
            return b;
        } finally {
            proc.destroyForcibly();
        }
    }
}
