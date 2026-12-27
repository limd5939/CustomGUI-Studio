package dev.customgui;

import java.io.*;
import java.nio.file.*;
import java.util.Locale;
import java.security.*;
import java.util.HexFormat;

final class BundledFFmpeg {
    static final String HASH = "e0bba614aa6680232c41e6f908b39147f07dea0b3c2ab2227a19f0187c45eda4";

    static synchronized String resolve() throws IOException {
        boolean win = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
        Path local = Path.of("ffmpeg", win ? "ffmpeg.exe" : "ffmpeg");
        if (Files.isRegularFile(local))
            return local.toAbsolutePath().toString();
        String arch = System.getProperty("os.arch");
        if (!win || !(arch.equalsIgnoreCase("amd64") || arch.equalsIgnoreCase("x86_64")))
            return "ffmpeg";
        try (InputStream in = BundledFFmpeg.class.getResourceAsStream("/customgui-bin/ffmpeg.exe")) {
            if (in == null)
                return "ffmpeg";
            Files.createDirectories(local.getParent());
            Path tmp = Files.createTempFile(local.getParent(), "ffmpeg-", ".tmp");
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                try (var out = Files.newOutputStream(tmp); var digest = new DigestInputStream(in, md)) {
                    digest.transferTo(out);
                }
                if (!HASH.equals(HexFormat.of().formatHex(md.digest())))
                    throw new IOException("FFmpeg checksum mismatch");
                try {
                    Files.move(tmp, local, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, local);
                }
                return local.toAbsolutePath().toString();
            } catch (NoSuchAlgorithmException e) {
                throw new IOException(e);
            } finally {
                Files.deleteIfExists(tmp);
            }
        }
    }
}
