package dev.customgui;

import com.google.gson.*;
import java.util.*;
import dev.customgui.api.DynamicListApi;
import net.minecraft.server.level.ServerPlayer;

/** Common-side JSON integration: no client GUI classes are loaded on dedicated servers. */
// Server-side dynamic row resolution and action validation; client data is not authoritative.
final class DynamicServer {
    static final Gson G = new Gson();

    static String str(JsonObject a, String k, String fallback) {
        try {
            return a.has(k) && !a.get(k).isJsonNull() ? a.get(k).getAsString() : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    static int num(JsonObject a, String k, int fallback) {
        try {
            return a.has(k) ? a.get(k).getAsInt() : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    static boolean questSlot(JsonObject e) {
        return QuestSlotKey.TYPE.equals(str(e, "type", "")) && QuestSlotKey.valid(str(e, "questId", "")) && num(e, "page",
            1) > 0 && !bool(e, "editorHidden", false);
    }

    static boolean marker(JsonObject e) {
        return "scroll".equals(str(e, "type", "")) && !str(e, "dynamicSource", "").isBlank();
    }

    static boolean bool(JsonObject e, String key, boolean fallback) {
        try {
            return e.has(key) ? e.get(key).getAsBoolean() : fallback;
        } catch (Exception ex) {
            return fallback;
        }
    }

    static List<ShopCatalog.Product> products(JsonObject layout) {
        if (layout == null || !layout.has("shopProducts") || !layout.get("shopProducts").isJsonArray())
            return List.of();
        var arr = layout.getAsJsonArray("shopProducts");
        if (arr.size() > ShopCatalog.MAX_PRODUCTS)
            return List.of();
        var items = new ArrayList<ShopCatalog.Product>();
        for (var v : arr)
            try {
                var p = v.getAsJsonObject();
                String currency = str(p, "currency", "emerald");
                boolean money = !"emerald".equals(currency);
                items.add(new ShopCatalog.Product(str(p, "id", ""), str(p, "title", ""), str(p, "itemId", ""),
                    Integer.parseInt(str(p, "quantity", "0")), money ? 1 : Integer.parseInt(str(p, "price", "0")),
                    str(p, "side", ""), currency,
                    money ? Long.parseLong(str(p, "buyPrice", "-1")) : 100,
                    money ? Long.parseLong(str(p, "sellPrice", "-1")) : 50,
                    money ? Integer.parseInt(str(p, "maxUnits", "0")) : 1,
                    money ? Integer.parseInt(str(p, "personalLimit", "0")) : 0,
                    money ? Integer.parseInt(str(p, "globalLimit", "0")) : 0,
                    str(p, "currencyName", ""), str(p, "detailFormat", ""), bool(p, "directTrade", false), str(p, "quickMode", "split"), num(p,"shiftBundles",QuickTrade.DEFAULT_SHIFT),str(p,"quickTip","")));
            } catch (RuntimeException ignored) {}
        return ShopCatalog.sanitize(items);
    }

    static List<QuestCatalog.Quest> quests(JsonObject layout) {
        if (layout == null || !layout.has("quests") || !layout.get("quests").isJsonArray())
            return List.of();
        var arr = layout.getAsJsonArray("quests");
        if (arr.size() > QuestCatalog.MAX_QUESTS)
            return List.of();
        var items = new ArrayList<QuestCatalog.Quest>();
        for (var v : arr)
            try {
                var q = v.getAsJsonObject();
                items.add(new QuestCatalog.Quest(str(q, "id", ""), str(q, "title", ""), str(q, "itemId", ""), Integer.parseInt(str(q,
                    "quantity", "0")), str(q, "rewardId", ""), Integer.parseInt(str(q, "rewardQuantity", "0")), str(q, "kind",
                    "delivery"), str(q, "dimension", ""), Integer.parseInt(str(q, "x", "0")), Integer.parseInt(str(q, "y",
                    "0")), Integer.parseInt(str(q, "z", "0")), Integer.parseInt(str(q, "radius", "4")), false, str(q, "npcName",
                    ""), str(q, "npcUuid", "")));
            } catch (RuntimeException ignored) {}
        return QuestCatalog.sanitize(items);
    }

    static List<QuestCatalog.Quest> position(List<QuestCatalog.Quest> quests, ServerPlayer player) {
        return QuestCatalog.withPosition(quests, player.level().dimension().location().toString(), player.getX(), player.getY(),
            player.getZ());
    }

    static JsonObject snapshots(JsonObject layout, String name, ServerPlayer player, DynamicSessions.Session session) {
        JsonObject snapshots = new JsonObject();
        Map<String, DynamicSessions.Bucket> buckets = new HashMap<>();
        int containers = 0, remaining = 240;
        var catalog = new DynamicRouter.Catalog();
        var products = products(layout);
        var quests = position(quests(layout), player);
        // One provider read for all saved standalone slots. Each allowed key binds exactly one quest.
        Set<String> slotIds = new LinkedHashSet<>(), knownQuests = new HashSet<>();
        for (var q : quests)
            knownQuests.add(q.id());
        var elements = layout.getAsJsonArray("elements");
        boolean hasLists = false;
        for (var v : elements)
            if (v.isJsonObject() && marker(v.getAsJsonObject())) {
                hasLists = true;
                break;
            }
        for (int i = 0; i < elements.size() && slotIds.size() < QuestSlotKey.MAX; i++) {
            var v = elements.get(i);
            if (v.isJsonObject() && questSlot(v.getAsJsonObject()) && knownQuests.contains(str(v.getAsJsonObject(), "questId",
                "")) && num(v.getAsJsonObject(), "page", 1) <= Math.max(1, num(layout, "pages", 1)) && (!hasLists || !isTemplateElement(layout,
                i)))
                slotIds.add(str(v.getAsJsonObject(), "questId", ""));
        }
        if (!slotIds.isEmpty()) {
            var subset = quests.stream().filter(q -> slotIds.contains(q.id())).toList();
            var context = new DynamicListApi.Context(player.getUUID(), player.getGameProfile().getName(), name, "quest_slots");
            var resolved = catalog.resolve(QuestCatalog.SOURCE, context, QuestSlotKey.MAX, List.of(), subset);
            var snapshot = resolved.snapshot();
            var byId = new HashMap<String, DynamicListApi.Row>();
            for (var row : snapshot.rows())
                if (slotIds.contains(row.id()))
                    byId.putIfAbsent(row.id(), row);
            for (String id : slotIds) {
                String key = QuestSlotKey.key(id);
                var row = byId.get(id);
                boolean selectable = row != null && snapshot.selectable();
                var one = row == null ? List.<DynamicListApi.Row> of() : List.of(row);
                if (selectable) {
                    var definitions = subset.stream().filter(q -> q.id().equals(id)).toList();
                    if (definitions.size() == 1)
                        buckets.put(key, new DynamicSessions.Bucket(QuestCatalog.SOURCE, context, 1, Set.of(id), resolved.identity(),
                            List.of(), definitions));
                    else
                        selectable = false;
                }
                snapshots.add(key, G.toJsonTree(new DynamicListApi.Snapshot(one, row == null ? (snapshot.status().isBlank() ? "퀘스트 연결 없음" : snapshot.status()) : "",
                    selectable)));
                remaining -= one.size();
            }
        }
        for (JsonElement value : layout.getAsJsonArray("elements")) {
            if (!value.isJsonObject())
                continue;
            JsonObject e = value.getAsJsonObject();
            if (!marker(e) || containers++ >= 16)
                continue;
            String group = str(e, "layerGroup", "");
            if (!group.matches("[a-zA-Z0-9_.-]{1,80}"))
                continue;
            int limit = Math.max(1, Math.min(100, num(e, "dynamicLimit", 64)));
            String key = num(e, "page", 1) + ":" + group;
            if (snapshots.has(key))
                continue;
            var context = new DynamicListApi.Context(player.getUUID(), player.getGameProfile().getName(), name, group);
            String source = str(e, "dynamicSource", "");
            int allowed = Math.min(limit, remaining);
            var resolved = remaining <= 0 ? DynamicRouter.empty("데이터 표시 한도 도달")
                : ShopCatalog.SOURCE.equals(source) ? CatalogShop.resolve(catalog, layout, player, context, allowed, products)
                : catalog.resolve(source, context, allowed, products, quests);
            var snapshot = resolved.snapshot();
            if (DynamicListApi.DEMO.equals(source))
                snapshot = DynamicListApi.markSelected(snapshot, session.demoSelected.get(key));
            boolean selectable = bool(e, "dynamicClickable", true) && snapshot.selectable();
            if (selectable) {
                Set<String> ids = new HashSet<>();
                for (var row : snapshot.rows())
                    ids.add(row.id());
                buckets.put(key, new DynamicSessions.Bucket(source, context, allowed, Set.copyOf(ids), resolved.identity(),
                    ShopCatalog.SOURCE.equals(source) ? products : List.of(), QuestCatalog.SOURCE.equals(source) ? quests : List.of()));
            }
            remaining -= snapshot.rows().size();
            snapshots.add(key, G.toJsonTree(new DynamicListApi.Snapshot(snapshot.rows(), snapshot.status(), selectable)));
        }
        session.buckets = Map.copyOf(buckets);
        return snapshots;
    }

    static void attach(JsonObject layout, String name, ServerPlayer player, String revision) {
        layout.remove("dynamicSnapshots");
        layout.remove("dynamicToken");
        DynamicSessions.close(player.getUUID());
        boolean any = false;
        for (var v : layout.getAsJsonArray("elements"))
            if (v.isJsonObject() && (marker(v.getAsJsonObject()) || questSlot(v.getAsJsonObject()))) {
                any = true;
                break;
            }
        if (!any)
            return;
        var session = DynamicSessions.begin(player.getUUID(), name, revision, System.nanoTime());
        layout.addProperty("dynamicToken", session.token);
        layout.add("dynamicSnapshots", snapshots(layout, name, player, session));
    }

    static void notice(ServerPlayer p, String name, String token, String message) {
        notice(p, name, token, "error", message, "", "");
    }

    static void notice(ServerPlayer p, String name, String token, String kind, String message, String title, String count) {
        notice(p,name,token,kind,message,title,count,0);
    }

    static void notice(ServerPlayer p, String name, String token, String kind, String message, String title, String count, int requestId) {
        JsonObject o = new JsonObject();
        o.addProperty("token", token);
        o.addProperty("message", DynamicListApi.clean(message, 160));
        o.addProperty("kind", kind);
        o.addProperty("title", DynamicListApi.clean(title, 100));
        o.addProperty("count", count);
        byte[] data = o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Sync.NET.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new Sync.Packet(24, name, requestId, 0,
            data));
    }

    static void refresh(ServerPlayer player, String name, DynamicSessions.Session session, boolean action) throws Exception {
        long now = System.nanoTime();
        if (action) {
            session.lastRefresh = now;
            session.touched = now;
        } else if (!session.refresh(now))
            return;
        java.nio.file.Path f = ServerEconomy.root(player).resolve("layouts").resolve(name + ".json");
        if (!java.nio.file.Files.isRegularFile(f) || java.nio.file.Files.size(f) > 4 * 1024 * 1024) {
            notice(player, name, session.token, "GUI를 다시 열어 주세요");
            return;
        }
        byte[] raw = java.nio.file.Files.readAllBytes(f);
        String revision = name + ":" + java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(raw));
        if (raw.length > 4 * 1024 * 1024 || !session.revision.equals(revision)) {
            notice(player, name, session.token, "GUI가 변경되었습니다. 다시 열어 주세요.");
            DynamicSessions.close(player.getUUID());
            return;
        }
        JsonObject layout = JsonParser.parseString(new String(raw, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject response = new JsonObject();
        response.addProperty("token", session.token);
        response.add("snapshots", snapshots(layout, name, player, session));
        byte[] data = response.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (data.length > 2 * 1024 * 1024) {
            notice(player, name, session.token, "데이터 크기 초과");
            return;
        }
        Sync.send(23, name, data, q -> Sync.NET.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
            q));
    }

    private static final Map<UUID, Long> moduleTimes = new LinkedHashMap<>();

    static void modules(ServerPlayer p, Sync.Packet packet) {
        if (!"modules".equals(packet.name()) || packet.data().length != 0)
            return;
        long now = System.nanoTime();
        Long last = moduleTimes.get(p.getUUID());
        if (last != null && now - last < 2_000_000_000L)
            return;
        if (moduleTimes.size() >= 512 && !moduleTimes.containsKey(p.getUUID()))
            moduleTimes.remove(moduleTimes.keySet().iterator().next());
        moduleTimes.put(p.getUUID(), now);
        var keys = AddonModules.keys(BukkitBridge.discover(), DynamicListApi.registeredKeys(), p.hasPermissions(2));
        byte[] data = String.join("\n", keys).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (data.length <= Sync.CHUNK)
            Sync.NET.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new Sync.Packet(31, "modules",
                0, 0, data));
    }

    static void listSources(ServerPlayer player, Sync.Packet packet) {
        if (!player.hasPermissions(2) || packet.data().length != 0)
            return;
        var rows = new DynamicRouter.Catalog().sources();
        byte[] data = G.toJson(rows).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (data.length > Sync.CHUNK)
            return;
        Sync.NET.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), new Sync.Packet(26, packet.name(),
            0, 0, data));
    }

