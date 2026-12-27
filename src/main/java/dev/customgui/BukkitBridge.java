package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.lang.reflect.*;
import java.util.*;

/** Optional server-only bridge. No Bukkit types are linked at class verification time. */
// Optional Bukkit service discovery and JDK-only data exchange across class loaders.
final class BukkitBridge {
    static final String SERVICE = "dev.customgui.bukkit.api.DynamicListProvider";
    static final int MAX_KEYS = 128;

    record Binding(Class<?> contract, Object provider, Object owner, Method enabled) {
        boolean same(Binding b) {
            return b != null && contract == b.contract && provider == b.provider && owner == b.owner;
        }

        boolean active() {
            try {
                return Boolean.TRUE.equals(enabled.invoke(owner));
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }

        boolean clickable(String key) throws ReflectiveOperationException {
            return active() && Boolean.TRUE.equals(contract.getMethod("clickable", String.class).invoke(provider, key));
        }

        boolean supportsSlotShop(String key) {
            try {
                return active() && ShopCatalog.CAPABILITY.equals(capability(key)) && Boolean.TRUE.equals(contract.getMethod("supportsSlotShop",
                    String.class).invoke(provider, key));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                return false;
            }
        }

        boolean authorizeSlotShop(String key, UUID player) {
            try {
                return supportsSlotShop(key) && Boolean.TRUE.equals(contract.getMethod("authorizeSlotShop", String.class,
                    UUID.class).invoke(provider, key, player));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                return false;
            }
        }

        String capability(String key) {
            try {
                Object v = contract.getMethod("capability", String.class).invoke(provider, key);
                return active() && (ShopCatalog.CAPABILITY.equals(v) || QuestCatalog.CAPABILITY.equals(v)) ? (String) v : "";
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return "";
            }
        }

        List<DynamicListApi.Row> rows(String key, DynamicListApi.Context c, int limit) throws ReflectiveOperationException {
            if (!active())
                return List.of();
            Object result = contract.getMethod("rows", String.class, UUID.class, String.class, String.class, String.class,
                int.class).invoke(provider, key, c.playerId(), c.playerName(), c.layout(), c.containerId(), limit);
            return decodeRows(result, limit);
        }

        List<DynamicListApi.Row> configuredRows(String key, DynamicListApi.Context c, int limit, List<ShopCatalog.Product> products) throws ReflectiveOperationException {
            if (!active() || !ShopCatalog.CAPABILITY.equals(capability(key)))
                return List.of();
            Object result = contract.getMethod("configuredRows", String.class, UUID.class, String.class, String.class, String.class,
                int.class, List.class).invoke(provider, key, c.playerId(), c.playerName(), c.layout(), c.containerId(),
                limit, ShopCatalog.wire(products));
            return decodeRows(result, limit);
        }

        List<DynamicListApi.Row> questRows(String key, DynamicListApi.Context c, int limit, List<QuestCatalog.Quest> quests) throws ReflectiveOperationException {
            if (!active() || !QuestCatalog.CAPABILITY.equals(capability(key)))
                return List.of();
            return decodeRows(contract.getMethod("configuredRows", String.class, UUID.class, String.class, String.class,
                String.class, int.class, List.class).invoke(provider, key, c.playerId(), c.playerName(), c.layout(), c.containerId(),
                limit, QuestCatalog.wire(quests)), limit);
        }

        DynamicListApi.ClickResult questClick(String key, DynamicListApi.Context c, String rowId, List<QuestCatalog.Quest> quests) throws ReflectiveOperationException {
            if (!active() || !QuestCatalog.CAPABILITY.equals(capability(key)))
                return DynamicListApi.ClickResult.reject("퀘스트 애드온 비활성화");
            return decodeClick(contract.getMethod("configuredClick", String.class, UUID.class, String.class, String.class,
                String.class, String.class, List.class).invoke(provider, key, c.playerId(), c.playerName(), c.layout(),
                c.containerId(), rowId, QuestCatalog.wire(quests)));
        }

        static List<DynamicListApi.Row> decodeRows(Object result, int limit) {
            if (!(result instanceof List<?> list))
                throw new IllegalArgumentException("Invalid row list");
            List<DynamicListApi.Row> rows = new ArrayList<>();
            int seen = 0;
            for (Object value : list) {
                if (++ seen > 1000 || rows.size() >= Math.max(1, Math.min(100, limit)))
                    break;
                if (!(value instanceof Map<?, ?> map))
                    continue;
                String id = string(map, "id");
                if (id.isBlank())
                    continue;
                Map<String, String> fields = new LinkedHashMap<>();
                if (map.get("fields") instanceof Map<?, ?> custom) {
                    int i = 0;
                    for (var f : custom.entrySet()) {
                        if (++ i > 64 || fields.size() >= 8)
                            break;
                        if (f.getKey() instanceof String k && f.getValue() instanceof String v && k.matches("[a-z0-9_]{1,24}"))
                            fields.put(k, v);
                    }
                }
                rows.add(new DynamicListApi.Row(id, string(map, "title"), string(map, "detail"), string(map, "itemId"),
                    fields));
            }
            return DynamicListApi.sanitize(rows, limit);
        }

        DynamicListApi.ClickResult click(String key, DynamicListApi.Context c, String rowId) throws ReflectiveOperationException {
            if (!active())
                return DynamicListApi.ClickResult.reject("애드온 비활성화");
            Object result = contract.getMethod("click", String.class, UUID.class, String.class, String.class, String.class,
                String.class).invoke(provider, key, c.playerId(), c.playerName(), c.layout(), c.containerId(), rowId);
            return decodeClick(result);
        }

        DynamicListApi.ClickResult configuredClick(String key, DynamicListApi.Context c, String rowId, List<ShopCatalog.Product> products) throws ReflectiveOperationException {
            if (!active() || !ShopCatalog.CAPABILITY.equals(capability(key)))
                return DynamicListApi.ClickResult.reject("상점 애드온 비활성화");
            Object result = contract.getMethod("configuredClick", String.class, UUID.class, String.class, String.class,
                String.class, String.class, List.class).invoke(provider, key, c.playerId(), c.playerName(), c.layout(),
                c.containerId(), rowId, ShopCatalog.wire(products));
            return decodeClick(result);
        }

        static DynamicListApi.ClickResult decodeClick(Object result) {
            if (!(result instanceof Map<?, ?> map))
                return DynamicListApi.ClickResult.reject("애드온 응답 오류");
            boolean ok = Boolean.TRUE.equals(map.get("accepted"));
            return new DynamicListApi.ClickResult(ok, DynamicListApi.clean(string(map, "message"), 160), Boolean.TRUE.equals(map.get("refresh")));
        }
    }

