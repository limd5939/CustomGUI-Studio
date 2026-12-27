package dev.customgui.addon.quest;

import dev.customgui.bukkit.api.DynamicListProvider;
import dev.customgui.addon.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.IOException;

/** Stand-alone example: personal one-time delivery quests. Completion persists by UUID. */
public final class QuestAddon extends JavaPlugin implements DynamicListProvider, Listener {
    static final String KEY = "cgui_quest:quests", CATALOG = "cgui_quest:catalog";

    record Quest(String id, String title, Material item, int count, Material reward, int rewardCount, boolean location,
        boolean atTarget, String target, String npcName, String npcUuid) {
        boolean npc() {
            return !npcName.isBlank();
        }

        Quest(String id, String title, Material item, int count, Material reward, int rewardCount, boolean location, boolean atTarget,
            String target) {
            this(id, title, item, count, reward, rewardCount, location, atTarget, target, "", "");
        }

        Quest(String id, String title, Material item, int count, Material reward, int rewardCount) {
            this(id, title, item, count, reward, rewardCount, false, false, "");
        }
    }

    static final List<Quest> QUESTS = List.of(new Quest("wood", "참나무 납품", Material.OAK_LOG, 5, Material.EMERALD, 2), new Quest("stone",
        "조약돌 납품", Material.COBBLESTONE, 8, Material.BREAD, 3), new Quest("coal", "석탄 납품", Material.COAL, 4, Material.TORCH,
        12));
    final Set<String> completed = new HashSet<>();
    Path path;
    final NpcInteractions interactions = new NpcInteractions();
    final NpcGuiLinks guiLinks = new NpcGuiLinks(this);
    boolean citizensWarning;

    @Override
    public void onEnable() {
        path = getDataFolder().toPath().resolve("completed.txt");
        try {
            Files.createDirectories(path.getParent());
            if (Files.exists(path)) {
                if (Files.size(path) > 8 * 1024 * 1024)
                    throw new IOException("completion file too large");
                for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                    if (!line.matches("[a-f0-9-]{36} [a-z0-9_-]{1,64}"))
                        throw new IOException("invalid completion record");
                    completed.add(line);
                }
            }
        } catch (IOException ex) {
            getLogger().severe("Could not load completion records: " + ex.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getPluginManager().registerEvents(this, this);
        registerCitizens();
        guiLinks.load();
        if (getCommand("cguinpc") != null)
            getCommand("cguinpc").setExecutor(guiLinks);
        getServer().getServicesManager().register(DynamicListProvider.class, this, this, ServicePriority.Normal);
        getLogger().info("CustomGUI API sources: " + CATALOG + ", " + KEY);
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);
        interactions.clear();
    }

    @Override
    public String[] keys() {
        return new String[] {
            CATALOG, KEY
        };
    }

    @Override
    public boolean clickable(String key) {
        return KEY.equals(key) || CATALOG.equals(key);
    }

    @Override
    public String capability(String key) {
        return CATALOG.equals(key) ? "core_quest_v4" : "";
    }

    boolean met(UUID player, Quest q) {
        return interactions.recent(player, q.npcName(), q.npcUuid(), System.nanoTime());
    }

    void remember(Player p, Entity entity, String name) {
        if (p != null && entity != null && p.isOnline() && p.hasPermission("cguiquestdemo.use")) {
            interactions.remember(p.getUniqueId(), entity.getUniqueId(), name, System.nanoTime());
            guiLinks.open(p, entity);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND)
            return;
        Entity e = event.getRightClicked();
        boolean npc = e.hasMetadata("NPC");
        if (e instanceof Player && !npc)
            return;
        String name = e.getCustomName();
        if (name == null && npc)
            name = e.getName();
        if (name != null)
            remember(event.getPlayer(), e, name);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        interactions.clear(event.getPlayer().getUniqueId());
        guiLinks.quit(event.getPlayer().getUniqueId());
    }

