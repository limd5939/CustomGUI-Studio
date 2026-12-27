package dev.customgui;

import java.nio.file.*;
import java.util.concurrent.*;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "customgui", value = Dist.CLIENT)
public final class PreloadClient {
    static Object connection;
    static int ticks;
    static boolean started;
    static int attempts;
    static volatile boolean received;
    static volatile boolean failed;
    static Sync.Transfer incoming;
    static final ExecutorService disk = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CustomGUI preload disk");
        t.setDaemon(true);
        return t;
    });

    static void setAllowed(boolean value) {
        try {
            Files.createDirectories(Studio.ROOT);
            Files.writeString(Studio.ROOT.resolve("preload-client.txt"), Boolean.toString(value));
        } catch (Exception ex) {
            Sync.LOG.warn("Cannot save preload preference", ex);
        }
    }

    static boolean allowed() {
        Path f = Studio.ROOT.resolve("preload-client.txt");
        try {
            return !Files.exists(f) || !Files.readString(f).trim().equalsIgnoreCase("false");
        } catch (Exception e) {
            return false;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END)
            return;
        var mc = Minecraft.getInstance();
        Object c = mc.getConnection();
        if (c != connection) {
            connection = c;
            ticks = 0;
            started = false;
            attempts = 0;
            received = false;
            failed = false;
            disk.execute(() -> {
                if (incoming != null)
                    incoming.close();
                incoming = null;
            });
        }
        if (c == null || mc.player == null || received || ++ ticks < 100)
            return;
        if (started && ticks < 600)
            return;
        if (attempts >= 3)
            return;
        ticks = 0;
        started = true;
        attempts++;
        if (!allowed()) {
            received = true;
            Sync.LOG.info("[CustomGUI] Preload disabled by client");
            return;
        }
        Sync.IO.execute(() -> {
            try {
                byte[] list = Sync.encode(Sync.inventory(Studio.ROOT));
                mc.execute(() -> {
                    if (mc.getConnection() == c) {
                        try {
                            Sync.LOG.info("[CustomGUI] Sending preload request");
                            Sync.NET.sendToServer(new Sync.Packet(18, "preload", 0, 0, list));
                        } catch (Exception ex) {
                            Sync.LOG.warn("[CustomGUI] Preload request failed", ex);
                        }
                    }
                });
            } catch (Exception ex) {
                Sync.LOG.warn("[CustomGUI] Preload inventory failed", ex);
            }
        });
    }

    static void notice(String text) {
        var mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (ClientSync.showProgress())
                mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(text), true);
        });
    }

    static void receive(Sync.Packet p) {
        received = true;
        disk.execute(() -> {
            try {
                if (p.kind() == 20) {
                    if (incoming != null)
                        incoming.close();
                    incoming = null;
                    notice(failed || p.index() > 0 ? "사전 다운로드 일부 실패 - latest.log 확인" : "사전 다운로드 확인 완료");
                    return;
                }
                if (p.index() == 0) {
                    if (incoming != null)
                        incoming.close();
                    incoming = new Sync.Transfer(p);
                    Sync.LOG.info("[CustomGUI] Preload receiving {}", p.name());
                    notice("사전 다운로드 시작: " + p.name());
                }
                if (incoming == null)
                    return;
                boolean complete = incoming.add(p);
                if (p.index() % 80 == 0)
                    notice("사전 다운로드: " + ((p.index() + 1) * 100 / p.count()) + "%");
                if (complete) {
                    Path payload = incoming.path;
                    incoming = null;
                    Sync.unpack(Studio.ROOT, p.name(), payload, false);
                    Sync.LOG.info("[CustomGUI] Preload cached {}", p.name());
                }
            } catch (Exception e) {
                failed = true;
                Sync.LOG.warn("[CustomGUI] Preload receive failed", e);
                notice("사전 다운로드 실패 - latest.log 확인");
                if (incoming != null)
                    incoming.close();
                incoming = null;
            }
        });
    }
}