    private static final Map<UUID, Long> sampleTimes = new LinkedHashMap<>();
    /** OP-only sample read, independent of open runtime sessions. Never dispatches click actions. */
    static void previewSample(ServerPlayer p, Sync.Packet packet) {
        if (!p.hasPermissions(2) || packet.data().length == 0 || packet.data().length > 512)
            return;
        long now = System.nanoTime();
        Long last = sampleTimes.get(p.getUUID());
        if (last != null && now - last < 1_000_000_000L)
            return;
        try {
            var j = JsonParser.parseString(new String(packet.data(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            String source = str(j, "source", ""), group = str(j, "group", ""), nonce = str(j, "nonce", "");
            if (!DynamicListApi.validKey(source) || !group.matches("[a-zA-Z0-9_.-]{1,80}") || !nonce.matches("[a-f0-9-]{36}"))
                return;
            if (sampleTimes.size() >= 512 && !sampleTimes.containsKey(p.getUUID()))
                sampleTimes.remove(sampleTimes.keySet().iterator().next());
            sampleTimes.put(p.getUUID(), now);
            var context = new DynamicListApi.Context(p.getUUID(), p.getGameProfile().getName(), packet.name(), group);
            List<ShopCatalog.Product> products = List.of();
            if (ShopCatalog.SOURCE.equals(source)) {
                try {
                    products = products(ServerEconomy.layout(p, packet.name()));
                } catch (Exception ignored) {}
            }
            List<QuestCatalog.Quest> quests = List.of();
            if (QuestCatalog.SOURCE.equals(source)) {
                try {
                    quests = position(quests(ServerEconomy.layout(p, packet.name())), p);
                } catch (Exception ignored) {}
            }
            var catalog = new DynamicRouter.Catalog();
            var result = (ShopCatalog.SOURCE.equals(source)
                ? CatalogShop.resolve(catalog, ServerEconomy.layout(p, packet.name()), p, context, BindingData.MAX_SAMPLES, products)
                : catalog.resolve(source, context, BindingData.MAX_SAMPLES, products, quests)).snapshot();
            var snapshot = BindingData.safeSample(result);
            var response = new JsonObject();
            response.addProperty("source", source);
            response.addProperty("group", group);
            response.addProperty("nonce", nonce);
            byte[] bytes;
            var rows = new ArrayList<>(snapshot.rows());
            do {
                response.add("snapshot", G.toJsonTree(new DynamicListApi.Snapshot(List.copyOf(rows), snapshot.status(),
                    false)));
                bytes = response.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                if (bytes.length <= Sync.CHUNK)
                    break;
                if (rows.isEmpty())
                    return;
                rows.remove(rows.size() - 1);
            } while (true);
            Sync.NET.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), new Sync.Packet(29, packet.name(),
                0, 0, bytes));
        } catch (Exception ignored) {}
    }

    static void actionError(ServerPlayer player, Sync.Packet packet, String token, String message) {
        notice(player,packet.name(),token,"error",message,"","",packet.kind()==21 ? packet.index() : 0);
    }

    static void request(ServerPlayer player, Sync.Packet packet) throws Exception {
        if (packet.data().length > 512)
            return;
        String name = packet.name();
        String[] values = new String(packet.data(), java.nio.charset.StandardCharsets.UTF_8).split("\n", - 1);
        if (packet.kind() == 21 ? (values.length != 3 && values.length != 6) : values.length != 1)
            return;
        var session = DynamicSessions.get(player.getUUID());
        long now = System.nanoTime();
        if (session == null || !session.name.equals(name) || !session.token.equals(values[0]))
            return;
        if (now - session.touched >= DynamicSessions.TTL) {
            actionError(player,packet,session.token,"GUI를 다시 열어 주세요");
            DynamicSessions.close(player.getUUID());
            return;
        }
        if (packet.kind() == 21) {
            if (!session.click(now)) {
                if(packet.index()>0) actionError(player,packet,session.token,"잠시 후 다시 거래하세요");
                return;
            }
        } else if (session.lastRefresh != 0 && now - session.lastRefresh < 1_000_000_000L)
            return;
        String rev = Sync.revision(player, name);
        if (!session.matches(name, rev, values[0], now) || !Objects.equals(Sync.opened.get(player.getUUID()), rev)) {
            actionError(player,packet,session.token,"GUI가 변경되었습니다. 다시 열어 주세요.");
            DynamicSessions.close(player.getUUID());
            return;
        }
        if (packet.kind() == 22) {
            refresh(player, name, session, false);
            return;
        }
        var b = session.allowed(values[1], values[2]);
        if (b == null) {
            actionError(player,packet,session.token,"현재 목록에서 선택할 수 없는 항목");
            return;
        }
        ShopCatalog.Product product = ShopCatalog.SOURCE.equals(b.provider())
            ? b.products().stream().filter(v -> v.id().equals(values[2])).findFirst().orElse(null) : null;
        boolean money = product != null && product.money();
        boolean quick = packet.index() > 0;
        if (quick && (product == null || !product.directTrade())) {
            actionError(player,packet,session.token,"즉시 거래가 설정되지 않은 상품");
            return;
        }
        int units = 1;
        boolean buy = product != null && product.buys();
        DynamicListApi.ClickResult result;
        if(quick){
            // Only saved product policy decides direction and bundle count. Client supplies mouse and modifier, never price.
            if(values.length!=6||!Set.of("0","1").contains(values[3])||!Set.of("0","1").contains(values[4])){
                actionError(player,packet,session.token,"즉시 거래 요청 오류");return;
            }
            var action=QuickTrade.action(Integer.parseInt(values[3]),product.buys(),product.sells(),product.quickMode());
            if(action==QuickTrade.Action.NONE){
                actionError(player,packet,session.token,"즉시 거래 방향이 비활성화되어 있습니다");return;
            }
            buy=action==QuickTrade.Action.BUY;
            units=product.quickUnits("1".equals(values[4]));
            if(money){
                if(!Set.of("vault","internal").contains(values[5])){
                    actionError(player,packet,session.token,"경제 연동 확인 필요");return;
                }
                result=CatalogShop.trade(player,name,ServerEconomy.layout(player, name),b.identity(),product,buy,units,values[5]);
            }else{
                if(!"emerald".equals(values[5])){actionError(player,packet,session.token,"교환 화폐 오류");return;}
                result=CatalogShop.barter(player,b.identity(),product,buy,units);
            }
        } else if (money) {
            if (values.length != 6 || !Set.of("buy", "sell").contains(values[3])
                    || !values[4].matches("[0-9]{1,4}") || !Set.of("vault", "internal").contains(values[5])) {
                actionError(player,packet,session.token,"거래 설정을 확인하세요");
                return;
            }
            units = Integer.parseInt(values[4]);
            buy = "buy".equals(values[3]);
            result = CatalogShop.trade(player, name, ServerEconomy.layout(player, name), b.identity(), product, buy, units, values[5]);
        } else {
            if (values.length != 3) return;
            result = DynamicRouter.activate(b.provider(), b.context(), values[2], b.limit(), b.identity(), b.products(),
                position(b.quests(), player));
        }
        if (result.accepted() && DynamicListApi.DEMO.equals(b.provider()))
            session.demoSelected.put(values[1], values[2]);
        String kind = result.accepted() ? "success" : "error";
        String title = "", count = "";
        if (ShopCatalog.SOURCE.equals(b.provider())) {
            for (var offer : b.products()) if (offer.id().equals(values[2])) {
                title = offer.title(); count = Integer.toString(result.accepted() ? offer.quantity() * units : 0);
                if (result.accepted()) kind = buy ? "buy" : "sell";
                break;
            }
        } else if (QuestCatalog.SOURCE.equals(b.provider())) {
            for (var quest : b.quests()) if (quest.id().equals(values[2])) {
                title = quest.title(); count = Integer.toString(quest.quantity());
                if (result.accepted()) kind = "quest";
                break;
            }
        }
        notice(player, name, session.token, kind,
            result.message().isBlank() ? (result.accepted() ? "선택 완료" : "선택 실패") : result.message(), title, count, packet.index());
        if (result.refresh())
            refresh(player, name, session, true);
    }

    static boolean isTemplateElement(JsonObject layout, int index) {
        JsonArray arr = layout.getAsJsonArray("elements");
        if (index < 0 || index >= arr.size())
            return false;
        JsonObject item = arr.get(index).getAsJsonObject();
        int page = num(item, "page", 1);
        String id = str(item, "layerGroup", "");
        if (id.isBlank())
            return false;
        Map<String, JsonObject> folders = new HashMap<>();
        if (layout.has("folders") && layout.get("folders").isJsonArray())
            for (var f : layout.getAsJsonArray("folders")) {
                if (f.isJsonObject() && num(f.getAsJsonObject(), "page", 1) == page)
                    folders.putIfAbsent(str(f.getAsJsonObject(), "id", ""), f.getAsJsonObject());
            }
        Set<String> parents = new HashSet<>();
        while (!id.isBlank() && parents.add(id)) {
            var f = folders.get(id);
            if (f == null)
                break;
            id = str(f, "parent", "");
        }
        for (var v : arr) {
            JsonObject e = v.getAsJsonObject();
            if (!marker(e) || num(e, "page", 1) != page)
                continue;
            String t = str(e, "dynamicTemplate", "");
            var f = folders.get(t);
            if (!t.isBlank() && f != null && str(f, "parent", "").equals(str(e, "layerGroup", "")) && parents.contains(t))
                return true;
        }
        return false;
    }
}