    /** Optional Citizens bridge, no hard dependency or client-side interaction proof. */
    void registerCitizens() {
        var manager = getServer().getPluginManager();
        var citizens = manager.getPlugin("Citizens");
        if (citizens == null || !citizens.isEnabled())
            return;
        try {
            ClassLoader loader = citizens.getClass().getClassLoader();
            Class<? extends Event> eventType = Class.forName("net.citizensnpcs.api.event.NPCRightClickEvent", false, loader).asSubclass(Event.class);
            var getClicker = eventType.getMethod("getClicker");
            var getNPC = eventType.getMethod("getNPC");
            var npcType = Class.forName("net.citizensnpcs.api.npc.NPC", false, loader);
            var getName = npcType.getMethod("getName");
            var getEntity = npcType.getMethod("getEntity");
            manager.registerEvent(eventType, this, EventPriority.MONITOR, (listener, event) -> {
                try {
                    Object n = getNPC.invoke(event);
                    Object clicker = getClicker.invoke(event);
                    Object entity = getEntity.invoke(n);
                    if (clicker instanceof Player player && entity instanceof Entity e)
                        remember(player, e, (String) getName.invoke(n));
                } catch (ReflectiveOperationException | RuntimeException ex) {
                    if (!citizensWarning) {
                        citizensWarning = true;
                        getLogger().warning("Citizens click bridge unavailable: " + ex.getClass().getSimpleName());
                    }
                }
            }, this, true);
            getLogger().info("Citizens NPC right-click bridge enabled");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            getLogger().warning("Citizens optional bridge unavailable; named entity events remain active: " + ex.getClass().getSimpleName());
        }
    }

    static Material material(Object value) {
        if (!(value instanceof String id) || !id.matches("minecraft:[a-z0-9_]{1,80}"))
            return null;
        Material m = Material.matchMaterial(id);
        return m != null && m.isItem() && !m.isAir() ? m : null;
    }

    static List<Quest> configured(List<Map<String, Object>> definitions) {
        if (definitions == null || definitions.size() > 100)
            return List.of();
        var list = new ArrayList<Quest>();
        var seen = new HashSet<String>();
        for (var raw : definitions) {
            if (raw == null)
                continue;
            if (!(raw.get("id") instanceof String id) || !id.matches("[a-zA-Z0-9_-]{1,80}") || !(raw.get("title") instanceof String title) || title.isBlank()
                || title.length() > 80)
                continue;
            if (!(raw.get("quantity") instanceof Integer count) || count < 1 || count > 64 || !(raw.get("rewardQuantity") instanceof Integer rewardCount)
                || rewardCount < 1 || rewardCount > 64)
                continue;
            Material item = material(raw.get("itemId")), reward = material(raw.get("rewardId"));
            if (item == null || reward == null || !seen.add(id))
                continue;
            Object kind = raw.getOrDefault("kind", "delivery");
            if ("location".equals(kind)) {
                if (!(raw.get("atTarget") instanceof Boolean reached) || item != Material.COMPASS || count != 1 || !(raw.get("target") instanceof String target)
                    || target.isBlank() || target.length() > 240)
                    continue;
                list.add(new Quest(id, title, item, count, reward, rewardCount, true, reached, target));
            } else if ("npc".equals(kind)) {
                if (item != Material.NAME_TAG || count != 1 || !(raw.get("npcName") instanceof String rawName) || !(raw.get("npcUuid") instanceof String npcUuid)
                    || !NpcInteractions.validUuid(npcUuid))
                    continue;
                String npcName = NpcInteractions.name(rawName);
                if (npcName.isBlank())
                    continue;
                list.add(new Quest(id, title, item, count, reward, rewardCount, false, false, "NPC: " + npcName, npcName,
                    npcUuid));
            } else if ("delivery".equals(kind))
                list.add(new Quest(id, title, item, count, reward, rewardCount));
        }
        return List.copyOf(list);
    }

