package dev.customgui;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

public class SharedZipArchiveTest {
    static void check(boolean value, String name) { if (!value) throw new AssertionError(name); }
    static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static byte[] zip(Map<String,byte[]> entries) throws IOException {
        var out = new ByteArrayOutputStream();
        try (var z = new ZipOutputStream(out)) {
            for (var entry : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(entry.getKey()));
                z.write(entry.getValue());
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }
    static SharedZipArchive.Archive read(Map<String,byte[]> entries) throws IOException {
        return SharedZipArchive.read(new ByteArrayInputStream(zip(entries)));
    }
    static void rejects(Map<String,byte[]> entries, String name) throws Exception {
        try { read(entries); throw new AssertionError(name + " accepted"); }
        catch (IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        var good = read(Map.of("layout.json",bytes("{}"), "textures/한글.png",bytes("data"), "textures/",new byte[0], "README.txt",bytes("test")));
        check(good.assets().size()==1 && good.assets().containsKey("한글.png") && good.ignored()==1 && Arrays.equals(good.layout(),bytes("{}")), "normal ZIP");
        rejects(Map.of("textures/x.png",bytes("png")), "missing layout");
        rejects(Map.of("layout.json",new byte[0]), "empty layout");
        rejects(Map.of("layout.json",bytes("{}"),"../escape",bytes("x")), "traversal");
        rejects(Map.of("layout.json",bytes("{}"),"textures/../x.png",bytes("x")), "nested traversal");
        rejects(Map.of("layout.json",bytes("{}"),"textures/sub/x.png",bytes("x")), "nested media");
        rejects(Map.of("layout.json",bytes("{}"),"textures/x.exe",bytes("x")), "non-media");
        rejects(Map.of("layout.json",bytes("{}"),"LAYOUT.JSON",bytes("{}")), "case-insensitive duplicate");
        rejects(Map.of("layout.json",bytes("{}"),"textures/x.png",new byte[SharedZipArchive.ENTRY_LIMIT+1]), "entry cap");
        var many = new LinkedHashMap<String,byte[]>(); many.put("layout.json", bytes("{}"));
        for(int i=0;i<128;i++) many.put("x"+i,bytes("a"));
        rejects(many,"entry count cap");
        var large = new LinkedHashMap<String,byte[]>(); large.put("layout.json",bytes("{}"));
        for(int i=0;i<4;i++) large.put("textures/x"+i+".png",new byte[SharedZipArchive.ENTRY_LIMIT]);
        rejects(large,"total cap");
        for (String invalid : List.of("/abs","C:/abs","foo\\bar","foo//bar","foo/../bar","./bar"))
            check(!SharedZipArchive.safeName(invalid),"unsafe path " + invalid);
        System.out.println("SharedZipArchiveTest PASS");
    }
}
