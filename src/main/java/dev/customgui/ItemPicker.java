package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import java.util.function.*;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static dev.customgui.Studio.*;

/**
 * Read-only selection from the local registry or the player's main storage.
 * Each caller supplies its own supported item policy. No inventory clicks are sent.
 */
final class ItemPicker extends ScaledScreen {
    record Selection(String id, String name, String nbt) {}

    record Entry(String id, String name, ItemStack icon, int count, boolean allowed, String nbt, String searchKey) {
        Entry(String id, String name, ItemStack icon, int count, boolean allowed, String nbt) {
            this(id, name, icon, count, allowed, nbt, ItemPickerModel.searchKey(id, name));
        }
    }

    final Screen parent;
    final String heading;
    final Predicate<String> policy;
    final BooleanSupplier active;
    final boolean copyNbt;
    final Consumer<Selection> selected;
    final String selectedId;
    boolean inventory = false;
    String query = "";
    String[] queryTokens = new String[0];
    int page = 0;
    boolean indexed = false, firstOpen = true;
    StudioButton prevButton, nextButton;
    List<Entry> registry = List.of(), filtered = List.of();
    Entry[] storage = new Entry[36], visibleStorage = new Entry[36];
    int inventoryMatches = 0;

    ItemPicker(Screen parent, String heading, String selectedId, Predicate<String> policy, BooleanSupplier active, boolean copyNbt,
        Consumer<Selection> selected) {
        super(Component.literal(heading));
        this.parent = parent;
        this.heading = heading;
        this.selectedId = selectedId;
        this.policy = policy;
        this.active = active;
        this.copyNbt = copyNbt;
        this.selected = selected;
    }

