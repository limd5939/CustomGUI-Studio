package dev.customgui;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;

/** Bounded server layout snapshots. Media is independently content-addressed. */
final class HistoryStore {
    static final int LIMIT = 20, MAX_BYTES = 4 * 1024 * 1024;
    record Entry(String id, long time, long bytes, String reason) {}
    record Listing(String revision, List<Entry> entries) {}

    private static void check(String name) throws IOException {
        if (name == null || !name.matches("[\\p{L}\\p{N}_-]{1,64}"))
            throw new IOException("GUI 이름 오류");
    }
    private static Path target(Path root, String name) throws IOException {
        check(name);
        return root.resolve("layouts").resolve(name + ".json");
    }
    private static Path folder(Path root, String name) throws IOException {
        check(name);
        return root.resolve("backups").resolve("history").resolve(name);
    }
    private static final Pattern NEW_ID = Pattern.compile("[0-9]{1,19}-[0-9a-f-]{36}-(save|restore|delete)\\.json");
    private static Pattern legacy(String name) {
        return Pattern.compile(Pattern.quote(name) + "-(sync|deleted)--?[0-9]+\\.json");
    }
    private static byte[] readFile(Path p) throws IOException {
        if (!Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) || Files.size(p) > MAX_BYTES)
            throw new IOException("저장본 없음 또는 크기 초과");
        try (var in = Files.newInputStream(p)) {
            byte[] data = in.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) throw new IOException("저장본 크기 초과");
            return data;
        }
    }
    private static byte[] current(Path p) throws IOException {
        return Files.exists(p, LinkOption.NOFOLLOW_LINKS) ? readFile(p) : null;
    }
    static String hash(byte[] data) {
        if (data == null) return "missing";
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static void write(Path path, byte[] data) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(), "history-", ".tmp");
        try {
            Files.write(tmp, data);
            try { Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
    }
    private static void snapshot(Path root, String name, byte[] data, String kind) throws IOException {
        write(folder(root,name).resolve(System.currentTimeMillis()+"-"+UUID.randomUUID()+"-"+kind+".json"), data);
    }
    private static List<Entry> entries(Path dir, Pattern pattern, String prefix) throws IOException {
        var result = new ArrayList<Entry>();
        if (!Files.isDirectory(dir)) return result;
        try (var files = Files.list(dir)) {
            for (Path p : files.toList()) {
                var match = pattern.matcher(p.getFileName().toString());
                if (!match.matches() || !Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) continue;
                long bytes = Files.size(p);
                if (bytes > MAX_BYTES) continue;
                String kind = switch (match.group(1)) { case "sync" -> "save"; case "deleted" -> "delete"; default -> match.group(1); };
                result.add(new Entry(prefix+p.getFileName(), Files.getLastModifiedTime(p).toMillis(), bytes, kind));
            }
        }
        result.sort(Comparator.comparingLong(Entry::time).reversed().thenComparing(Entry::id));
        return result;
    }
    static synchronized Listing list(Path root, String name) throws IOException {
        String rev = hash(current(target(root,name)));
        var items = entries(folder(root,name), NEW_ID, "new:");
        items.addAll(entries(root.resolve("backups"),legacy(name),"old:"));
        items.sort(Comparator.comparingLong(Entry::time).reversed().thenComparing(Entry::id));
        return new Listing(rev, List.copyOf(items.subList(0,Math.min(LIMIT,items.size()))));
    }
    static synchronized byte[] read(Path root, String name, String id) throws IOException {
        check(name);
        if (id == null || id.length() > 200) throw new IOException("이력 ID 오류");
        if (id.startsWith("new:") && NEW_ID.matcher(id.substring(4)).matches())
            return readFile(folder(root,name).resolve(id.substring(4)));
        if (id.startsWith("old:") && legacy(name).matcher(id.substring(4)).matches())
            return readFile(root.resolve("backups").resolve(id.substring(4)));
        throw new IOException("이력 ID 오류");
    }
    private static void prune(Path root, String name) {
        try {
            var entries = entries(folder(root,name),NEW_ID,"new:");
            for (int i=LIMIT;i<entries.size();i++)
                Files.deleteIfExists(folder(root,name).resolve(entries.get(i).id().substring(4)));
        } catch (IOException ignored) { /* Retention is best effort; never discard a valid layout. */ }
    }
    static synchronized String currentRevision(Path root, String name) throws IOException {
        return hash(current(target(root,name)));
    }
    static boolean validRevision(String revision) {
        return revision != null && (revision.equals("missing") || revision.matches("[a-f0-9]{64}"));
    }
    /** Compare-and-swap at commit time, including new GUI creation. Never overwrite a newer edit. */
    static synchronized String publish(Path root, String name, byte[] next, String expected) throws IOException {
        if (next == null || next.length > MAX_BYTES || !validRevision(expected)) throw new IOException("저장 요청 오류");
        Path p = target(root,name);
        byte[] previous = current(p);
        if (!hash(previous).equals(expected))
            throw new IOException("다른 작업자가 GUI를 변경했습니다. 서버 최신본을 다시 열거나 로컬 복사본을 다른 이름으로 저장하세요.");
        if (!Arrays.equals(previous,next)) {
            if (previous != null) snapshot(root,name,previous,"save");
            write(p,next);
            prune(root,name);
        }
        return hash(next);
    }
    static synchronized boolean replace(Path root, String name, byte[] next, String expected) throws IOException {
        if (next == null || next.length > MAX_BYTES) throw new IOException("GUI 크기 초과");
        Path p = target(root,name);
        byte[] previous = current(p);
        if (expected != null && (previous == null || !hash(previous).equals(expected)))
            throw new IOException("현재 GUI가 변경되었습니다. 이력을 새로고침하세요.");
        if (Arrays.equals(previous,next)) return false;
        if (previous != null) snapshot(root,name,previous,expected == null ? "save" : "restore");
        write(p,next);
        prune(root,name);
        return true;
    }
    static synchronized void delete(Path root, String name) throws IOException {
        Path p = target(root,name);
        byte[] previous = current(p);
        if (previous != null) {
            snapshot(root,name,previous,"delete");
            Files.delete(p);
            prune(root,name);
        }
    }
}
