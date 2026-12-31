package dev.customgui;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.Connection;
import net.minecraftforge.network.NetworkDirection;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// Client-side transfer state and dispatch. Screen changes happen on the client thread.
@Mod.EventBusSubscriber(modid = "customgui", value = Dist.CLIENT)
public final class ClientSync {
    static final java.util.concurrent.atomic.AtomicBoolean publishing = new java.util.concurrent.atomic.AtomicBoolean();
    static Sync.Transfer incoming;
    static String requested;
    static int expected;
    private static long requestSequence;
    private static Connection observedConnection;

    private static Connection connection() {
        var listener = Minecraft.getInstance().getConnection();
        return listener == null ? null : listener.getConnection();
    }

    /** Called on the client thread before dispatch or starting work. */
    private static Connection observeConnection() {
        Connection current = connection();
        if (observedConnection != current) {
            clearRuntime();
            if (incoming != null) incoming.close();
            incoming = null;
            requested = null;
            expected = 0;
            requestSequence++;
            pendingPublish = null;
            waitingCache = false;
            publishing.set(false);
            observedConnection = current;
        }
        return current;
    }
    private static GuiPreparation runtimePreparation;
    private static Object runtimeConnection, runtimePlayer;
    private static Screen runtimeOrigin;
    private static long lastActivity;
    private static String runtimeStatus = "";

    static boolean showProgress() {
        var player = Minecraft.getInstance().player;
        return player != null && (player.hasPermissions(2) || player.isCreative());
    }

    private static boolean runtimeActive() {
        return runtimePreparation != null || requested != null && expected == 3;
    }

    private static boolean sameContext() {
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.player == runtimePlayer && mc.getConnection() == runtimeConnection
            && (mc.screen == runtimeOrigin || mc.screen == null && runtimeOrigin instanceof ChatScreen);
    }

    private static void clearRuntime() {
        if (expected == 3) {
            requested = null;
            if (incoming != null)
                incoming.close();
            incoming = null;
            requestSequence++;
        }
        runtimePreparation = null;
        runtimeOrigin = null;
        runtimeConnection = null;
        runtimePlayer = null;
        runtimeStatus = "";
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        observeConnection();
        if (!runtimeActive()) return;
        var mc = Minecraft.getInstance();
        if (!sameContext()) {
            clearRuntime();
            return;
        }
        if (System.nanoTime() - lastActivity > 120_000_000_000L) {
            clearRuntime();
            mc.player.displayClientMessage(Component.literal("GUI 준비 시간 초과"), false);
            return;
        }
        if (runtimePreparation == null)
            return;
        var preparation = runtimePreparation;
        if (preparation.advance()) {
            clearRuntime();
            mc.setScreen(new Studio.Editor(preparation.name, preparation.layout, true));
        } else if (preparation.failed) {
            clearRuntime();
            mc.player.displayClientMessage(Component.literal(preparation.status), false);
        } else if (!runtimeStatus.equals(preparation.status)) {
            runtimeStatus = preparation.status;
            lastActivity = System.nanoTime();
            if (showProgress())
                mc.player.displayClientMessage(Component.literal(runtimeStatus), true);
        }
    }

    static void edit(String n) {
        request(n, 4, 5);
    }

    static void delete(String n) {
        Sync.NET.sendToServer(new Sync.Packet(16, n, 0, 0, new byte[0]));
    }