    static String string(Map<?, ?> m, String key) {
        Object o = m.get(key);
        return o instanceof String s ? s : "";
    }

    record Catalog(Map<String, Binding> sources, Set<String> conflicts, String status) {
        static Catalog absent() {
            return new Catalog(Map.of(), Set.of(), "");
        }
    }

    // Works with service class definitions from separate plugin class loaders; no casts to that service type.
    static Catalog discover() {
        try {
            Class<?> b = Class.forName("org.bukkit.Bukkit");
            if (!Boolean.TRUE.equals(b.getMethod("isPrimaryThread").invoke(null)))
                return Catalog.absent();
            Object manager = b.getMethod("getServicesManager").invoke(null);
            if (manager == null)
                return Catalog.absent();
            Class<?> sm = Class.forName("org.bukkit.plugin.ServicesManager");
            Class<?> rsp = Class.forName("org.bukkit.plugin.RegisteredServiceProvider");
            Class<?> plugin = Class.forName("org.bukkit.plugin.Plugin");
            return scan(manager, sm, rsp, plugin);
        } catch (ClassNotFoundException | LinkageError e) {
            return Catalog.absent();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new Catalog(Map.of(), Set.of(), "Bukkit 서비스 연결 실패");
        }
    }

    static Catalog scan(Object manager, Class<?> sm, Class<?> rsp, Class<?> plugin) throws ReflectiveOperationException {
        Map<String, Binding> out = new LinkedHashMap<>();
        Set<String> conflict = new HashSet<>();
        var known = (Collection<?>) sm.getMethod("getKnownServices").invoke(manager);
        Method getRegistrations = sm.getMethod("getRegistrations", Class.class), getProvider = rsp.getMethod("getProvider"), getPlugin = rsp.getMethod("getPlugin"),
            enabled = plugin.getMethod("isEnabled");
        int examined = 0;
        for (Object c : known) {
            if (!(c instanceof Class<?> service) || !SERVICE.equals(service.getName()))
                continue;
            var registrations = (Collection<?>) getRegistrations.invoke(manager, service);
            for (Object r : registrations) {
                if (++ examined > MAX_KEYS)
                    return new Catalog(Map.copyOf(out), Set.copyOf(conflict), "Bukkit 서비스 수 초과");
                try {
                    Object provider = getProvider.invoke(r), owner = getPlugin.invoke(r);
                    if (provider == null || owner == null || !service.isInstance(provider) || !Boolean.TRUE.equals(enabled.invoke(owner)))
                        continue;
                    Binding binding = new Binding(service, provider, owner, enabled);
                    Object result = service.getMethod("keys").invoke(provider);
                    if (!(result instanceof String[] keys))
                        continue;
                    Set<String> unique = new HashSet<>();
                    for (int i = 0; i < Math.min(128, keys.length); i++) {
                        String key = keys[i];
                        if (!DynamicListApi.validKey(key) || key.startsWith("customgui:") || !unique.add(key) || conflict.contains(key))
                            continue;
                        Binding previous = out.get(key);
                        if (previous != null) {
                            if (!previous.same(binding)) {
                                out.remove(key);
                                conflict.add(key);
                            }
                            continue;
                        }
                        if (out.size() + conflict.size() >= MAX_KEYS)
                            continue;
                        out.put(key, binding);
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                    /* one broken addon must not block other providers */
                }
            }
        }
        return new Catalog(Map.copyOf(out), Set.copyOf(conflict), "");
    }
}
