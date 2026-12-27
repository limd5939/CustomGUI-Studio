package dev.customgui;

import java.nio.file.*;
import java.io.*;

final class MediaLimits {
    static long limit(String name) {
        return (name.endsWith(".mp4") ? 256L : 8L) * 1024 * 1024;
    }

    static boolean large(String name, Path p) throws IOException {
        return name.endsWith(".mp4") && Files.size(p) > 8L * 1024 * 1024;
    }

    static void checkVideo(Path p) throws IOException {
        if (!Files.isRegularFile(p) || Files.size(p) > limit(".mp4"))
            throw new IOException("MP4 크기 초과 (256 MiB)");
        try (var in = Files.newInputStream(p)) {
            byte[] h = in.readNBytes(16);
            if (h.length < 16 || java.nio.ByteBuffer.wrap(h).getInt(4) != 0x66747970)
                throw new IOException("MP4 형식 오류");
        }
    }
}
