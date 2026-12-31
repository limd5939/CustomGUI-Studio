package dev.customgui;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.google.gson.*;
import net.minecraft.client.Minecraft;
import dev.customgui.api.DynamicListApi;

/** Bounded response assembly tied to the currently open runtime screen only. */
final class DynamicClient {
    final Studio.Editor owner;
    long lastRequest, lastClick;
    boolean manualPending;
    Map<String, DynamicListApi.Snapshot> pending;
    int next, count;
    ByteArrayOutputStream bytes;

    DynamicClient(Studio.Editor e) {
        owner = e;
    }

    void reset() {
        bytes = null;
        next = count = 0;
    }

    void close() {
        reset();
        pending = null;
        manualPending = false;
    }

    void tick() {
        if (pending != null && !owner.scrollScene.isDragging()) {
            var nextSnapshot=pending;
            pending = null;
            if(!Objects.equals(owner.l.appliedDynamicSnapshots,nextSnapshot)){
                owner.l.dynamicSnapshots = nextSnapshot;
                owner.reloadDynamic(false);
            }
        }
        if (manualPending && System.nanoTime() - lastRequest > 5_000_000_000L)
            manualPending = false;
    }

    boolean request(boolean manual) {
        long now = System.nanoTime();
        if (lastRequest != 0 && now - lastRequest < 1_500_000_000L)
            return false;
        if (!manual && owner.scrollScene.isDragging())
            return false;
        if (owner.parent != null) {
            if (manual) {
                owner.reloadDynamic(true);
                owner.dynamicNotice("미리보기 목록 갱신");
            }
            return true;
        }
        String token = owner.l.dynamicToken;
        if (token == null || token.isBlank())
            return false;
        lastRequest = now;
        manualPending = manual;
        Sync.NET.sendToServer(new Sync.Packet(22, owner.name, 0, 0, token.getBytes(StandardCharsets.UTF_8)));
        return true;
    }

    DynamicListApi.Row row(String container, String id) {
        return AppliedRows.find(owner.l.appliedDynamicSnapshots,container,id);
    }

    boolean catalog(Studio.Element a) {
        return owner.l.elements.stream().anyMatch(v -> ShopCatalog.SOURCE.equals(v.dynamicSource)
            && "scroll".equals(v.type) && DynamicLayout.key(v).equals(a.dynamicContainer));
    }

    ShopCatalog.Product product(Studio.Element a) {
        if (!a.dynamicGenerated || a.dynamicRowId.isBlank() || !catalog(a)) return null;
        return ShopCatalog.find(owner.l.shopProducts,a.dynamicRowId);
    }

    boolean claimClick() {
        long now=System.nanoTime();
        if(lastClick!=0 && now-lastClick<400_000_000L) return false;
        lastClick=now;
        return true;
    }

    void click(Studio.Element a,int button) {
        if (a.dynamicRowId.isBlank() || owner.quickTrade.busy()) return;
        var product=product(a);
        if(product!=null) {
            if (!AddonClient.shop()) return;
            if(product.directTrade()) {
                if(a.dynamicSelectable || owner.parent!=null)owner.quickTrade.clickCatalog(a,product,button);
                return;
            }
            if(button!=0)return;
            if(product.money() && (a.dynamicSelectable || owner.parent!=null)) {
                Minecraft.getInstance().setScreen(new Studio.Trade(owner,product,a.dynamicContainer));
                return;
            }
        }
        if (button!=0 || !a.dynamicSelectable || !claimClick()) return;
        if (owner.parent != null) {
            owner.l.demoSelections.put(a.dynamicContainer, a.dynamicRowId);
            owner.reloadDynamic(true);
            owner.dynamicNotice("미리보기 선택: " + a.dynamicRowId);
            return;
        }
        String token = owner.l.dynamicToken;
        if (token == null || token.isBlank())
            return;
        String payload = token + "\n" + a.dynamicContainer + "\n" + a.dynamicRowId;
        Sync.NET.sendToServer(new Sync.Packet(21, owner.name, 0, 0, payload.getBytes(StandardCharsets.UTF_8)));
    }

