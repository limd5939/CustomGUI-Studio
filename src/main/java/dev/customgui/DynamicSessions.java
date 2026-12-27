package dev.customgui;

import java.util.*;
import dev.customgui.api.DynamicListApi;

/** Main-server-thread session binding. A click may only reference a row sent to that player. */
final class DynamicSessions {
    record Bucket(String provider, DynamicListApi.Context context, int limit, Set<String> ids, Object identity, List<ShopCatalog.Product> products,
        List<QuestCatalog.Quest> quests) {
        Bucket(String provider, DynamicListApi.Context context, int limit, Set<String> ids, Object identity, List<ShopCatalog.Product> products) {
            this(provider, context, limit, ids, identity, products, List.of());
        }

        Bucket(String provider, DynamicListApi.Context context, int limit, Set<String> ids, Object identity) {
            this(provider, context, limit, ids, identity, List.of());
        }

        Bucket(String provider, DynamicListApi.Context context, int limit, Set<String> ids) {
            this(provider, context, limit, ids, DynamicListApi.registrationIdentity(provider));
        }
    }

    static final long TTL = 30L * 60 * 1_000_000_000L;

    static final class Session {
        final UUID player;
        final String name, revision, token;
        Map<String, Bucket> buckets = Map.of();
        final Map<String, String> demoSelected = new HashMap<>();
        long touched, lastClick, lastRefresh;

        Session(UUID p, String name, String rev, long now) {
            player = p;
            this.name = name;
            revision = rev;
            token = UUID.randomUUID().toString();
            touched = now;
        }

        boolean matches(String n, String rev, String t, long now) {
            return name.equals(n) && revision.equals(rev) && token.equals(t) && now - touched < TTL;
        }

        boolean click(long now) {
            if (lastClick != 0 && now - lastClick < 300_000_000L)
                return false;
            lastClick = now;
            touched = now;
            return true;
        }

        boolean refresh(long now) {
            if (lastRefresh != 0 && now - lastRefresh < 1_000_000_000L)
                return false;
            lastRefresh = now;
            touched = now;
            return true;
        }

        Bucket allowed(String container, String id) {
            Bucket b = buckets.get(container);
            return b != null && b.ids().contains(id) ? b : null;
        }
    }

    private static final LinkedHashMap<UUID, Session> active = new LinkedHashMap<>();

    static Session begin(UUID player, String name, String revision, long now) {
        active.entrySet().removeIf(e -> now - e.getValue().touched >= TTL);
        active.remove(player);
        while (active.size() >= 256)
            active.remove(active.keySet().iterator().next());
        Session s = new Session(player, name, revision, now);
        active.put(player, s);
        return s;
    }

    static Session get(UUID p) {
        return active.get(p);
    }

    static void close(UUID p) {
        active.remove(p);
    }
}
