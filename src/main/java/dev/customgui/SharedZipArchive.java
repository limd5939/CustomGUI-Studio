package dev.customgui;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

/** Bounded ZIP reader. Never writes a filesystem entry and never follows archived paths. */
final class SharedZipArchive {
    static final int ENTRY_LIMIT = 8 * 1024 * 1024;
    static final int TOTAL_LIMIT = 32 * 1024 * 1024;
    static final int MAX_ENTRIES = 128;

    record Archive(byte[] layout, Map<String, byte[]> assets, int ignored) {}

    static Archive read(InputStream source) throws IOException {
        byte[] layout = null;
        var assets = new LinkedHashMap<String, byte[]>();
        var names = new HashSet<String>();
        long total = 0;
        int ignored = 0;
        try (var z = new ZipInputStream(source, StandardCharsets.UTF_8)) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                String name = e.getName();
                if (!safeName(name) || !names.add(name.toLowerCase(Locale.ROOT)) || names.size() > MAX_ENTRIES)
                    throw new IOException("ZIP 경로, 중복 또는 항목 수 오류");
                if (e.getSize() > ENTRY_LIMIT)
                    throw new IOException("ZIP 항목 크기 초과");
                byte[] data = z.readNBytes(ENTRY_LIMIT + 1);
                total += data.length;
                if (data.length > ENTRY_LIMIT || total > TOTAL_LIMIT)
                    throw new IOException("ZIP 압축 해제 크기 초과");
                if (e.isDirectory()) {
                    if (data.length != 0) throw new IOException("잘못된 ZIP 폴더");
                } else if ("layout.json".equals(name))
                    layout = data;
                else if (name.startsWith("textures/")) {
                    String f = name.substring("textures/".length());
                    if (!f.matches("[\\p{L}\\p{N}_. -]{1,128}\\.(png|gif|mp4)") || f.contains(".."))
                        throw new IOException("잘못된 미디어 파일 이름");
                    assets.put(f, data);
                } else ignored++;
                z.closeEntry();
            }
        }
        if (layout == null || layout.length == 0) throw new IOException("layout.json 누락");
        return new Archive(layout, Collections.unmodifiableMap(assets), ignored);
    }

    static boolean safeName(String name) {
        if (name == null || name.isBlank() || name.length() > 256 || name.startsWith("/") || name.contains("\\")
                || name.contains(":") || name.chars().anyMatch(Character::isISOControl)) return false;
        String path = name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        for (String part : path.split("/", -1))
            if (part.isBlank() || part.equals(".") || part.equals("..")) return false;
        return true;
    }
}
