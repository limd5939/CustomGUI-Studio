package dev.customgui;

import java.io.*;
import javax.imageio.ImageIO;
import java.nio.ByteBuffer;
import java.util.Arrays;

final class PngCheck {
    static final java.util.Map<String, Boolean> checked = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String,
        Boolean>(128, .75f, true)

    {
        protected boolean removeEldestEntry(java.util.Map.Entry<String, Boolean> e) {
            return size() > 128;
        }
    });

    static void validate(String name, byte[] b) throws IOException {
        String key;
        try {
            key = name.substring(name.lastIndexOf('.')) + java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(b));
        } catch (Exception e) {
            throw new IOException(e);
        }
        if (checked.containsKey(key))
            return;
        validateRaw(name, b);
        checked.put(key, true);
    }

    static void validateRaw(String name, byte[] b) throws IOException {
        if (name.endsWith(".mp4")) {
            if (b.length < 16 || ByteBuffer.wrap(b).getInt(4) != 0x66747970)
                throw new IOException("MP4 header error");
            return;
        }
        if (name.endsWith(".gif")) {
            GifData.decode(b);
            return;
        }
        try {
            if (b.length < 33 || !Arrays.equals(Arrays.copyOf(b, 8), new byte[] {
                (byte) 137, 80, 78, 71, 13, 10, 26, 10
            }))
                throw new IOException();
            ByteBuffer h = ByteBuffer.wrap(b);
            if (h.getInt(8) != 13 || h.getInt(12) != 0x49484452)
                throw new IOException();
            int w = h.getInt(16), v = h.getInt(20);
            if (w < 1 || v < 1 || w > 4096 || v > 4096)
                throw new IOException();
            var image = ImageIO.read(new ByteArrayInputStream(b));
            if (image == null || image.getWidth() != w || image.getHeight() != v)
                throw new IOException();
            image.flush();
        } catch (Exception e) {
            throw new IOException("손상된 PNG: " + name, e);
        }
    }
}
