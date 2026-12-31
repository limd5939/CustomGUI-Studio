package dev.customgui;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Prefer recent, already-addressed media so repeated opens do not recopy aliases first. */
final class CacheInventoryOrder {
    private CacheInventoryOrder() {}
    static final int SCAN_LIMIT = 1000;
    static final int ADVERTISE_LIMIT = 300;
    private record Candidate(Path path, boolean canonical, long modified) {}
    static List<Path> candidates(Path dir) throws IOException {
        var result = new ArrayList<Candidate>();
        try (var list = Files.list(dir)) {
            var it = list.iterator();
            int scanned = 0;
            while (it.hasNext() && scanned++ < SCAN_LIMIT) {
                Path path = it.next();
                String name = path.getFileName().toString();
                if (!name.matches("[\\p{L}\\p{N}_. -]{1,128}\\.(png|gif|mp4)") || name.contains("..")) continue;
                try {
                    BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (attrs.isRegularFile() && attrs.size() <= MediaLimits.limit(name))
                        result.add(new Candidate(path, AssetNames.internal(name), attrs.lastModifiedTime().toMillis()));
                } catch (IOException ignored) {}
            }
        }
        result.sort(Comparator.comparing(Candidate::canonical).reversed()
            .thenComparing(Comparator.comparingLong(Candidate::modified).reversed())
            .thenComparing(c -> c.path().getFileName().toString()));
        return result.stream().map(Candidate::path).toList();
    }
}
