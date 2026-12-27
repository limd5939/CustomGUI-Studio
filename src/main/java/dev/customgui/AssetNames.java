package dev.customgui;

import java.nio.file.*;
import java.util.*;
import java.security.*;
import java.io.*;

final class AssetNames {
    static boolean internal(String n) {
        return n.matches("[a-f0-9]{64}\\.(png|gif|mp4)");
    }

    static List<String> visible(Path dir, List<String> names) {
        Set<String> internalNames = new HashSet<>(), duplicates = new HashSet<>();
        for (String n : names)
            if (internal(n))
                internalNames.add(n);
        if (internalNames.isEmpty())
            return names;
        for (String n : names)
            if (!internal(n))
                try {
                    Path p = dir.resolve(n);
                    if (Files.size(p) > 8 * 1024 * 1024)
                        continue;
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    try (InputStream in = Files.newInputStream(p)) {
                        byte[] buf = new byte[8192];
                        int k;
                        while ((k = in.read(buf)) != - 1)
                            md.update(buf, 0, k);
                    }
                    String hash = HexFormat.of().formatHex(md.digest()) + n.substring(n.length() - 4);
                    if (internalNames.contains(hash) && Files.mismatch(p, dir.resolve(hash)) == - 1)
                        duplicates.add(hash);
                } catch (Exception ignored) {}
        return names.stream().filter(n -> !duplicates.contains(n)).toList();
    }
}