    static boolean slotItem(String id) {
        if (id == null)
            return false;
        var key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key) && !BuiltInRegistries.ITEM.get(key).equals(net.minecraft.world.item.Items.AIR);
    }

    Entry fromStack(ItemStack stack) {
        if (stack.isEmpty())
            return null;
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (key == null)
            return null;
        boolean allowed = policy.test(key.toString());
        String nbt = copyNbt && allowed && stack.hasTag() ? stack.getTag().toString() : "";
        if (nbt.length() > 8192)
            allowed = false;
        ItemStack preview = allowed ? new ItemStack(stack.getItem()) : ItemStack.EMPTY;
        return new Entry(key.toString(), stack.getHoverName().getString(), preview, stack.getCount(), allowed, allowed ? nbt : "");
    }

    static ItemStack iconFor(String id) {
        if (id == null)
            return ItemStack.EMPTY;
        ResourceLocation key = ResourceLocation.tryParse(id.trim());
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key))
            return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.get(key));
    }

    void indexRegistry() {
        if (indexed)
            return;
        var entries = new ArrayList<Entry>();
        for (Item item : BuiltInRegistries.ITEM) {
            var key = BuiltInRegistries.ITEM.getKey(item);
            if (key == null || !policy.test(key.toString()))
                continue;
            ItemStack stack = new ItemStack(item);
            if (stack.isEmpty())
                continue;
            entries.add(new Entry(key.toString(), stack.getHoverName().getString(), stack, 0, true, ""));
        }
        entries.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::id));
        registry = List.copyOf(entries);
        indexed = true;
    }

    void readStorage() {
        storage = new Entry[36];
        if (minecraft.player == null) {
            inventoryMatches = 0;
            return;
        }
        for (int i = 0; i < storage.length; i++) {
            storage[i] = fromStack(minecraft.player.getInventory().getItem(ItemPickerModel.inventoryIndex(i)));
        }
    }

    void filter() {
        queryTokens = ItemPickerModel.tokens(query);
        filtered = registry.stream().filter(this::matches).toList();
        inventoryMatches = 0;
        visibleStorage = new Entry[36];
        for (int i = 0; i < storage.length; i++) {
            Entry e = storage[i];
            if (e != null && matches(e)) {
                visibleStorage[i] = e;
                if (e.allowed())
                    inventoryMatches++;
            }
        }
        page = 0;
        updateNav();
    }

    boolean matches(Entry e) {
        return ItemPickerModel.matches(queryTokens, e.searchKey());
    }

    int pw() {
        return Math.min(468, width - 12);
    }

    int ph() {
        return Math.min(352, height - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int py() {
        return (height - ph()) / 2;
    }

    ItemPickerModel.Grid grid() {
        return ItemPickerModel.grid(px(), py(), pw(), ph(), inventory);
    }

    int pageCount() {
        return inventory ? 1 : ItemPickerModel.pages(filtered.size(), grid().capacity());
    }

    int clampPage(int target) {
        return inventory ? 0 : ItemPickerModel.clampPage(target, filtered.size(), grid().capacity());
    }

    void updateNav() {
        if (prevButton != null)
            prevButton.active = page > 0;
        if (nextButton != null)
            nextButton.active = page + 1 < pageCount();
    }

    void move(int delta) {
        page = clampPage(page + delta);
        updateNav();
    }

    Entry entry(int cell, int capacity) {
        if (cell < 0 || cell >= capacity)
            return null;
        if (inventory)
            return visibleStorage[cell];
        int index = page * capacity + cell;
        return index < filtered.size() ? filtered.get(index) : null;
    }

    void pick(Entry e) {
        if (e == null || !e.allowed() || !active.getAsBoolean())
            return;
        // Preserve the requested quantity. Storage count is informational only.
        selected.accept(new Selection(e.id(), e.name(), e.nbt()));
        minecraft.setScreen(parent);
    }

    void pickHeld() {
        if (minecraft.player == null)
            return;
        pick(fromStack(minecraft.player.getMainHandItem()));
    }

    void changeTab(boolean useInventory) {
        if (inventory == useInventory)
            return;
        inventory = useInventory;
        page = 0;
        if (inventory)
            readStorage();
        filter();
        rebuildWidgets();
    }

    StudioButton btn(String text, int x, int y, int w, Runnable action) {
        var b = new StudioButton(text, x, y, w, 20, action);
        addRenderableWidget(b);
        return b;
    }

    @Override
    protected void init() {
        setupUi();
        prevButton = nextButton = null;
        indexRegistry();
        readStorage();
        int savedPage = page;
        filter();
        page = clampPage(savedPage);
        if (firstOpen) {
            firstOpen = false;
            for (int i = 0; i < filtered.size(); i++)
                if (filtered.get(i).id().equals(selectedId)) {
                    page = i / grid().capacity();
                    break;
                }
        }
        int x = px() + 10, y = py(), w = pw() - 20, half = (w - 84) / 2;
        btn(inventory ? "전체 아이템" : "• 전체 아이템", x, y + 26, half, () -> changeTab(false));
        btn(inventory ? "• 내 인벤토리" : "내 인벤토리", x + half + 4, y + 26, half, () -> changeTab(true));
        var hand = btn("손 아이템", x + w - 76, y + 26, 76, this::pickHeld);
        var stack = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getMainHandItem();
        Entry held = fromStack(stack);
        hand.active = held != null && held.allowed();
        EditBox search = new StudioField(font, x + 34, y + 53, w - 34, 18, Component.literal("이름 또는 아이템 ID 검색"));
        search.setMaxLength(100);
        search.setValue(query);
        search.setResponder(s -> {
            query = s;
            filter();
        });
        addRenderableWidget(search);
        setFocused(search);
        search.setFocused(true);
        int bottom = y + ph() - 28;
        if (!inventory) {
            prevButton = btn("‹", x, bottom, 32, () -> move(- 1));
            nextButton = btn("›", x + 36, bottom, 32, () -> move(1));
            updateNav();
        }
        btn("취소", x + w - 70, bottom, 70, this::onClose);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float d) {
        renderBackground(g);
        int x = px() + 10, y = py(), w = pw() - 20, h = ph();
        panel(g, px(), y, pw(), h);
        g.drawCenteredString(font, heading, width / 2, y + 9, 0xffe2edf8);
        var grid = grid();
        page = clampPage(page);
        updateNav();
        int hovered = grid.indexAt(mx, my);
        Entry hover = entry(hovered, grid.capacity());
        for (int cell = 0; cell < grid.capacity(); cell++) {
            int sx = grid.x() + (cell % grid.cols()) * ItemPickerModel.CELL;
            int sy = grid.y() + (cell / grid.cols()) * ItemPickerModel.CELL;
            Entry e = entry(cell, grid.capacity());
            boolean selectable = e != null && e.allowed();
            boolean current = selectable && e.id().equals(selectedId);
            int border = current ? 0xff8cbdf0 : selectable && cell == hovered ? 0xffa6c9ec : 0xff424953;
            int fill = current ? 0xff36536d : selectable && cell == hovered ? 0xff34495d : 0xff1c2027;
            // Flat tiles are inexpensive even with a large registry.
            g.fill(sx, sy, sx + 22, sy + 22, border);
            g.fill(sx + 1, sy + 1, sx + 21, sy + 21, fill);
            if (selectable) {
                g.renderItem(e.icon(), sx + 3, sy + 3);
                if (inventory && e.count() > 1) {
                    String count = "" + e.count();
                    g.pose().pushPose();
                    try {
                        g.pose().translate(0, 0, 250);
                        g.drawString(font, count, sx + 20 - font.width(count), sy + 12, 0xffffffff, true);
                    } finally {
                        g.pose().popPose();
                    }
                }
            } else if (inventory && e != null && !e.allowed()) {
                g.drawCenteredString(font, "—", sx + 11, sy + 7, 0xff77818d);
            }
        }
        int detailY = y + h - 61;
        if (hover != null) {
            String name = hover.name() + (inventory ? " · 보유 " + hover.count() + "개" : "");
            g.drawString(font, font.plainSubstrByWidth(name, w), x, detailY, hover.allowed() ? 0xffeef3f9 : 0xffacb6c2,
                false);
            String info = hover.allowed() ? hover.id() : "이 기능에서 지원하지 않는 아이템";
            g.drawString(font, font.plainSubstrByWidth(info, w), x, detailY + 13, 0xffa8b8c8, false);
        } else {
            String label = inventory ? "일반 인벤토리 27칸 + 단축바 9칸" : "이름 또는 ID로 검색 · 휠로 페이지 이동";
            g.drawString(font, font.plainSubstrByWidth(label, w), x, detailY, 0xffb5cbdc, false);
            String info = inventory ? (copyNbt ? "아이템 ID 및 NBT 복사 · 실제 인벤토리 유지" : "선택만 진행 · 수량과 실제 아이템은 그대로 유지") : (copyNbt ? "등록된 아이템 · 인벤토리 선택 시 NBT 포함" : "바닐라 아이템 종류 선택 (NBT 미지원)");
            g.drawString(font, font.plainSubstrByWidth(info, w), x, detailY + 13, 0xff93a8bb, false);
        }
        if (!inventory && filtered.isEmpty())
            g.drawCenteredString(font, "검색 결과 없음", width / 2, grid.y() + grid.height() / 2 - 4, 0xffa1a9b6);
        g.drawString(font, "검색", x, y + 58, 0xffb5cbdc, false);
        renderControls(g, mx, my, d);
        String count = inventory ? "선택 가능 " + inventoryMatches + "칸" : (page + 1) + "/" + pageCount() + " · " + filtered.size() + "종";
        // Keep the count clear of the navigation and cancel buttons at the minimum studio size.
        g.drawCenteredString(font, font.plainSubstrByWidth(count, Math.max(1, inventory ? w - 84 : w - 150)), inventory ? x + (w - 70) / 2 : x + 68 + (w - 138) / 2,
            y + h - 22, 0xffbcd4e8);

    }

    @Override
    boolean clickUi(double mx, double my, int b) {
        if (b == 0) {
            var grid = grid();
            int cell = grid.indexAt(mx, my);
            if (cell >= 0) {
                pick(entry(cell, grid.capacity()));
                return true;
            }
        }
        return super.clickUi(mx, my, b);
    }

    @Override
    boolean scrollUi(double mx, double my, double delta) {
        var g = grid();
        if (!inventory && mx >= g.x() && mx < g.x() + g.width() && my >= g.y() && my < g.y() + g.height() && delta != 0) {
            move(delta < 0 ? 1 : - 1);
            return true;
        }
        return super.scrollUi(mx, my, delta);
    }

    @Override
    public void tick() {
        super.tick();
        AddonClient.poll();
        if (!active.getAsBoolean())
            minecraft.setScreen(parent);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
