package dev.customgui;

import java.util.HashSet;

public final class PlayerInventoryLayoutTest {
    static void check(boolean ok) {
        if (!ok) throw new AssertionError("inventory mapping/grid");
    }

    public static void main(String[] args) {
        check(PlayerInventoryLayout.slot("main", 0, 0) == 9);
        check(PlayerInventoryLayout.slot("main", 26, 0) == 35);
        check(PlayerInventoryLayout.slot("hotbar", 8, 0) == 8);
        check(PlayerInventoryLayout.slot("armor", 0, 0) == 39);
        check(PlayerInventoryLayout.slot("armor", 3, 0) == 36);
        check(PlayerInventoryLayout.slot("offhand", 0, 0) == 40);
        check(PlayerInventoryLayout.slot("single", 0, 99) == 40);
        check(PlayerInventoryLayout.mode(null).equals("main"));
        var all = new HashSet<Integer>();
        for (int i = 0; i < 36; i++) all.add(PlayerInventoryLayout.slot("all", i, 0));
        check(all.size() == 36 && all.contains(0) && all.contains(35));
        for (int w = 1; w <= 180; w += 3)
            for (int h = 1; h <= 80; h += 3)
                for (int count : new int[]{1, 4, 9, 27, 36})
                    for (int cols = 1; cols <= 9; cols++) {
                        var grid = PlayerInventoryLayout.grid(3, 7, w, h, count, cols, 12);
                        if (grid.size() < 2) continue;
                        for (int i = 0; i < count; i++) {
                            check(grid.cellX(i) >= 3 && grid.cellY(i) >= 7);
                            check(grid.cellX(i) + grid.size() <= 3 + w);
                            check(grid.cellY(i) + grid.size() <= 7 + h);
                            check(grid.hit(i, grid.cellX(i), grid.cellY(i)));
                        }
                    }
        System.out.println("PlayerInventoryLayout: PASS");
    }
}
