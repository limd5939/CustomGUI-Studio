package dev.customgui;

import net.minecraft.client.Minecraft;
import java.nio.file.*;
import java.util.*;
import java.security.MessageDigest;
import com.google.gson.*;

final class FontLibrary {
    private static final Map<String, String> names = new HashMap<>();
    private static boolean namesLoaded;
    private static int namesRevision;

    static int namesRevision() {
        return namesRevision;
    }

    private static void loadNames() {
        if (namesLoaded)
            return;
        // Missing/empty mappings are a valid state: do not retry file I/O per frame.
        namesLoaded = true;
        try {
            Properties props = new Properties();
            try (var in = Files.newBufferedReader(folder().resolve("font-names.properties"))) {
                props.load(in);
            }
            for (String k : props.stringPropertyNames())
                names.put(k, props.getProperty(k));
        } catch (Exception ignored) {}
    }

    static String displayName(String id) {
        if (id.equals("default"))
            return "마인크래프트 기본";
        if (id.equals("minecraft:uniform"))
            return "Uniform";
        loadNames();
        return names.getOrDefault(id, id);
    }

    static Path folder() throws java.io.IOException {
        return Files.createDirectories(Studio.ROOT.resolve("fonts"));
    }

    static void open() throws Exception {
        net.minecraft.Util.getPlatform().openFile(folder().toFile());
    }

    static java.util.concurrent.CompletableFuture<Void> refresh(Minecraft mc) throws Exception {
        Path root = mc.gameDirectory.toPath().resolve("resourcepacks").resolve("CustomGUI-User-Fonts");
        Path assets = root.resolve("assets/customgui/font");
        Files.createDirectories(assets);
        Files.writeString(root.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":15,\"description\":\"Custom GUI Studio user fonts\"}}");
        Map<String, String> nextNames = new HashMap<>();
        try (var stream = Files.list(folder())) {
            for (Path p : stream.sorted().limit(128).toList()) {
                if (!Files.isRegularFile(p) || !p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ttf") || Files.size(p) > 32L * 1024 * 1024)
                    continue;
                byte[] bytes = Files.readAllBytes(p);
                java.awt.Font parsed;
                try {
                    parsed = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, new java.io.ByteArrayInputStream(bytes));
                } catch (Exception ex) {
                    continue;
                }
                String name = p.getFileName().toString().replaceFirst("(?i)\\.ttf$", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]",
                    "_");
                String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).substring(0,
                    12);
                String id = "user_" + name + "_" + hash;
                nextNames.put("customgui:" + id, parsed.getFontName(Locale.KOREAN));
                Files.write(assets.resolve(id + ".ttf"), bytes);
                JsonObject provider = new JsonObject();
                provider.addProperty("type", "ttf");
                provider.addProperty("file", "customgui:" + id + ".ttf");
                provider.addProperty("size", 11);
                provider.addProperty("oversample", 2);
                JsonArray shift = new JsonArray();
                shift.add(0);
                shift.add(0);
                provider.add("shift", shift);
                JsonArray providers = new JsonArray();
                providers.add(provider);
                JsonObject def = new JsonObject();
                def.add("providers", providers);
                Files.writeString(assets.resolve(id + ".json"), def.toString());
            }
        }
        Properties props = new Properties();
        props.putAll(nextNames);
        try (var out = Files.newBufferedWriter(folder().resolve("font-names.properties"))) {
            props.store(out, "Custom GUI font names");
        }
        names.clear();
        names.putAll(nextNames);
        namesLoaded = true;
        namesRevision++;
        var repo = mc.getResourcePackRepository();
        repo.reload();
        var selected = new ArrayList<>(repo.getSelectedIds());
        String id = "file/CustomGUI-User-Fonts";
        if (!selected.contains(id))
            selected.add(id);
        repo.setSelected(selected);
        mc.options.updateResourcePacks(repo);
        return mc.reloadResourcePacks();
    }
}