    boolean trade(String container, String id, boolean buy, int units, String backend) {
        if (owner.parent != null || !Set.of("vault", "internal").contains(backend) || owner.l.dynamicToken == null || owner.l.dynamicToken.isBlank()) return false;
        if(owner.quickTrade.busy() || !claimClick()) return false;
        String payload = owner.l.dynamicToken + "\n" + container + "\n" + id + "\n" + (buy ? "buy" : "sell") + "\n" + units + "\n" + backend;
        Sync.NET.sendToServer(new Sync.Packet(21, owner.name, 0, 0, payload.getBytes(StandardCharsets.UTF_8)));
        return true;
    }

    static void receive(Sync.Packet p) {
        if (Minecraft.getInstance().screen instanceof Studio.Editor e && e.preview && e.parent == null && e.name.equals(p.name()))
            e.dynamicClient.accept(p);
        else if (Minecraft.getInstance().screen instanceof Studio.Trade t && t.catalogProduct != null
                && t.owner.parent == null && t.owner.name.equals(p.name())) {
            t.owner.dynamicClient.accept(p);
            t.catalogSync();
        }
    }

    void accept(Sync.Packet p) {
        try {
            if (p.kind() == 24) {
                JsonObject j = JsonParser.parseString(new String(p.data(), StandardCharsets.UTF_8)).getAsJsonObject();
                if (Objects.equals(owner.l.dynamicToken, j.get("token").getAsString())) {
                    if(p.index()>0 && !owner.quickTrade.catalogResult(p.index())) return;
                    String message = DynamicListApi.clean(j.get("message").getAsString(), 160);
                    owner.dynamicNotice(j.has("kind") ? j.get("kind").getAsString() : "info", message,
                        j.has("title") ? j.get("title").getAsString() : "",
                        j.has("count") ? j.get("count").getAsString() : "");
                    if (Minecraft.getInstance().screen instanceof Studio.Trade t && t.owner == owner && t.catalogProduct != null) {
                        t.status = message;
                        t.pending = false;
                        t.catalogAwaitRefresh = true;
                    }
                }
                return;
            }
            if (p.index() == 0) {
                reset();
                if (p.count() < 1 || p.count() > (2 * 1024 * 1024 + Sync.CHUNK - 1) / Sync.CHUNK)
                    return;
                count = p.count();
                bytes = new ByteArrayOutputStream();
            }
            if (bytes == null || count != p.count() || next != p.index() || p.data().length == 0 || bytes.size() + p.data().length > 2 * 1024 * 1024) {
                reset();
                return;
            }
            bytes.writeBytes(p.data());
            if (++ next != count)
                return;
            JsonObject j = JsonParser.parseString(bytes.toString(StandardCharsets.UTF_8)).getAsJsonObject();
            reset();
            if (!Objects.equals(owner.l.dynamicToken, j.get("token").getAsString()))
                return;
            Map<String, DynamicListApi.Snapshot> snapshots = new LinkedHashMap<>();
            for (var entry : j.getAsJsonObject("snapshots").entrySet()) {
                if (snapshots.size() >= DynamicLayout.MAX_CONTAINERS + QuestSlotKey.MAX)
                    break;
                snapshots.put(entry.getKey(), Studio.G.fromJson(entry.getValue(), DynamicListApi.Snapshot.class));
            }
            // A stable snapshot requires no allocation of new cards, and thumb capture stays intact.
            if (!Objects.equals(owner.l.appliedDynamicSnapshots, snapshots)) {
                if (owner.scrollScene.isDragging())
                    pending = snapshots;
                else {
                    pending = null;
                    owner.l.dynamicSnapshots = snapshots;
                    owner.reloadDynamic(false);
                }
            } else
                pending = null;
            if (Minecraft.getInstance().screen instanceof Studio.Trade t && t.owner == owner && t.catalogProduct != null)
                t.catalogAwaitRefresh = false;
            if (manualPending) {
                owner.dynamicNotice("목록 갱신 완료");
                manualPending = false;
            }
        } catch (Exception ex) {
            reset();
            owner.dynamicNotice("error", "목록 갱신 실패", "", "");
        }
    }
}