    static String catalogState(UUID player, String layout, String id) {
        try {
            return player + " " + HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest((layout + "\n" + id).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    String key(UUID player, Quest q) {
        return player + " " + q.id();
    }

    Player player(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        return isEnabled() && p != null && p.isOnline() && p.hasPermission("cguiquestdemo.use") ? p : null;
    }

    @Override
    public List<Map<String, Object>> rows(String key, UUID uuid, String name, String layout, String container, int limit) {
        if (!KEY.equals(key) || !Bukkit.isPrimaryThread())
            return List.of();
        Player p = player(uuid);
        if (p == null)
            return List.of();
        return listRows(p, uuid, layout, limit, QUESTS, false);
    }

    @Override
    public List<Map<String, Object>> configuredRows(String key, UUID uuid, String name, String layout, String container,
        int limit, List<Map<String, Object>> definitions) {
        if (!CATALOG.equals(key) || !Bukkit.isPrimaryThread())
            return List.of();
        Player p = player(uuid);
        if (p == null)
            return List.of();
        return listRows(p, uuid, layout, limit, configured(definitions), true);
    }

    List<Map<String, Object>> listRows(Player p, UUID uuid, String layout, int limit, List<Quest> quests, boolean configured) {
        return quests.stream().limit(Math.max(0, Math.min(100, limit))).map(q -> {
            boolean done = completed.contains(configured ? catalogState(uuid, layout, q.id()) : key(uuid, q));
            int owned = q.npc() ? (met(uuid, q) ? 1 : 0) : q.location() ? (q.atTarget() ? 1 : 0) : Math.min(q.count(), InventoryPlan.count(p.getInventory(),
                q.item()));
            String progress = done ? q.count() + "/" + q.count() : owned + "/" + q.count();
            String status = done ? "완료" : q.npc() ? (owned == 1 ? "보상 수령 가능" : "NPC 우클릭 필요") : q.location() ? (q.atTarget() ? "보상 수령 가능" : "목표 위치로 이동") : owned >= q.count() ? "납품 가능" : "수집 중";
            return Rows.row(q.id(), q.title(), q.location() || q.npc() ? status + " · " + q.target() : status + " · " + progress + " · 보상 " + q.rewardCount() + " × " + q.reward().getKey().getKey(),
                q.item().getKey().toString(), Map.of("progress", progress, "status", status, "reward", q.rewardCount() + " × " + q.reward().getKey().getKey(),
                "target", q.target()));
        }).toList();
    }

    void write(Set<String> records) throws IOException {
        var tmp = Files.createTempFile(path.getParent(), "completed-", ".tmp");
        try {
            Files.write(tmp, new TreeSet<>(records), StandardCharsets.UTF_8);
            if (Files.size(tmp) > 8 * 1024 * 1024)
                throw new IOException("completion file size limit");
            try {
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    @Override
    public Map<String, Object> click(String key, UUID uuid, String name, String layout, String container, String id) {
        if (!KEY.equals(key) || !Bukkit.isPrimaryThread())
            return Rows.result(false, "잘못된 퀘스트 요청", false);
        Player p = player(uuid);
        if (p == null)
            return Rows.result(false, "퀘스트 권한 없음", false);
        Quest q = QUESTS.stream().filter(a -> a.id().equals(id)).findFirst().orElse(null);
        if (q == null)
            return Rows.result(false, "퀘스트 없음", true);
        return complete(p, q, key(uuid, q));
    }

    @Override
    public Map<String, Object> configuredClick(String key, UUID uuid, String name, String layout, String container, String id,
        List<Map<String, Object>> definitions) {
        if (!CATALOG.equals(key) || !Bukkit.isPrimaryThread())
            return Rows.result(false, "잘못된 퀘스트 요청", false);
        Player p = player(uuid);
        if (p == null)
            return Rows.result(false, "퀘스트 권한 없음", false);
        Quest q = configured(definitions).stream().filter(a -> a.id().equals(id)).findFirst().orElse(null);
        if (q == null)
            return Rows.result(false, "퀘스트 없음", true);
        return complete(p, q, catalogState(uuid, layout, q.id()));
    }

    Map<String, Object> complete(Player p, Quest q, String state) {
        if (completed.contains(state))
            return Rows.result(false, "이미 완료한 퀘스트", true);
        if (q.location() && !q.atTarget())
            return Rows.result(false, "목표 위치에 도달한 뒤 선택해 주세요", true);
        if (q.npc() && !met(p.getUniqueId(), q))
            return Rows.result(false, "대상 NPC를 먼저 우클릭해 주세요 (10분 이내)", true);
        var inv = p.getInventory();
        var next = q.location() || q.npc() ? InventoryPlan.reward(inv, q.reward(), q.rewardCount()) : InventoryPlan.exchange(inv,
            q.item(), q.count(), q.reward(), q.rewardCount());
        if (next == null)
            return Rows.result(false, q.location() || q.npc() ? "인벤토리 공간 부족" : "납품 아이템 또는 인벤토리 공간 부족", true);
        // Persist completion first. A crash between the two operations can leave completion without reward,
        // but never allow repeated claims by simply re-opening the GUI.
        try {
            Set<String> records = new HashSet<>(completed);
            records.add(state);
            write(records);
            completed.add(state);
        } catch (IOException ex) {
            getLogger().warning("Could not save quest completion: " + ex.getMessage());
            return Rows.result(false, "완료 저장 실패 · 아이템 변경 없음", false);
        }
        try {
            inv.setStorageContents(next);
        } catch (RuntimeException ex) {
            getLogger().severe("Inventory update failed after completion commit: " + state);
            return Rows.result(false, "인벤토리 반영 실패 · 관리자에게 문의", true);
        }
        return Rows.result(true, q.title() + " 완료 · 보상 지급", true);
    }
}
