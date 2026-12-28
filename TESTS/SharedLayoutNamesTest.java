package dev.customgui;
import java.util.List;
import java.util.Set;
public final class SharedLayoutNamesTest {
    public static void main(String[] args) {
        check("shop".equals(SharedLayoutNames.available("shop", List.of(), n -> false)));
        check("shop_2".equals(SharedLayoutNames.available("shop", List.of("SHOP"), Set.of("shop_1")::contains)));
        String name = "a".repeat(64);
        String copy = SharedLayoutNames.available(name,List.of(name),n -> false);
        check(copy.length() <= 64 && copy.endsWith("_1"));
        check("지도_3".equals(SharedLayoutNames.available("지도", List.of("지도","지도_2"),Set.of("지도_1")::contains)));
        check("map_3".equals(SharedLayoutNames.available("map",List.of("MAP","Map_1"),Set.of("map_2")::contains)));
        System.out.println("SharedLayoutNamesTest PASS");
    }
    static void check(boolean c) { if (!c) throw new AssertionError("collision"); }
}
