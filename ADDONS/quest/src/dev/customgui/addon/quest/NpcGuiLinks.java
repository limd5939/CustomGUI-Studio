package dev.customgui.addon.quest;

import java.util.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;

/** Persistent administrator-managed, UUID-only GUI targets. */
final class NpcGuiLinks implements CommandExecutor {
    final QuestAddon owner;
    final Map<UUID, String> links = new LinkedHashMap<>();
    final LinkedHashMap<UUID, Long> opens = new LinkedHashMap<>();

    NpcGuiLinks(QuestAddon owner) {
        this.owner = owner;
    }

    static boolean gui(String s) {
        return s != null && s.matches("[\\p{L}\\p{N}_-]{1,64}");
    }

    static UUID uuid(String s) {
        return NpcInteractions.validUuid(s) && !s.isEmpty() ? UUID.fromString(s) : null;
    }

    void load() {
        var section = owner.getConfig().getConfigurationSection("npcGui");
        if (section == null)
            return;
        for (String k : section.getKeys(false)) {
            if (links.size() >= 512)
                break;
            UUID id = uuid(k);
            String g = section.getString(k);
            if (id != null && gui(g))
                links.put(id, g);
        }
    }

    void open(Player p, Entity e) {
        String target = links.get(e.getUniqueId());
        if (target == null || !p.getName().matches("[A-Za-z0-9_]{1,16}"))
            return;
        long now = System.nanoTime();
        Long last = opens.get(p.getUniqueId());
        if (last != null && now - last < 1_000_000_000L)
            return;
        opens.put(p.getUniqueId(), now);
        while (opens.size() > 512)
            opens.remove(opens.keySet().iterator().next());
        owner.getServer().getScheduler().runTask(owner, () -> {
            if (p.isOnline() && owner.isEnabled() && target.equals(links.get(e.getUniqueId())) && p.hasPermission("cguiquestdemo.use")) {
                if (!owner.getServer().dispatchCommand(owner.getServer().getConsoleSender(), "cguiopen " + p.getName() + " " + target))
                    p.sendMessage("CustomGUI: GUI 연결을 확인하세요.");
            }
        });
    }

    void quit(UUID p) {
        opens.remove(p);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.hasPermission("cguiquestdemo.admin"))
            return true;
        try {
            if (args.length == 1 && args[0].equalsIgnoreCase("list")) {
                sender.sendMessage("NPC GUI 연결 " + links.size() + "개");
                links.forEach((id, g) -> sender.sendMessage(id + " → " + g));
                return true;
            }
            if (args.length < 2)
                return false;
            UUID id = uuid(args[1]);
            if (id == null) {
                sender.sendMessage("UUID 형식 오류");
                return true;
            }
            if (args[0].equalsIgnoreCase("bind") && args.length == 3 && gui(args[2])) {
                if (!links.containsKey(id) && links.size() >= 512) {
                    sender.sendMessage("NPC 연결 최대 512개");
                    return true;
                }
                links.put(id, args[2]);
                owner.getConfig().set("npcGui." + id, args[2]);
                owner.saveConfig();
                sender.sendMessage("NPC GUI 연결: " + args[2]);
                return true;
            }
            if (args[0].equalsIgnoreCase("unbind") && args.length == 2) {
                links.remove(id);
                owner.getConfig().set("npcGui." + id, null);
                owner.saveConfig();
                sender.sendMessage("NPC GUI 연결 제거");
                return true;
            }
        } catch (RuntimeException e) {
            sender.sendMessage("NPC 연결 설정 실패");
        }
        return false;
    }
}
