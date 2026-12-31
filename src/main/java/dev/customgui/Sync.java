package dev.customgui;

import com.google.gson.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Supplier;
import java.util.zip.*;

// Forge transport, layout validation, content-addressed media transfer and server dispatch.
final class Sync {
    static final int CHUNK = 24000, MAX = 300 * 1024 * 1024;
    static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(new ResourceLocation("customgui", "sync"), () -> "103",
        "103"::equals, "103"::equals);

    record Packet(int kind, String name, int index, int count, byte[] data) {}

    static void init() {
        NET.registerMessage(0, Packet.class, (p, b) -> {
            b.writeVarInt(p.kind);
            b.writeUtf(p.name, 64);
            b.writeVarInt(p.index);
            b.writeVarInt(p.count);
            b.writeByteArray(p.data);
        }, b -> new Packet(b.readVarInt(), b.readUtf(64), b.readVarInt(), b.readVarInt(), b.readByteArray(CHUNK)), Sync::handle);
    }

    static void handle(Packet p, Supplier<NetworkEvent.Context> supplier) {
        var c = supplier.get();
        c.enqueueWork(() -> {
            if (c.getDirection() == NetworkDirection.PLAY_TO_SERVER) {
                var s = c.getSender();
                if (s != null)
                    server(s, p);
            } else if (c.getDirection() == NetworkDirection.PLAY_TO_CLIENT)
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSync.receive(p, c.getNetworkManager()));
        });
        c.setPacketHandled(true);
    }

    static void name(String n) throws IOException {
        if (!n.matches("[\\p{L}\\p{N}_-]{1,64}"))
            throw new IOException("GUI 이름 오류");
    }

    static void png(String n) throws IOException {
        if (!n.matches("[\\p{L}\\p{N}_. -]{1,128}\\.(png|gif|mp4)") || n.contains(".."))
            throw new IOException("미디어 파일 이름 오류");
    }

    static List<JsonObject> designObjects(JsonObject e) throws IOException {
        var result = new ArrayList<JsonObject>();
        if (e.has("designStates") && !e.get("designStates").isJsonNull()) {
            if (!e.get("designStates").isJsonArray() || e.getAsJsonArray("designStates").size() > 4)
                throw new IOException("디자인 상태 오류");
            for (var d : e.getAsJsonArray("designStates"))
                if (!d.isJsonNull()) {
                    if (!d.isJsonObject())
                        throw new IOException("디자인 상태 오류");
                    result.add(d.getAsJsonObject());
                }
        }
        if (e.has("tooltipDesign") && !e.get("tooltipDesign").isJsonNull()) {
            if (!e.get("tooltipDesign").isJsonObject())
                throw new IOException("툴팁 오류");
            result.add(e.getAsJsonObject("tooltipDesign"));
        }
        return result;
    }

    static Set<String> refs(JsonObject l) throws IOException {
        Set<String> r = new LinkedHashSet<>();
        var a = l.getAsJsonArray("elements");
        if (a == null || a.size() > 500)
            throw new IOException("요소 오류");
        for (var v : a) {
            var e = v.getAsJsonObject();
            String t = e.get("type").getAsString();
            if (!List.of("image", "button", "slot", "text", "slider", "scroll", "quest_slot", "inventory", "player_model").contains(t))
                throw new IOException("요소 종류 오류");
            if (t.equals("image"))
                r.add(e.get("value").getAsString());
            if (List.of("button", "slider").contains(t))
                for (String k : List.of("normalImage", "hoverImage", "pressedImage", "playingImage", "pausedImage", "playingHover",
                    "pausedHover", "sliderFill", "sliderKnob"))
                    if (e.has(k) && !e.get(k).getAsString().isBlank())
                        r.add(e.get(k).getAsString());
            if (t.equals("scroll"))
                for (String k : List.of("scrollBackgroundImage", "scrollTrackImage", "scrollThumbImage"))
                    if (e.has(k) && !e.get(k).isJsonNull() && !e.get(k).getAsString().isBlank()) {
                        String f = e.get(k).getAsString();
                        if (!f.endsWith(".png"))
                            throw new IOException("스크롤 이미지는 PNG만 지원합니다");
                        r.add(f);
                    }
            for (var d : designObjects(e)) {
                if (d.has("image") && !d.get("image").isJsonNull()) {
                    String f = d.get("image").getAsString();
                    if (!f.isBlank()) {
                        if (!f.endsWith(".png"))
                            throw new IOException("디자인 PNG만 지원");
                        r.add(f);
                    }
                }
            }
        }
        for (String f : r)
            png(f);
        if (r.size() > 126)
            throw new IOException("이미지 수 초과");
        return r;
    }

    static final java.util.concurrent.ExecutorService IO = java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "CustomGUI sync");
        t.setDaemon(true);
        return t;
    });
    static final String HASH_NAME = "[a-f0-9]{64}\\.(png|gif|mp4)";
    static final Map<Path, Stamp> hashes = new java.util.concurrent.ConcurrentHashMap<>();

    record Stamp(long size, java.nio.file.attribute.FileTime time, String hash) {}

    static String cachedHash(Path p) throws Exception {
        p = p.toAbsolutePath().normalize();
        long size = Files.size(p);
        var time = Files.getLastModifiedTime(p);
        var old = hashes.get(p);
        if (old != null && old.size == size && old.time.equals(time))
            return old.hash;
        String h = hash(p);
        if (Files.size(p) == size && Files.getLastModifiedTime(p).equals(time)) {
            if (hashes.size() > 4096)
                hashes.clear();
            hashes.put(p, new Stamp(size, time, h));
        } else {
            hashes.remove(p);
            throw new IOException("미디어 파일이 변경되었습니다: " + p.getFileName());
        }
        return h;
    }

    static String canonical(Path p, String n) throws Exception {
        return cachedHash(p) + n.substring(n.length() - 4);
    }

    static Set<String> inventory(Path root) throws Exception {
        Set<String> result = new LinkedHashSet<>();
        Path dir = root.resolve("textures");
        Files.createDirectories(dir);
        for (Path p : CacheInventoryOrder.candidates(dir)) {
            String n = p.getFileName().toString();
            try {
                png(n);
                if (Files.size(p) > MediaLimits.limit(n)) continue;
                String h = canonical(p, n);
                if (AssetNames.internal(n) && !n.equals(h)) continue;
                Path target = dir.resolve(h);
                // Do not silently repair a corrupt cache with unverified bytes.
                if (!p.equals(target) && (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) || !canonical(target, h).equals(h))) {
                    validate(n, p);
                    Path tmp = Files.createTempFile(dir, "cache-", ".tmp");
                    try {
                        Files.copy(p, tmp, StandardCopyOption.REPLACE_EXISTING);
                        if (!hash(tmp).concat(n.substring(n.length() - 4)).equals(h)) continue;
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                        hashes.remove(target.toAbsolutePath().normalize());
                    } finally {
                        Files.deleteIfExists(tmp);
                    }
                }
                if (Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) && canonical(target, h).equals(h))
                    result.add(h);
            } catch (Exception ignored) {}
            if (result.size() >= CacheInventoryOrder.ADVERTISE_LIMIT) break;
        }
        return result;
    }

    static byte[] encode(Set<String> names) {
        return String.join("\n", names).getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    static Set<String> decode(byte[] bytes) throws IOException {
        Set<String> out = new HashSet<>();
        for (String n : new String(bytes, java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
            if (n.isEmpty())
                continue;
            if (!n.matches(HASH_NAME) || out.size() >= 300)
                throw new IOException("캐시 목록 오류");
            out.add(n);
        }
        return out;
    }

    static Path pack(Path root, String n, Set<String> known) throws Exception {
        return pack(root, n, known, false);
    }

    static Path pack(Path root, String n, Set<String> known, boolean preload) throws Exception {
        return pack(root, n, known, preload, null);
    }

    static Path pack(Path root, String n, Set<String> known, boolean preload, JsonObject runtime) throws Exception {
        name(n);
        var l = runtime;
        if (l == null) {
            Path f = root.resolve("layouts").resolve(n + ".json");
            if (!Files.isRegularFile(f) || Files.size(f) > 4 * 1024 * 1024)
                throw new IOException("GUI 없음 또는 크기 초과");
            l = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            l.remove("dynamicSnapshots");
            l.remove("dynamicToken");
        }
        if (preload) {
            JsonArray selected = new JsonArray();
            for (var v : l.getAsJsonArray("elements")) {
                var e = v.getAsJsonObject();
                if (selected(e))
                    selected.add(e);
            }
            l.add("elements", selected);
        }
        Map<String, Path> assets = new LinkedHashMap<>();
        Map<String, String> mapping = new HashMap<>();
        long total = 0;
        for (String x : refs(l)) {
            Path p = root.resolve("textures").resolve(x);
            long size = Files.size(p);
            if (size > MediaLimits.limit(x))
                throw new IOException("크기 초과: " + x);
            String h = canonical(p, x);
            mapping.put(x, h);
            if (!known.contains(h) && !assets.containsKey(h)) {
                validate(x, p);
                assets.put(h, p);
                total += size;
            }
        }
        rewrite(l, mapping);
        byte[] json = l.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (json.length > 4 * 1024 * 1024 || total + json.length > MAX - 1024 * 1024)
            throw new IOException("전송 크기 초과");
        Path out = Files.createTempFile("cgui-send-", ".zip");
        try {
            try (var z = new ZipOutputStream(Files.newOutputStream(out))) {
                z.setLevel(0);
                z.putNextEntry(new ZipEntry("layout.json"));
                z.write(json);
                z.closeEntry();
                for (var e : assets.entrySet()) {
                    z.putNextEntry(new ZipEntry("textures/" + e.getKey()));
                    Files.copy(e.getValue(), z);
                    z.closeEntry();
                }
            }
            return out;
        } catch (Exception e) {
            Files.deleteIfExists(out);
            throw e;
        }
    }

    static boolean selected(JsonObject e) {
        return e.has("mediaPreload") && e.get("mediaPreload").getAsBoolean() && e.get("type").getAsString().equals("image") && e.get("value").getAsString().endsWith(".mp4");
    }

    static final Set<UUID> preBusy = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    static final java.util.concurrent.ExecutorService PRE_IO = java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "CustomGUI preload");
        t.setDaemon(true);
        return t;
    });

    static int priority(Path f) {
        try {
            if (Files.size(f) > 4 * 1024 * 1024)
                return - 1;
            int best = - 1;
            for (var v : JsonParser.parseString(Files.readString(f)).getAsJsonObject().getAsJsonArray("elements")) {
                var e = v.getAsJsonObject();
                if (selected(e))
                    best = Math.max(best, e.has("mediaPriority") ? Math.max(0, Math.min(2, e.get("mediaPriority").getAsInt())) : 1);
            }
            return best;
        } catch (Exception ex) {
            return - 1;
        }
    }

    static int preloadRate(Path root) {
        try {
            Path f = root.resolve("preload-kib.txt");
            if (!Files.exists(f))
                return 4096;
            return Math.max(128, Math.min(32768, Integer.parseInt(Files.readString(f).trim())));
        } catch (Exception ex) {
            return 4096;
        }
    }

    static void preload(ServerPlayer s, Set<String> known) {
        Path root = ServerEconomy.root(s);
        UUID id = s.getUUID();
        if (!preBusy.add(id))
            return;
        LOG.info("[CustomGUI] Preload request: {} cache entries", known.size());
        PRE_IO.execute(() -> {
            int sent = 0, failed = 0;
            try {
                Path dir = root.resolve("layouts");
                LOG.info("[CustomGUI] Preload scan: {}", dir.toAbsolutePath());
                if (Files.isDirectory(dir))
                    try (var files = Files.list(dir)) {
                        for (Path f : files.filter(Files::isRegularFile).filter(f -> f.toString().endsWith(".json")).limit(500).sorted(Comparator.comparingInt(Sync::priority).reversed()).toList()) {
                            if (s.hasDisconnected())
                                break;
                            String n = f.getFileName().toString();
                            if (!n.endsWith(".json"))
                                continue;
                            n = n.substring(0, n.length() - 5);
                            try {
                                name(n);
                                if (Files.size(f) > 4 * 1024 * 1024)
                                    continue;
                                var l = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
                                boolean any = false;
                                for (var v : l.getAsJsonArray("elements")) {
                                    var e = v.getAsJsonObject();
                                    if (selected(e)) {
                                        any = true;
                                        String x = e.get("value").getAsString();
                                        png(x);
                                        LOG.info("[CustomGUI] Preload {} / {} cache={}", n, x, known.contains(canonical(root.resolve("textures").resolve(x),
                                            x)));
                                    }
                                }
                                if (!any)
                                    continue;
                                Path payload = pack(root, n, known, true);
                                sendFile(19, n, payload, preloadRate(root), q -> {
                                    if (s.hasDisconnected())
                                        throw new IllegalStateException("disconnected");
                                    NET.send(PacketDistributor.PLAYER.with(() -> s), q);
                                });
                                sent++;
                                for (var v : l.getAsJsonArray("elements")) {
                                    var e = v.getAsJsonObject();
                                    if (selected(e)) {
                                        String x = e.get("value").getAsString();
                                        png(x);
                                        known.add(canonical(root.resolve("textures").resolve(x), x));
                                    }
                                }
                            } catch (Exception ex) {
                                failed++;
                                LOG.warn("[CustomGUI] Preload failed: " + n, ex);
                            }
                        }
                    }
            } catch (Exception ex) {
                failed++;
                LOG.warn("[CustomGUI] Preload scan failed", ex);
            } finally {
                preBusy.remove(id);
                LOG.info("[CustomGUI] Preload finished: sent={}, failed={}", sent, failed);
                if (!s.hasDisconnected())
                    NET.send(PacketDistributor.PLAYER.with(() -> s), new Packet(20, "preload", failed, 0, new byte[0]));
            }
        });
    }

    static void rewrite(JsonObject l, Map<String, String> mapping) throws IOException {
        for (var v : l.getAsJsonArray("elements")) {
            var e = v.getAsJsonObject();
            if (e.get("type").getAsString().equals("image")) {
                String old = e.get("value").getAsString();
                if (!AssetNames.internal(old))
                    e.addProperty("assetName", old);
                e.addProperty("value", mapping.get(old));
            }
            if (List.of("button", "slider").contains(e.get("type").getAsString()))
                for (String k : List.of("normalImage", "hoverImage", "pressedImage", "playingImage", "pausedImage", "playingHover",
                    "pausedHover", "sliderFill", "sliderKnob"))
                    if (e.has(k) && mapping.containsKey(e.get(k).getAsString()))
                        e.addProperty(k, mapping.get(e.get(k).getAsString()));
            if ("scroll".equals(e.get("type").getAsString()))
                for (String k : List.of("scrollBackgroundImage", "scrollTrackImage", "scrollThumbImage"))
                    if (e.has(k) && !e.get(k).isJsonNull() && mapping.containsKey(e.get(k).getAsString()))
                        e.addProperty(k, mapping.get(e.get(k).getAsString()));
            for (var d : designObjects(e))
                if (d.has("image") && !d.get("image").isJsonNull() && mapping.containsKey(d.get("image").getAsString()))
                    d.addProperty("image", mapping.get(d.get("image").getAsString()));
        }
    }

    static void validate(String n, Path p) throws IOException {
        if (n.endsWith(".mp4"))
            MediaLimits.checkVideo(p);
        else
            PngCheck.validate(n, Files.readAllBytes(p));
    }

    static String hash(Path p) throws Exception {
        var md = java.security.MessageDigest.getInstance("SHA-256");
        try (var in = Files.newInputStream(p)) {
            byte[] b = new byte[65536];
            int k;
            while ((k = in.read(b)) != - 1)
                md.update(b, 0, k);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    static void atomic(Path p, byte[] b) throws IOException {
        Files.createDirectories(p.getParent());
        Path t = Files.createTempFile(p.getParent(), "sync", ".tmp");
        try {
            Files.write(t, b);
            try {
                Files.move(t, p, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(t, p, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(t);
        }
    }

    static JsonObject unpack(Path root, String n, Path data, boolean publish) throws Exception {
        return unpack(root, n, data, publish, null);
    }
    static JsonObject unpack(Path root, String n, Path data, boolean publish, String expectedRevision) throws Exception {
        Path dir = null;
        try {
            name(n);
            dir = Files.createTempDirectory("cgui-unpack-");
            byte[] json = null;
            Map<String, Path> assets = new LinkedHashMap<>();
            long total = 0;
            int entries = 0;
            try (var z = new ZipInputStream(Files.newInputStream(data))) {
                ZipEntry e;
                while ((e = z.getNextEntry()) != null) {
                    if (++ entries > 127)
                        throw new IOException("항목 초과");
                    String k = e.getName();
                    if (k.equals("layout.json") && json == null) {
                        json = z.readNBytes(4 * 1024 * 1024 + 1);
                        if (json.length > 4 * 1024 * 1024)
                            throw new IOException("GUI 크기 초과");
                        total += json.length;
                    } else if (k.startsWith("textures/")) {
                        String f = k.substring(9);
                        png(f);
                        Path p = dir.resolve(f);
                        if (assets.putIfAbsent(f, p) != null)
                            throw new IOException("중복 파일");
                        long size = 0;
                        try (var out = Files.newOutputStream(p, StandardOpenOption.CREATE_NEW)) {
                            byte[] buf = new byte[65536];
                            int len;
                            while ((len = z.read(buf)) != - 1) {
                                size += len;
                                total += len;
                                if (size > MediaLimits.limit(f) || total > MAX)
                                    throw new IOException("크기 초과");
                                out.write(buf, 0, len);
                            }
                        }
                        validate(f, p);
                    } else
                        throw new IOException("ZIP 항목 오류");
                }
            }
            if (json == null)
                throw new IOException("GUI 없음");
            var l = JsonParser.parseString(new String(json, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            Set<String> required = refs(l);
            if (!required.containsAll(assets.keySet()))
                throw new IOException("이미지 참조 불일치");
            Map<String, String> mapping = new HashMap<>();
            Files.createDirectories(root.resolve("textures"));
            for (String f : required) {
                if (!f.matches(HASH_NAME))
                    throw new IOException("해시 이름 오류");
                if (!assets.containsKey(f)) {
                    Path existing = root.resolve("textures").resolve(f);
                    if (!Files.isRegularFile(existing) || !canonical(existing, f).equals(f))
                        throw new IOException("캐시 누락: " + f);
                    validate(f, existing);
                    mapping.put(f, f);
                }
            }
            for (var e : assets.entrySet()) {
                String h = hash(e.getValue()) + e.getKey().substring(e.getKey().length() - 4);
                if (!h.equals(e.getKey()))
                    throw new IOException("파일 해시 불일치");
                Path target = root.resolve("textures").resolve(h);
                if (!Files.isRegularFile(target) || !canonical(target, h).equals(h)) {
                    Path tmp = Files.createTempFile(target.getParent(), "asset-", ".tmp");
                    try {
                        Files.copy(e.getValue(), tmp, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                        hashes.remove(target.toAbsolutePath().normalize());
                    } finally {
                        Files.deleteIfExists(tmp);
                    }
                }
                mapping.put(e.getKey(), h);
            }
            for (var v : l.getAsJsonArray("elements")) {
                var e = v.getAsJsonObject();
                if (e.get("type").getAsString().equals("image")) {
                    String old = e.get("value").getAsString();
                    if (!AssetNames.internal(old))
                        e.addProperty("assetName", old);
                    e.addProperty("value", mapping.get(old));
                }
                if (List.of("button", "slider").contains(e.get("type").getAsString()))
                    for (String k : List.of("normalImage", "hoverImage", "pressedImage", "playingImage", "pausedImage",
                        "playingHover", "pausedHover", "sliderFill", "sliderKnob"))
                        if (e.has(k) && mapping.containsKey(e.get(k).getAsString()))
                            e.addProperty(k, mapping.get(e.get(k).getAsString()));
                if ("scroll".equals(e.get("type").getAsString()))
                    for (String k : List.of("scrollBackgroundImage", "scrollTrackImage", "scrollThumbImage"))
                        if (e.has(k) && !e.get(k).isJsonNull() && mapping.containsKey(e.get(k).getAsString()))
                            e.addProperty(k, mapping.get(e.get(k).getAsString()));
            }
            if (publish) {
                l.remove("dynamicSnapshots");
                l.remove("dynamicToken");
                l.remove("_cguiEditRevision");
                HistoryStore.publish(root,n,l.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),expectedRevision);
            }
            return l;
        } finally {
            try {
                if (dir != null) {
                    try (var paths = Files.list(dir)) {
                        for (Path p : paths.toList()) Files.deleteIfExists(p);
                    }
                    Files.deleteIfExists(dir);
                }
            } finally {
                Files.deleteIfExists(data);
            }
        }
    }

    static class Transfer implements AutoCloseable {
        final String name;
        final int count;
        int next;
        long size;
        final Path path;
        final OutputStream out;

        Transfer(Packet p) throws IOException {
            name = p.name;
            count = p.count;
            if (count < 1 || count > (MAX + CHUNK - 1) / CHUNK)
                throw new IOException("전송 크기 오류");
            path = Files.createTempFile("cgui-recv-", ".zip");
            out = new BufferedOutputStream(Files.newOutputStream(path));
        }

        boolean add(Packet p) throws IOException {
            if (!name.equals(p.name) || count != p.count || next != p.index || p.data.length == 0 || p.data.length > CHUNK || size + p.data.length > MAX)
                throw new IOException("전송 순서 오류");
            out.write(p.data);
            size += p.data.length;
            if (++ next == count) {
                out.close();
                return true;
            }
            return false;
        }

        public void close() {
            try {
                out.close();
                Files.deleteIfExists(path);
            } catch (IOException ignored) {}
        }
    }

    static final Map<UUID, String> opened = new HashMap<>();

    static String revision(ServerPlayer player, String n) throws Exception {
        return n + ":" + java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(ServerEconomy.root(player).resolve("layouts").resolve(n + ".json"))));
    }

    static final Map<UUID, Transfer> uploads = new HashMap<>();
    private record PendingSave(Path root, String name, String expected, long time, int id) {}
    private static final Map<UUID, PendingSave> pendingSaves = new HashMap<>();
    static void saveResult(ServerPlayer s, String n, int requestId, boolean ok, String value) {
        if (!s.hasDisconnected())
            NET.send(PacketDistributor.PLAYER.with(() -> s), new Packet(40, n, requestId, ok ? 1 : 0,
                Objects.toString(value, "저장 실패").getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    /** Inform other editors only; never replace their unsaved work or force open a screen. */
    static void sharedChanged(ServerPlayer author, String name, boolean exists) {
        var server = author.getServer();
        if (server == null) return;
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other == author || !other.hasPermissions(2) || other.hasDisconnected()) continue;
            try { NET.send(PacketDistributor.PLAYER.with(() -> other), new Packet(41,name,exists?1:0,0,new byte[0])); }
            catch (RuntimeException ignored) {}
        }
    }

    static void send(int kind, String n, byte[] b, java.util.function.Consumer<Packet> send) {
        int count = (b.length + CHUNK - 1) / CHUNK;
        for (int i = 0; i < count; i++)
            send.accept(new Packet(kind, n, i, count, Arrays.copyOfRange(b, i * CHUNK, Math.min(b.length, (i + 1) * CHUNK))));
    }

    static void sendFile(int kind, String n, Path path, java.util.function.Consumer<Packet> send) throws Exception {
        sendFile(kind, n, path, 0, send);
    }

    static void sendFile(int kind, String n, Path path, int rate, java.util.function.Consumer<Packet> send) throws Exception {
        try (var in = Files.newInputStream(path)) {
            int count = (int)((Files.size(path) + CHUNK - 1) / CHUNK);
            for (int i = 0; i < count; i++) {
                byte[] b = in.readNBytes(CHUNK);
                if (b.length == 0)
                    throw new EOFException();
                send.accept(new Packet(kind, n, i, count, b));
                if (rate > 0)
                    Thread.sleep(Math.max(1, (b.length * 1000L + rate * 1024L - 1) / (rate * 1024L)));
                else if (i % 8 == 7)
                    Thread.sleep(10);
            }
        } finally {
            Files.deleteIfExists(path);
        }
    }

    static void drop(UUID id) {
        pendingSaves.remove(id);
        Transfer t = uploads.remove(id);
        if (t != null)
            t.close();
    }

    static void download(ServerPlayer s, String n, int kind, Set<String> known) {
        download(s, n, kind, known, null);
    }

    static void download(ServerPlayer s, String n, int kind, Set<String> known, JsonObject runtime) {
        Path root = ServerEconomy.root(s);
        IO.execute(() -> {
            try {
                if (s.hasDisconnected()) return;
                JsonObject payload = runtime;
                if (kind == 5) {
                    Path file = root.resolve("layouts").resolve(n + ".json");
                    if (!Files.isRegularFile(file) || Files.size(file) > HistoryStore.MAX_BYTES) throw new IOException("GUI 없음 또는 크기 초과");
                    byte[] raw = Files.readAllBytes(file);
                    if (raw.length > HistoryStore.MAX_BYTES) throw new IOException("GUI 크기 초과");
                    payload = JsonParser.parseString(new String(raw, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    payload.remove("dynamicSnapshots");
                    payload.remove("dynamicToken");
                    payload.addProperty("_cguiEditRevision", HistoryStore.hash(raw));
                }
                Path b = pack(root, n, known, false, payload);
                sendFile(kind, n, b, q -> {
                    if (s.hasDisconnected()) throw new IllegalStateException("disconnected");
                    NET.send(PacketDistributor.PLAYER.with(() -> s), q);
                });
            } catch (Exception e) {
                if (!s.hasDisconnected()) s.getServer().execute(() -> ServerEconomy.msg(s, "동기화 실패: " + e.getMessage()));
            }
        });
    }

    static void reply(ServerPlayer s, String n, double balance, String status, int requestKind, boolean accepted) {
        String msg = Double.toString(balance) + "\n" + Objects.toString(status, "오류");
        NET.send(PacketDistributor.PLAYER.with(() -> s), new Packet(9, n, requestKind, accepted ? 1 : 0, msg.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    static final Map<UUID, Long> openTimes = new LinkedHashMap<>();

    static final Map<UUID,Long> quickSlotTimes=new LinkedHashMap<>();

    static void clearOpenTime(UUID player) {
        openTimes.remove(player);
        quickSlotTimes.remove(player);
    }

    static void openRuntime(ServerPlayer s, String n, Set<String> known) throws Exception {
        long now = System.nanoTime();
        Long last = openTimes.get(s.getUUID());
        if (last != null && now - last < 750_000_000L) {
            ServerEconomy.msg(s, "잠시 후 GUI를 다시 열어 주세요.");
            return;
        }
        if (openTimes.size() >= 512 && !openTimes.containsKey(s.getUUID()))
            openTimes.remove(openTimes.keySet().iterator().next());
        openTimes.put(s.getUUID(), now);

        Path f = ServerEconomy.root(s).resolve("layouts").resolve(n + ".json");
        if (!Files.isRegularFile(f) || Files.size(f) > 4 * 1024 * 1024)
            throw new IOException("GUI 없음 또는 크기 초과");
        byte[] bytes = Files.readAllBytes(f);
        if (bytes.length > 4 * 1024 * 1024)
            throw new IOException("GUI 크기 초과");
        var layout = JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        refs(layout);
        String rev = n + ":" + java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        DynamicServer.attach(layout, n, s, rev);
        opened.put(s.getUUID(), rev);
        download(s, n, 3, known, layout);
    }

    /** Clone saved authored data, never overwrite an existing layout. */
    static void duplicate(ServerPlayer s,Packet p){
        String target=p.name; boolean ok=false;String message="복제 실패";
        Path tmp=null;
        try{
            if(!s.hasPermissions(2))throw new IOException("관리자 권한 필요");
            if(p.data.length>256)throw new IOException("이름 길이 오류");
            String requested=new String(p.data,java.nio.charset.StandardCharsets.UTF_8);
            name(requested);target=requested;
            Path dir=ServerEconomy.root(s).resolve("layouts"),source=dir.resolve(p.name+".json"),dest=dir.resolve(target+".json");
            if(!Files.isRegularFile(source)||Files.size(source)>4*1024*1024)throw new IOException("저장된 원본이 없습니다");
            try(var files=Files.list(dir)){
                if(files.anyMatch(f->f.getFileName().toString().equalsIgnoreCase(dest.getFileName().toString())))throw new IOException("이미 등록된 이름");
            }
            JsonObject data=JsonParser.parseString(Files.readString(source)).getAsJsonObject();
            refs(data);data.addProperty("variableStorageId",UUID.randomUUID().toString());
            data.remove("dynamicToken");data.remove("dynamicSnapshots");
            HistoryStore.publish(ServerEconomy.root(s),target,data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),"missing");
            ok=true;message="복제 완료";
        }catch(Exception e){message=e instanceof IOException?Objects.toString(e.getMessage(),"복제 실패"):"복제 데이터 오류";}
        finally{if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(IOException ignored){}}
        NET.send(PacketDistributor.PLAYER.with(()->s),new Packet(33,target,ok?1:0,0,message.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        if (ok) sharedChanged(s,target,true);
    }

    /** Administrator-only history requests; disk work stays off the server tick. */
    static void history(ServerPlayer s, Packet p) {
        final int response = p.kind == 34 ? 35 : 37;
        if (!s.hasPermissions(2)) {
            historyReply(s,p,response,false,"관리자 권한 필요");
            return;
        }
        if (p.data.length > 768) {
            historyReply(s,p,response,false,"이력 요청 크기 오류");
            return;
        }
        final Path root = ServerEconomy.root(s);
        IO.execute(() -> {
            try {
                if (p.kind == 34) {
                    var listing=HistoryStore.list(root,p.name);
                    if ("missing".equals(listing.revision())) throw new IOException("등록된 GUI 없음");
                    historyReply(s,p,response,true,new Gson().toJson(listing));
                } else {
                    String[] args=new String(p.data,java.nio.charset.StandardCharsets.UTF_8).split("\\n",-1);
                    if (args.length != 2 || !args[1].matches("[a-f0-9]{64}")) throw new IOException("이력 요청 오류");
                    byte[] old=HistoryStore.read(root,p.name,args[0]);
                    var layout=JsonParser.parseString(new String(old,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                    for (String f:refs(layout)) {
                        if(!f.matches(HASH_NAME)) throw new IOException("이전 미디어 이름 오류");
                        Path asset=root.resolve("textures").resolve(f);
                        if(!Files.isRegularFile(asset)||!canonical(asset,f).equals(f)) throw new IOException("이전 미디어 누락: "+f);
                        validate(f,asset);
                    }
                    boolean changed=HistoryStore.replace(root,p.name,old,args[1]);
                    s.getServer().execute(() -> {
                        if(changed) { opened.values().removeIf(v -> v.startsWith(p.name+":")); sharedChanged(s,p.name,true); }
                        historyReply(s,p,response,true,changed?"복구 완료 · 기존 저장본 백업됨":"현재 저장본과 동일합니다");
                    });
                }
            } catch (Exception e) {
                historyReply(s,p,response,false,e instanceof IOException?Objects.toString(e.getMessage(),"이력 처리 실패"):"이력 데이터 오류");
            }
        });
    }
    private static void historyReply(ServerPlayer s,Packet p,int kind,boolean ok,String message) {
        byte[] data=message.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if(data.length>CHUNK){ok=false;data="이력 응답 크기 초과".getBytes(java.nio.charset.StandardCharsets.UTF_8);}
        NET.send(PacketDistributor.PLAYER.with(()->s),new Packet(kind,p.name,ok?1:0,p.index,data));
    }

    /** Direct slot transaction uses the existing authoritative economy implementation. */
    static void quickSlot(ServerPlayer player,Packet p) {
        if(p.data.length!=5)return;
        var buffer=java.nio.ByteBuffer.wrap(p.data);
        byte button=buffer.get();
        int requestId=buffer.getInt();
        if(requestId<=0)return;
        boolean completed=false, linkedCatalog=false;
        double amount=Double.NaN;
        String message;
        try{
            if((button!=0 && button!=1)||(p.count!=1&&p.count!=2))throw new IOException("즉시 거래 수량 또는 방향 오류");
            long now=System.nanoTime();
            Long last=quickSlotTimes.get(player.getUUID());
            if(last!=null&&now-last<300_000_000L)throw new IOException("잠시 후 다시 거래하세요");
            if(quickSlotTimes.size()>=512&&!quickSlotTimes.containsKey(player.getUUID()))
                quickSlotTimes.remove(quickSlotTimes.keySet().iterator().next());
            quickSlotTimes.put(player.getUUID(),now);
            AddonModules.require(player.getUUID());
            var layout=ServerEconomy.layout(player, p.name);
            if(!Objects.equals(opened.get(player.getUUID()),revision(player, p.name)))throw new IOException("GUI를 다시 열어주세요");
            var arr=layout.getAsJsonArray("elements");
            if(p.index<0||p.index>=arr.size()||DynamicServer.isTemplateElement(layout,p.index))
                throw new IOException("상품 없음 또는 반복 카드");
            var clicked=arr.get(p.index).getAsJsonObject();
            if(!DynamicServer.bool(clicked,"directTrade",false)||DynamicServer.num(clicked,"page",1)<0)
                throw new IOException("즉시 거래가 설정되지 않은 요소");
            int targetIndex=p.index;
            String type=DynamicServer.str(clicked,"type","");
            boolean shift=p.count==2;
            String catalogId=DynamicServer.str(clicked,"quickCatalogId","");
            if("button".equals(type)&&!catalogId.isBlank()){
                if(!DynamicServer.str(clicked,"quickTarget","").isBlank())throw new IOException("상품 연결 중복");
                linkedCatalog=true;
                var product=ShopCatalog.find(DynamicServer.products(layout),catalogId);
                if(product==null)throw new IOException("연결된 API 상품 없음");
                var action=QuickTrade.action(button,product.buys(),product.sells(),DynamicServer.str(clicked,"quickMode","split"));
                if(action==QuickTrade.Action.NONE)throw new IOException("해당 거래 방향은 비활성화되어 있습니다");
                // Linked catalog buttons use the product's shared bulk policy and terms.
                var result=CatalogShop.linked(player,p.name,layout,product,action==QuickTrade.Action.BUY,product.quickUnits(shift));
                completed=result.accepted();
                message=result.message();
                if(completed)try{amount=new ServerEconomy.Bank(player,ServerEconomy.mode(player, layout)).balance();}catch(Exception ignored){}
            }else{
            if("button".equals(type)){
                String target=DynamicServer.str(clicked,"quickTarget","");
                if(target.isBlank())throw new IOException("연결 상품 없음");
                var elements=new java.util.ArrayList<com.google.gson.JsonElement>();
                arr.forEach(elements::add);
                targetIndex=QuickTrade.uniqueIndex(elements,v->v.isJsonObject() &&
                    "slot".equals(DynamicServer.str(v.getAsJsonObject(),"type","")) &&
                    target.equals(DynamicServer.str(v.getAsJsonObject(),"mediaId","")));
            }else if(!"slot".equals(type))throw new IOException("거래 요소 오류");
            if(targetIndex<0||DynamicServer.isTemplateElement(layout,targetIndex))
                throw new IOException("연결 상품 없음 또는 반복 카드");
            var target=arr.get(targetIndex).getAsJsonObject();
            if(DynamicServer.num(target,"page",1)<0)throw new IOException("거래창 내부 상품은 연결할 수 없습니다");
            var action=QuickTrade.action(button,DynamicServer.bool(target,"buy",false),DynamicServer.bool(target,"sell",false),
                DynamicServer.str(clicked,"quickMode","split"));
            if(action==QuickTrade.Action.NONE)throw new IOException("해당 거래 방향은 비활성화되어 있습니다");
            int units=QuickTrade.units(shift,DynamicServer.num(target,"shiftBundles",QuickTrade.DEFAULT_SHIFT),DynamicServer.num(target,"maxUnits",64));
            ServerEconomy.trade(player,p.name,targetIndex,action==QuickTrade.Action.BUY,units);
            completed=true;
            message="거래 완료";
            amount=new ServerEconomy.Bank(player,ServerEconomy.mode(player, layout)).balance();
            }
        }catch(Exception ex){
            message=completed?"거래 완료 · 잔액 조회 실패":Objects.toString(ex.getMessage(),"거래 실패");
        }
        String data=Double.toString(amount)+"\n"+dev.customgui.api.DynamicListApi.clean(message,160);
        NET.send(PacketDistributor.PLAYER.with(()->player),new Packet(39,p.name,requestId,completed?1:0,data.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        if(linkedCatalog){
            var session=DynamicSessions.get(player.getUUID());
            if(session!=null&&session.name.equals(p.name))try{DynamicServer.refresh(player,p.name,session,true);}catch(Exception ignored){}
        }
    }

    static void server(ServerPlayer s, Packet p) {
        try {
            Path root = ServerEconomy.root(s);
            name(p.name);
            if(p.kind==38){
                quickSlot(s,p);
            } else if (p.kind == 34 || p.kind == 36) {
                history(s,p);
            } else if (p.kind == 32) {
                duplicate(s,p);
            } else if (p.kind == 30) {
                DynamicServer.modules(s, p);
            } else if (p.kind == 28) {
                DynamicServer.previewSample(s, p);
            } else if (p.kind == 25) {
                DynamicServer.listSources(s, p);
            } else if (p.kind == 21 || p.kind == 22) {
                DynamicServer.request(s, p);
            } else if (p.kind == 18) {
                preload(s, decode(p.data));
            } else if (p.kind == 16) {
                if (!s.hasPermissions(2))
                    throw new IOException("관리자 권한 필요");
                HistoryStore.delete(root,p.name);
                sharedChanged(s,p.name,false);
                opened.values().removeIf(v -> v.startsWith(p.name + ":"));
                NET.send(PacketDistributor.PLAYER.with(() -> s), new Packet(17, p.name, 0, 0, new byte[0]));
            } else if (p.kind == 14) {
                if (!s.hasPermissions(2)) { saveResult(s,p.name,p.index,false,"관리자 권한 필요"); return; }
                String expected = new String(p.data, java.nio.charset.StandardCharsets.UTF_8);
                if (p.index <= 0 || !HistoryStore.validRevision(expected) || !HistoryStore.currentRevision(root,p.name).equals(expected)) {
                    saveResult(s,p.name,p.index,false,"서버 GUI가 변경되었습니다 · 내 로컬 복사본은 유지됩니다");
                    return;
                }
                if (uploads.containsKey(s.getUUID())) { saveResult(s,p.name,p.index,false,"이전 업로드 진행 중"); return; }
                pendingSaves.put(s.getUUID(), new PendingSave(root,p.name,expected,System.nanoTime(),p.index));
                IO.execute(() -> {
                    byte[] known;
                    try { known = encode(inventory(root)); }
                    catch (Exception e) { known = new byte[0]; }
                    if (!s.hasDisconnected())
                        NET.send(PacketDistributor.PLAYER.with(() -> s), new Packet(15, p.name, p.index, 0, known));
                });
            } else if (p.kind == 11) {
                if (!AddonModules.authorized(s.getUUID()))
                    return;
                if (!Objects.equals(opened.get(s.getUUID()), revision(s, p.name)))
                    return;
                var a = ServerEconomy.layout(s, p.name).getAsJsonArray("elements").get(p.index).getAsJsonObject();
                var st = new ServerEconomy.Stock(p.name, a, s, 0);
                int pl = a.has("personalLimit") ? a.get("personalLimit").getAsInt() : 0, gl = a.has("globalLimit") ? a.get("globalLimit").getAsInt() : 0;
                String v = (pl > 0 ? Math.max(0, pl - st.count(st.player)) : - 1) + "," + (gl > 0 ? Math.max(0, gl - st.count("total")) : - 1);
                NET.send(PacketDistributor.PLAYER.with(() -> s), new Packet(12, p.name, p.index, 0, v.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            } else if (p.kind == 13) {
                if (!AddonModules.authorized(s.getUUID()))
                    return;
                if (!s.hasPermissions(2))
                    throw new IOException("관리자 권한 필요");
                String id = new String(p.data, java.nio.charset.StandardCharsets.UTF_8);
                if (!id.matches("[a-f0-9-]{36}") || (p.count != 1 && p.count != 2))
                    throw new IOException("재고 설정 오류");
                var savedLayout = ServerEconomy.layout(s, p.name);
                boolean found = DynamicServer.products(savedLayout).stream().anyMatch(v -> v.money() && id.equals(v.stockId()));
                for (var el : savedLayout.getAsJsonArray("elements")) {
                    var a = el.getAsJsonObject();
                    if (a.has("stockId") && id.equals(a.get("stockId").getAsString()))
                        found = true;
                }
                if (!found)
                    throw new IOException("상품을 먼저 서버에 저장하세요");
                Path f = root.resolve("stock").resolve(p.name + "_" + id + ".json");
                if (Files.exists(f)) {
                    var d = ServerEconomy.G.fromJson(Files.readString(f), com.google.gson.JsonObject.class);
                    if (p.count == 1)
                        d.remove("total");
                    else
                        for (String k : new java.util.ArrayList<>(d.keySet()))
                            if (!k.equals("total"))
                                d.remove(k);
                    Path tmp = Files.createTempFile(f.getParent(), "reset", ".tmp");
                    try {
                        Files.writeString(tmp, ServerEconomy.G.toJson(d));
                        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    } finally {
                        Files.deleteIfExists(tmp);
                    }
                }
                ServerEconomy.msg(s, "재고 초기화 완료");
            } else if (p.kind == 8 || p.kind == 10) {
                boolean completed = false;
                try {
                    if (p.kind == 8)
                        AddonModules.require(s.getUUID());
                    var l = ServerEconomy.layout(s, p.name);
                    if (!Objects.equals(opened.get(s.getUUID()), revision(s, p.name)))
                        throw new IOException("GUI를 다시 열어주세요");
                    if (p.kind == 10) {
                        if (DynamicServer.isTemplateElement(l, p.index))
                            throw new IOException("반복 템플릿은 거래할 수 없습니다");
                        ServerEconomy.trade(s, p.name, p.index, p.data.length == 1 && p.data[0] == 1, p.count);
                        completed = true;
                    }
                    var bank = new ServerEconomy.Bank(s, ServerEconomy.mode(s, l));
                    reply(s, p.name, bank.balance(), p.kind == 10 ? "거래 완료" : "", p.kind, completed);
                } catch (Exception ex) {
                    reply(s, p.name, Double.NaN, completed ? "거래 완료 · 잔액 조회 실패" : ex.getMessage(), p.kind, completed);
                }
            } else if (p.kind == 1) {
                if (!s.hasPermissions(2)) throw new IOException("관리자 권한 필요");
                var id = s.getUUID();
                var request = pendingSaves.get(id);
                if (request == null || !request.name().equals(p.name) || !request.root().equals(root)
                    || System.nanoTime() - request.time() > 600_000_000_000L)
                    throw new IOException("저장 요청 만료 · GUI를 다시 열어주세요");
                if (p.index == 0) {
                    if (uploads.size() >= 8 && !uploads.containsKey(id)) throw new IOException("전송 혼잡");
                    Transfer old = uploads.remove(id);
                    if (old != null) old.close();
                    uploads.put(id, new Transfer(p));
                }
                var t = uploads.get(id);
                if (t == null) throw new IOException("전송 없음");
                if (t.add(p)) {
                    uploads.remove(id);
                    pendingSaves.remove(id);
                    IO.execute(() -> {
                        try {
                            if (s.hasDisconnected()) { t.close(); return; }
                            var saved = unpack(request.root(), p.name, t.path, true, request.expected());
                            String revision = HistoryStore.hash(saved.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                            s.getServer().execute(() -> {
                                saveResult(s,p.name,request.id(),true,revision);
                                sharedChanged(s,p.name,true);
                                if (!s.hasDisconnected()) ServerEconomy.msg(s,"서버 저장 완료: " + p.name);
                            });
                        } catch (Exception e) {
                            t.close();
                            s.getServer().execute(() -> {
                                saveResult(s,p.name,request.id(),false,e.getMessage());
                                if (!s.hasDisconnected()) ServerEconomy.msg(s,"저장 실패: " + e.getMessage());
                            });
                        }
                    });
                }
            } else if (p.kind == 4) {
                if (!s.hasPermissions(2))
                    throw new IOException("관리자 권한 필요");
                Path f = root.resolve("layouts").resolve(p.name + ".json");
                if (!Files.exists(f))
                    NET.send(PacketDistributor.PLAYER.with(() -> s), new Packet(5, p.name, 0, 0, new byte[0]));
                else
                    download(s, p.name, 5, decode(p.data));
            } else if (p.kind == 6) {
                if (!s.hasPermissions(2))
                    throw new IOException("관리자 권한 필요");
                Path dir = root.resolve("layouts");
                Files.createDirectories(dir);
                try (var files = Files.list(dir)) {
                    String list = files.filter(Files::isRegularFile).map(f -> f.getFileName().toString()).filter(f -> f.matches("[\\p{L}\\p{N}_-]{1,64}\\.json")).map(f -> f.substring(0,
                        f.length() - 5)).sorted().limit(500).collect(java.util.stream.Collectors.joining("\n"));
                    byte[] b = list.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    if (b.length == 0)
                        NET.send(PacketDistributor.PLAYER.with(() -> s), new Packet(7, "list", 0, 0, b));
                    else
                        send(7, "list", b, q -> NET.send(PacketDistributor.PLAYER.with(() -> s), q));
                }
            } else if (p.kind == 2) {
                openRuntime(s, p.name, decode(p.data));
            }
        } catch (Exception e) {
            var pending = pendingSaves.get(s.getUUID());
            drop(s.getUUID());
            if (p.kind == 14) saveResult(s,p.name,p.index,false,e.getMessage());
            if (p.kind == 1 && pending != null) saveResult(s,p.name,pending.id(),false,e.getMessage());
            ServerEconomy.msg(s, "동기화 실패: " + e.getMessage());
        }
    }
}
