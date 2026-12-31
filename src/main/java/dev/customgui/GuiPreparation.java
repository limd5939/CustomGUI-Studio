package dev.customgui;

import java.util.*;
import java.util.concurrent.*;

/** Asynchronous disk preparation; advance only on the render/client thread. */
final class GuiPreparation {
    private static final ExecutorService DISK = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "CustomGUI GUI preparation");
        thread.setDaemon(true);
        return thread;
    });
    final java.nio.file.Path workspace;
    final String name;
    final boolean playerView;
    final CompletableFuture<Studio.Layout> work;
    Studio.Layout layout;
    final Set<String> assets = new LinkedHashSet<>();
    String status = "GUI 여는 중...";
    boolean failed;

    GuiPreparation(String name, boolean playerView, java.nio.file.Path payload) {
        this.name = name;
        this.playerView = playerView;
        workspace = ClientWorkspace.root();
        work = CompletableFuture.supplyAsync(() -> {
            try {
                var json = Sync.unpack(workspace, name, payload, false);
                String revision = json.has("_cguiEditRevision") ? json.remove("_cguiEditRevision").getAsString() : "missing";
                var parsed = Studio.G.fromJson(json, Studio.Layout.class);
                if (!playerView) {
                    if (!HistoryStore.validRevision(revision)) throw new IllegalStateException("편집 저장본 식별 오류");
                    parsed.editRevision = revision;
                }
                return parsed;
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, DISK);
    }

    boolean advance() {
        if (failed)
            return false;
        try {
            if (!workspace.equals(ClientWorkspace.root())) throw new IllegalStateException("작업 공간 변경");
            if (layout == null) {
                if (!work.isDone())
                    return false;
                layout = work.join();
                if (playerView)
                    DynamicLayout.expand(layout, false, a -> Studio.G.fromJson(Studio.G.toJson(a), Studio.Element.class));
                else {
                    layout.dynamicToken = "";
                    if (layout.dynamicSnapshots != null)
                        layout.dynamicSnapshots.clear();
                }
                for (var a : layout.elements)
                    for (String f : Studio.refs(a))
                        if (!f.isBlank())
                            assets.add(f);
            }
            int ready = 0;
            for (String f : assets) {
                var e = MediaCache.get(f, false);
                if (e.error != null) {
                    if (playerView)
                        throw new IllegalStateException(f + ": " + e.error);
                    ready++;
                } else if (e.id != null || e.gif != null)
                    ready++;
            }
            status = "GUI 리소스 준비 중: " + ready + " / " + assets.size();
            return ready == assets.size();
        } catch (Exception e) {
            failed = true;
            status = "리소스 오류: " + (e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
            return false;
        }
    }

}
