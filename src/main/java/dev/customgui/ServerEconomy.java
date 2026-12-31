package dev.customgui;

import com.google.gson.*;
import com.mojang.brigadier.arguments.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import java.nio.file.*;
import java.util.*;
import java.io.*;

@Mod.EventBusSubscriber(modid = "customgui")
public final class ServerEconomy {
    static final Path ROOT = FMLPaths.CONFIGDIR.get().resolve("customgui");
    static Path root(ServerPlayer player) {
        var server = player.getServer();
        return StorageScope.server(ROOT, server.isDedicatedServer(), server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT));
    }
    static final Gson G = new GsonBuilder().setPrettyPrinting().create();
    static final String KEY = "customgui_balance";

    static class Settings {
        String economy = "internal";
        long initialBalance = 10000;
    }

    static Settings settings(ServerPlayer p) throws Exception {
        Files.createDirectories(root(p));
        Path f = root(p).resolve("economy.json");
        if (!Files.exists(f))
            Files.writeString(f, G.toJson(new Settings()), StandardOpenOption.CREATE_NEW);
        Settings s = G.fromJson(Files.readString(f), Settings.class);
        if (s == null || s.initialBalance < 0 || s.initialBalance > 1000000000L)
            throw new IOException("경제 설정 오류");
        return s;
    }

    static long internal(ServerPlayer p) throws Exception {
        var d = p.getPersistentData();
        if (!d.contains(KEY))
            d.putLong(KEY, settings(p).initialBalance);
        return d.getLong(KEY);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        Sync.drop(e.getEntity().getUUID());
        Sync.opened.remove(e.getEntity().getUUID());
        DynamicSessions.close(e.getEntity().getUUID());
        Sync.clearOpenTime(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void clone(PlayerEvent.Clone e) {
        if (e.getOriginal().getPersistentData().contains(KEY))
            e.getEntity().getPersistentData().putLong(KEY, e.getOriginal().getPersistentData().getLong(KEY));
    }

    static class Bank {
        final ServerPlayer p;
        final Object provider, offline;
        final Class<?> api, offlineType;

        Bank(ServerPlayer p, String mode) throws Exception {
            this.p = p;
            Object pr = null, off = null;
            Class<?> a = null, o = null;
            if (!mode.equals("internal")) {
                try {
                    Class<?> b = Class.forName("org.bukkit.Bukkit");
                    Object sm = b.getMethod("getServicesManager").invoke(null);
                    Class<?> smType = Class.forName("org.bukkit.plugin.ServicesManager");
                    Object pm = b.getMethod("getPluginManager").invoke(null);
                    Object vault = Class.forName("org.bukkit.plugin.PluginManager").getMethod("getPlugin", String.class).invoke(pm,
                        "Vault");
                    if (vault == null)
                        throw new IOException("Vault 없음");
                    ClassLoader cl = vault.getClass().getClassLoader();
                    a = Class.forName("net.milkbowl.vault.economy.Economy", true, cl);
                    pr = smType.getMethod("load", Class.class).invoke(sm, a);
                    if (pr == null)
                        throw new IOException("Vault 경제 제공자 없음");
                    o = Class.forName("org.bukkit.OfflinePlayer");
                    off = b.getMethod("getOfflinePlayer", UUID.class).invoke(null, p.getUUID());
                } catch (Exception ex) {
                    if (!mode.equals("auto"))
                        throw new IOException("Vault 연동 실패: " + ex.getMessage());
                    pr = null;
                }
            }
            provider = pr;
            offline = off;
            api = a;
            offlineType = o;
        }

        double balance() throws Exception {
            return provider == null ? internal(p) : ((Number) api.getMethod("getBalance", offlineType).invoke(provider,
                offline)).doubleValue();
        }

        void change(long delta) throws Exception {
            if (delta == 0)
                return;
            if (provider == null) {
                long n = Math.addExact(internal(p), delta);
                if (n < 0)
                    throw new IOException("잔액 부족");
                p.getPersistentData().putLong(KEY, n);
                return;
            }
            Object r = api.getMethod(delta < 0 ? "withdrawPlayer" : "depositPlayer", offlineType, double.class).invoke(provider,
                offline, (double) Math.abs(delta));
            if (!Boolean.TRUE.equals(r.getClass().getMethod("transactionSuccess").invoke(r)))
                throw new IOException("Vault 거래 실패");
        }
    }

    static String mode(ServerPlayer p, JsonObject layout) throws Exception {
        String m = layout.has("economy") ? layout.get("economy").getAsString() : "default";
        if (m.equals("default"))
            m = settings(p).economy;
        if (!List.of("auto", "internal", "vault").contains(m))
            throw new IOException("경제 시스템 오류");
        return m;
    }

    static JsonObject layout(ServerPlayer p, String n) throws Exception {
        if (!n.matches("[\\p{L}\\p{N}_-]{1,64}"))
            throw new IOException("GUI 이름 오류");
        Path f = root(p).resolve("layouts").resolve(n + ".json");
        if (!Files.isRegularFile(f) || Files.size(f) > 4 * 1024 * 1024)
            throw new IOException("서버에 등록된 GUI 없음");
        return G.fromJson(Files.readString(f), JsonObject.class);
    }

    static void msg(ServerPlayer p, String s) {
        p.sendSystemMessage(Component.literal("CustomGUI: " + s));
    }

    static void trade(ServerPlayer p, String name, int index, boolean buy) throws Exception {
        trade(p, name, index, buy, 1);
    }

    static void trade(ServerPlayer p, String name, int index, boolean buy, int units) throws Exception {
        AddonModules.require(p.getUUID());
        JsonObject l = layout(p, name);
        if (!Objects.equals(Sync.opened.get(p.getUUID()), Sync.revision(p, name)))
            throw new IOException("GUI를 다시 열어주세요");
        JsonArray arr = l.getAsJsonArray("elements");
        if (index < 0 || index >= arr.size())
            throw new IOException("상품 없음");
        if (DynamicServer.isTemplateElement(l, index))
            throw new IOException("반복 템플릿은 거래할 수 없습니다");
        JsonObject a = arr.get(index).getAsJsonObject();
        if (!a.get("type").getAsString().equals("slot") || !a.has(buy ? "buy" : "sell") || !a.get(buy ? "buy" : "sell").getAsBoolean())
            throw new IOException("거래 비활성화");
        int q = a.get("quantity").getAsInt();
        long price = a.get(buy ? "buyPrice" : "sellPrice").getAsLong();
        if (q < 1 || q > 64 || price < 0 || price > 1000000000L)
            throw new IOException("상품 설정 오류");
        if (units < 1 || units > Math.min(4096, a.has("maxUnits") ? a.get("maxUnits").getAsInt() : 64))
            throw new IOException("수량 오류");
        q = Math.multiplyExact(q, units);
        price = Math.multiplyExact(price, units);
        Stock stock = buy ? new Stock(name, a, p, q) : null;
        var id = new ResourceLocation(a.get("value").getAsString());
        if (!BuiltInRegistries.ITEM.containsKey(id))
            throw new IOException("아이템 없음");
        ItemStack item = new ItemStack(BuiltInRegistries.ITEM.get(id));
        if (a.has("nbt") && !a.get("nbt").getAsString().isBlank())
            item.setTag(TagParser.parseTag(a.get("nbt").getAsString()));
        if (item.isEmpty())
            throw new IOException("빈 상품");
        Bank bank = new Bank(p, mode(p, l));
        executeTrade(p, item, q, price, buy, bank, stock);
        try {
            Files.writeString(root(p).resolve("transactions.log"), java.time.Instant.now() + " " + p.getUUID() + " " + name + " " + index + " " + (buy ? "BUY" : "SELL") + " " + q + " " + price + "\n",
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            msg(p, "거래 기록 저장 실패");
        }
        // A post-transaction balance display failure must not turn a completed trade into a failure.
        try { msg(p,"거래 완료 / 잔액: "+bank.balance()); }
        catch(Exception ex){ msg(p,"거래 완료 · 잔액 조회 실패"); }
    }

    /** Shared, server-thread inventory and bank transaction used for both slots and catalog rows. */
    static void executeTrade(ServerPlayer p, ItemStack item, int q, long price, boolean buy, Bank bank, Stock stock) throws Exception {
        var inv = p.getInventory();
        int capacity = 0;
        for (var st : inv.items) {
            if (buy) {
                if (st.isEmpty())
                    capacity += Math.min(inv.getMaxStackSize(), item.getMaxStackSize());
                else if (ItemStack.isSameItemSameTags(st, item))
                    capacity += Math.max(0, Math.min(inv.getMaxStackSize(), st.getMaxStackSize()) - st.getCount());
            } else if (ItemStack.isSameItemSameTags(st, item))
                capacity += st.getCount();
        }
        if (capacity < q)
            throw new IOException(buy ? "인벤토리 공간 부족" : "아이템 부족");
        if (buy) {
            double balance = bank.balance();
            if (!Double.isFinite(balance) || balance < price) throw new IOException("잔액 부족");
        }
        var snapshot = new ArrayList<ItemStack>();
        for (var st : inv.items)
            snapshot.add(st.copy());
        long delta = buy ? -price : price;
        bank.change(delta);
        try {
            int left = q;
            for (int i = 0; i < inv.items.size() && left > 0; i++) {
                var st = inv.items.get(i);
                if (buy) {
                    if (st.isEmpty()) {
                        int n = Math.min(left, Math.min(inv.getMaxStackSize(), item.getMaxStackSize()));
                        var part = item.copy();
                        part.setCount(n);
                        inv.items.set(i, part);
                        left -= n;
                    } else if (ItemStack.isSameItemSameTags(st, item)) {
                        int n = Math.min(left, Math.max(0, Math.min(inv.getMaxStackSize(), st.getMaxStackSize()) - st.getCount()));
                        st.grow(n);
                        left -= n;
                    }
                } else if (ItemStack.isSameItemSameTags(st, item)) {
                    int n = Math.min(left, st.getCount());
                    st.shrink(n);
                    left -= n;
                }
            }
            if (left != 0)
                throw new IOException("거래 수량 불일치");
            if (stock != null)
                stock.commit();
        } catch (Exception ex) {
            for (int i = 0; i < snapshot.size(); i++)
                inv.items.set(i, snapshot.get(i));
            bank.change(-delta);
            throw ex;
        }
        inv.setChanged();
        p.containerMenu.broadcastChanges();
    }

    static class Stock {
        final Path file;
        final JsonObject data;
        final String player;
        final int q;
        final boolean limited;

        Stock(String name, JsonObject a, ServerPlayer p, int q) throws Exception {
            this.q = q;
            player = p.getUUID().toString();
            int personal = a.has("personalLimit") ? a.get("personalLimit").getAsInt() : 0, global = a.has("globalLimit") ? a.get("globalLimit").getAsInt() : 0;
            limited = personal > 0 || global > 0;
            String id = a.has("stockId") ? a.get("stockId").getAsString() : "";
            if (limited && !id.matches("[a-f0-9-]{36}"))
                throw new IOException("재고 ID 오류: 상품 설정을 다시 저장하세요");
            file = root(p).resolve("stock").resolve(name + "_" + id + ".json");
            data = limited && Files.exists(file) ? G.fromJson(Files.readString(file), JsonObject.class) : new JsonObject();
            if (q > 0 && global > 0 && Math.addExact(count("total"), q) > global)
                throw new IOException("서버 재고 부족");
            if (q > 0 && personal > 0 && Math.addExact(count(player), q) > personal)
                throw new IOException("인당 구매 제한 초과");
        }

        long count(String key) {
            return data.has(key) ? data.get(key).getAsLong() : 0;
        }

        void commit() throws Exception {
            if (!limited)
                return;
            data.addProperty("total", Math.addExact(count("total"), q));
            data.addProperty(player, Math.addExact(count(player), q));
            Files.createDirectories(file.getParent());
            Path tmp = Files.createTempFile(file.getParent(), "stock", ".tmp");
            try {
                Files.writeString(tmp, G.toJson(data));
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(tmp);
            }
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        var root = Commands.literal("cguieconomy").requires(s -> AddonModules.shop());
        root.then(Commands.literal("balance").executes(c -> {
            try {
                var p = c.getSource().getPlayerOrException();
                AddonModules.require(p.getUUID());
                msg(p, "잔액: " + new Bank(p, settings(p).economy).balance());
                return 1;
            } catch (Exception ex) {
                c.getSource().sendFailure(Component.literal(ex.getMessage()));
                return 0;
            }
        }));
        root.then(Commands.literal("trade").then(Commands.argument("layout", StringArgumentType.word()).then(Commands.argument("index",
            IntegerArgumentType.integer(0, 499)).then(Commands.argument("side", StringArgumentType.word()).executes(c -> {
            try {
                String side = StringArgumentType.getString(c, "side");
                if (!List.of("buy", "sell").contains(side))
                    throw new IOException("거래 방향 오류");
                trade(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "layout"), IntegerArgumentType.getInteger(c,
                    "index"), side.equals("buy"));
                return 1;
            } catch (Exception ex) {
                c.getSource().sendFailure(Component.literal("CustomGUI: " + ex.getMessage()));
                return 0;
            }
        })))));
        for (String op : List.of("give", "take", "set"))
            root.then(Commands.literal(op).requires(s -> s.hasPermission(2)).then(Commands.argument("player", EntityArgument.player()).then(Commands.argument("amount",
                LongArgumentType.longArg(0, 1000000000L)).executes(c -> {
                try {
                    var p = EntityArgument.getPlayer(c, "player");
                    long amount = LongArgumentType.getLong(c, "amount");
                    long old = internal(p);
                    long next = op.equals("set") ? amount : op.equals("give") ? Math.addExact(old, amount) : Math.max(0,
                        old - amount);
                    p.getPersistentData().putLong(KEY, next);
                    msg(p, "자체 잔액: " + next);
                    return 1;
                } catch (Exception ex) {
                    c.getSource().sendFailure(Component.literal(ex.getMessage()));
                    return 0;
                }
            }))));
        e.getDispatcher().register(root);
    }
}
