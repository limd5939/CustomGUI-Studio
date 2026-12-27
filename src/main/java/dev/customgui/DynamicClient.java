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
            owner.l.dynamicSnapshots = pending;
            pending = null;
            owner.reloadDynamic(false);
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

    void click(Studio.Element a) {
        if (!a.dynamicSelectable || a.dynamicRowId.isBlank())
            return;
        long now = System.nanoTime();
        if (lastClick != 0 && now - lastClick < 300_000_000L)
            return;
        lastClick = now;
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

    static void receive(Sync.Packet p) {
        if (Minecraft.getInstance().screen instanceof Studio.Editor e && e.preview && e.parent == null && e.name.equals(p.name()))
            e.dynamicClient.accept(p);
    }

    void accept(Sync.Packet p) {
        try {
            if (p.kind() == 24) {
                JsonObject j = JsonParser.parseString(new String(p.data(), StandardCharsets.UTF_8)).getAsJsonObject();
                if (Objects.equals(owner.l.dynamicToken, j.get("token").getAsString()))
                    owner.dynamicNotice(j.has("kind") ? j.get("kind").getAsString() : "info",
                        DynamicListApi.clean(j.get("message").getAsString(), 160),
                        j.has("title") ? j.get("title").getAsString() : "",
                        j.has("count") ? j.get("count").getAsString() : "");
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
