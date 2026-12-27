package dev.customgui.addon;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/** All-or-nothing storage-only barter plan. No world drops, armor, offhand or NBT stripping. */
public final class InventoryPlan {
    private InventoryPlan() {}

    static ItemStack[] copy(ItemStack[] items) {
        ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++)
            out[i] = items[i] == null ? null : items[i].clone();
        return out;
    }

    static boolean empty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }

    public static int count(PlayerInventory inventory, Material material) {
        int n = 0;
        ItemStack probe = new ItemStack(material);
        for (ItemStack a : inventory.getStorageContents())
            if (!empty(a) && a.isSimilar(probe))
                n += a.getAmount();
        return n;
    }

    public static ItemStack[] exchange(PlayerInventory inventory, Material cost, int quantity, Material reward, int amount) {
        if (quantity < 1 || quantity > 4096 || amount < 1 || amount > 4096 || cost.isAir() || reward.isAir())
            return null;
        ItemStack[] next = copy(inventory.getStorageContents());
        ItemStack payment = new ItemStack(cost);
        int left = quantity;
        for (int i = 0; i < next.length && left > 0; i++) {
            ItemStack a = next[i];
            if (empty(a) || !a.isSimilar(payment))
                continue;
            int take = Math.min(left, a.getAmount());
            left -= take;
            if (take == a.getAmount())
                next[i] = null;
            else
                a.setAmount(a.getAmount() - take);
        }
        if (left > 0)
            return null;
        return insert(inventory, next, reward, amount);
    }

    public static ItemStack[] reward(PlayerInventory inventory, Material reward, int amount) {
        if (amount < 1 || amount > 4096 || reward.isAir())
            return null;
        return insert(inventory, copy(inventory.getStorageContents()), reward, amount);
    }

    private static ItemStack[] insert(PlayerInventory inventory, ItemStack[] next, Material reward, int amount) {
        ItemStack product = new ItemStack(reward);
        int max = Math.max(1, Math.min(product.getMaxStackSize(), inventory.getMaxStackSize())), left = amount;
        for (ItemStack a : next) {
            if (empty(a) || !a.isSimilar(product))
                continue;
            int add = Math.min(left, Math.max(0, max - a.getAmount()));
            a.setAmount(a.getAmount() + add);
            left -= add;
            if (left == 0)
                break;
        }
        for (int i = 0; i < next.length && left > 0; i++)
            if (empty(next[i])) {
                int add = Math.min(max, left);
                ItemStack stack = product.clone();
                stack.setAmount(add);
                next[i] = stack;
                left -= add;
            }
        return left == 0 ? next : null;
    }
}