    static void duplicate(String source,String target){
        Sync.NET.sendToServer(new Sync.Packet(32,source,0,0,target.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    static void manage() {
        request("list", 6, 7);
    }

    static void request(String n, int kind, int reply) {
        final Connection source = observeConnection();
        if (source == null) return;
        if (runtimeActive()) {
            if (reply == 3)
                return;
            clearRuntime();
        }
        final long sequence = ++requestSequence;
        if (reply == 3) {
            var mc = Minecraft.getInstance();
            runtimeConnection = mc.getConnection();
            runtimePlayer = mc.player;
            runtimeOrigin = mc.screen;
            lastActivity = System.nanoTime();
        }
        requested = n;
        expected = reply;
        if (incoming != null)
            incoming.close();
        incoming = null;
        if (kind == 6) {
            Sync.NET.sendToServer(new Sync.Packet(kind, n, 0, 0, new byte[0]));
            return;
        }
        final java.nio.file.Path workspace = ClientWorkspace.root();
        Sync.IO.execute(() -> {
            byte[] data;
            try {
                data = Sync.encode(Sync.inventory(workspace));
            } catch (Exception e) {
                data = new byte[0];
            }
            final byte[] list = data;
            Minecraft.getInstance().execute(() -> {
                if (source == observeConnection() && sequence == requestSequence && n.equals(requested) && expected == reply && (reply != 3 || sameContext()))
                    Sync.NET.sendToServer(new Sync.Packet(kind, n, 0, 0, list));
            });
        });
    }

    private record PublishTicket(String name, Connection connection, java.nio.file.Path workspace,
                                 int id, java.util.function.BiConsumer<Boolean,String> callback) {}
    private static PublishTicket pendingPublish;
    private static boolean waitingCache;
    private static int publishSequence;

    static void publish(String n, String revision, java.util.function.BiConsumer<Boolean,String> callback) throws Exception {
        Connection source = observeConnection();
        if (source == null) throw new java.io.IOException("서버에 연결되어 있지 않습니다");
        if (!HistoryStore.validRevision(revision)) throw new java.io.IOException("서버 GUI를 다시 열어주세요");
        if (!publishing.compareAndSet(false, true)) throw new java.io.IOException("업로드 진행 중");
        if (++publishSequence <= 0) publishSequence = 1;
        var ticket = new PublishTicket(n, source, ClientWorkspace.root(), publishSequence, callback);
        pendingPublish = ticket;
        waitingCache = true;
        try {
            Sync.NET.sendToServer(new Sync.Packet(14, n, ticket.id(), 0, revision.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (RuntimeException e) {
            finishPublish(ticket, false, "전송 실패");
            throw e;
        }
        timeout(ticket, true, 120);
    }

    private static void timeout(PublishTicket ticket, boolean cachePhase, int seconds) {
        java.util.concurrent.CompletableFuture.delayedExecutor(seconds, java.util.concurrent.TimeUnit.SECONDS).execute(() -> Minecraft.getInstance().execute(() -> {
            if (observeConnection() == ticket.connection() && pendingPublish == ticket && waitingCache == cachePhase)
                finishPublish(ticket, false, "저장 응답 시간 초과 · 서버 최신본 확인 후 다시 작업하세요");
        }));
    }

    private static void finishPublish(PublishTicket ticket, boolean ok, String value) {
        if (pendingPublish == ticket) {
            pendingPublish = null;
            waitingCache = false;
            publishing.set(false);
            ticket.callback().accept(ok,value);
        }
    }

    static void upload(PublishTicket ticket, byte[] known) {
        Sync.IO.execute(() -> {
            String error = null;
            try {
                Sync.sendFile(1, ticket.name(), Sync.pack(ticket.workspace(), ticket.name(), Sync.decode(known)), packet -> {
                    if (!ticket.connection().isConnected()) throw new IllegalStateException("서버 연결 종료");
                    Sync.NET.sendTo(packet, ticket.connection(), NetworkDirection.PLAY_TO_SERVER);
                });
            } catch (Exception e) {
                error = "업로드 실패: " + e.getMessage();
            } finally {
                final String message = error;
                Minecraft.getInstance().execute(() -> {
                    if (observeConnection() == ticket.connection() && pendingPublish == ticket) {
                        if (message != null) finishPublish(ticket,false,message);
                        else timeout(ticket,false,120); // wait for actual server commit, not just completed transfer
                    }
                });
            }
        });
    }

    static void open(String n) {
        request(n, 2, 3);
    }

    static void balance(String n) {
        Sync.NET.sendToServer(new Sync.Packet(8, n, 0, 0, new byte[0]));
    }

    static void trade(String n, int i, boolean buy, int q) {
        Sync.NET.sendToServer(new Sync.Packet(10, n, i, q, new byte[] {
            (byte)(buy ? 1 : 0)
        }));
    }

    static void stock(String n, int i) {
        if (i >= 0)
            Sync.NET.sendToServer(new Sync.Packet(11, n, i, 0, new byte[0]));
    }

    static void resetStock(String n, String id, int mode) {
        Sync.NET.sendToServer(new Sync.Packet(13, n, 0, mode, id.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    static void showManager(java.util.List<String> names){
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof Studio.Manager m)m.replaceNames(names);else mc.setScreen(new Studio.Manager(names));
    }

    static void receive(Sync.Packet p, Connection source) {
        if (source == null || source != observeConnection()) return;
        if (p.kind() == 41) {
            var screen = Minecraft.getInstance().screen;
            if (screen instanceof GuiManagerScreen manager) {
                var names = new java.util.ArrayList<>(manager.names);
                names.remove(p.name());
                if (p.index() == 1) names.add(p.name());
                manager.replaceNames(names);
                manager.status = "공유 GUI 갱신: " + p.name();
            } else if (screen instanceof Studio.Editor editor && !editor.preview && editor.name.equals(p.name())) {
                editor.status = p.index() == 1 ? "다른 관리자가 저장했습니다 · 최신본 확인 후 작업하세요" : "다른 관리자가 삭제했습니다 · 내 작업은 유지됩니다";
                if (Minecraft.getInstance().player != null)
                    Minecraft.getInstance().player.displayClientMessage(Component.literal(editor.status), false);
            }
            return;
        }
        if (p.kind() == 40) {
            var ticket = pendingPublish;
            if (ticket != null && ticket.id() == p.index() && ticket.name().equals(p.name())) {
                String value = new String(p.data(), java.nio.charset.StandardCharsets.UTF_8);
                boolean ok = p.count() == 1 && HistoryStore.validRevision(value) && !value.equals("missing");
                finishPublish(ticket, ok, ok || p.count() != 1 ? value : "저장 응답 오류");
            }
            return;
        }
        if(p.kind()==39){
            if(Minecraft.getInstance().screen instanceof Studio.Editor e && e.preview && e.parent==null && e.name.equals(p.name()))
                e.quickTrade.slotResult(p);
            return;
        }
        if(p.kind()==35||p.kind()==37){
            if(Minecraft.getInstance().screen instanceof HistoryScreen history)history.receive(p);
            return;
        }
        if(p.kind()==33){
            if(Minecraft.getInstance().screen instanceof GuiManagerScreen m){
                m.duplicatePending=false;m.status=new String(p.data(),java.nio.charset.StandardCharsets.UTF_8);
                if(p.index()==1){ManagerThumbs.delete(p.name());manage();}
            }
            return;
        }
        if (p.kind() == 31) {
            AddonClient.receive(p);
            return;
        }
        if (p.kind() == 29) {
            if (Minecraft.getInstance().screen instanceof BindingWorkspace panel && panel.owner.name.equals(p.name()))
                panel.receiveSample(p.data());
            return;
        }
        if (p.kind() == 26) {
            if (Minecraft.getInstance().screen instanceof AddonCenter center && center.owner.name.equals(p.name()))
                center.receiveSources(p.data());
            else if (Minecraft.getInstance().screen instanceof Studio.DynamicPanel panel && panel.owner.name.equals(p.name()))
                panel.receiveSources(p.data());
            return;
        }
        if (p.kind() == 27) {
            try {
                Sync.name(p.name());
                var mc = Minecraft.getInstance();
                if (mc.screen == null || mc.screen instanceof Studio.Editor e && e.preview && e.parent == null)
                    open(p.name());
                else if (mc.player != null)
                    mc.player.displayClientMessage(Component.literal("다른 화면을 닫은 뒤 GUI를 열어 주세요."), true);
            } catch (Exception ignored) {}
            return;
        }
        if (p.kind() == 23 || p.kind() == 24) {
            DynamicClient.receive(p);
            return;
        }
        if (p.kind() == 19 || p.kind() == 20) {
            PreloadClient.receive(p);
            return;
        }
        try {
            if (p.kind() == 17) {
                // Shared server deletion must not discard a local working copy.
                ManagerThumbs.delete(p.name());
                manage();
                return;
            }
            if (p.kind() == 15) {
                if (waitingCache && pendingPublish != null && p.index() == pendingPublish.id() && p.name().equals(pendingPublish.name())) {
                    waitingCache = false;
                    upload(pendingPublish, p.data());
                }
                return;
            }
            if (p.kind() == 12) {
                if (Minecraft.getInstance().screen instanceof Studio.Trade t && t.owner.name.equals(p.name()) && t.owner.l.elements.indexOf(t.a) == p.index()) {
                    String[] v = new String(p.data(), java.nio.charset.StandardCharsets.UTF_8).split(",");
                    t.personalRemaining = Long.parseLong(v[0]);
                    t.globalRemaining = Long.parseLong(v[1]);
                } else if (Minecraft.getInstance().screen instanceof Studio.Editor e && e.name.equals(p.name())) {
                    String[] v = new String(p.data(), java.nio.charset.StandardCharsets.UTF_8).split(",");
                    e.stockCache.put(p.index(), new long[] {
                        Long.parseLong(v[0]), Long.parseLong(v[1])
                    });
                }
                return;
            }
            if (p.kind() == 9) {
                var screen = Minecraft.getInstance().screen;
                String[] parts = new String(p.data(), java.nio.charset.StandardCharsets.UTF_8).split("\n", 2);
                double amount = Double.parseDouble(parts[0]);
                String status = parts.length > 1 ? parts[1] : "";
                if (screen instanceof Studio.Trade t && t.owner.name.equals(p.name())) {
                    if (Double.isFinite(amount))
                        t.owner.balance = amount;
                    if (!status.isEmpty()) {
                        if (p.index() == 10 && t.pending) {
                            boolean ok = p.count() == 1;
                            String kind = ok ? (t.pendingBuy ? "buy" : "sell") : "error";
                            // The server reply remains authoritative; no inference from translated text.
                            String title = t.a.value;
                            try { title = Studio.stack(t.a).getHoverName().getString(); } catch (Exception ignored) {}
                            t.owner.dynamicNotice(kind, status, title, Integer.toString(t.pendingCount));
                            t.status = "";
                            t.pending = false;
                            stock(t.owner.name, t.owner.l.elements.indexOf(t.a));
                        } else if (!t.pending) t.status = status;
                    }
                } else if (screen instanceof Studio.Editor e && e.name.equals(p.name()) && Double.isFinite(amount))
                    e.balance = amount;
                return;
            }
            if (p.kind() != expected || !p.name().equals(requested))
                return;
            if (p.kind() == 3) {
                if (!sameContext()) {
                    clearRuntime();
                    return;
                }
                lastActivity = System.nanoTime();
            }
            if (p.count() == 0) {
                requested = null;
                if (p.kind() == 3)
                    clearRuntime();
                if (p.kind() == 5)
                    Minecraft.getInstance().setScreen(new Studio.Editor(p.name(), new Studio.Layout(), false));
                else if (p.kind() == 7)
                    showManager(java.util.List.of());
                return;
            }
            if (p.index() == 0) {
                if (incoming != null)
                    incoming.close();
                incoming = new Sync.Transfer(p);
            }
            if (incoming == null)
                throw new java.io.IOException("전송 없음");
            boolean complete = incoming.add(p);
            if (p.kind() != 7 && p.index() % 80 == 0 && showProgress())
                Minecraft.getInstance().player.displayClientMessage(Component.literal("GUI 다운로드: " + ((p.index() + 1) * 100 / p.count()) + "%"),
                    true);
            if (complete) {
                if (p.kind() == 7) {
                    var names = java.nio.file.Files.readString(incoming.path);
                    incoming.close();
                    incoming = null;
                    requested = null;
                    showManager(java.util.Arrays.asList(names.split("\n")));
                    return;
                }
                java.nio.file.Path payload = incoming.path;
                incoming = null;
                requested = null;
                if (p.kind() == 3)
                    runtimePreparation = new GuiPreparation(p.name(), true, payload);
                else
                    Minecraft.getInstance().setScreen(new MediaLoading(p.name(), false, payload));
            }
        } catch (Exception e) {
            if (incoming != null)
                incoming.close();
            incoming = null;
            requested = null;
            clearRuntime();
            if (Minecraft.getInstance().player != null)
                Minecraft.getInstance().player.displayClientMessage(Component.literal("CustomGUI: " + e.getMessage()), false);
        }
    }
}
