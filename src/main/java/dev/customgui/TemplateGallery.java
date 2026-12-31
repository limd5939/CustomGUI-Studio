package dev.customgui;

import java.io.InputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Imports a copy into the local editor; publishing still requires an explicit save. */
final class TemplateGallery extends Studio.ScaledScreen {
    private final GuiManagerScreen parent;
    private List<String> files = List.of();
    private int page;
    private String status = "";

    TemplateGallery(GuiManagerScreen parent) {
        super(Component.literal("공유 ZIP 가져오기"));
        this.parent = parent;
    }

    private void button(String label, int x, int y, int w, Runnable run) {
        addRenderableWidget(Studio.studioButton(Component.literal(label), b -> run.run(), x, y, w, 20));
    }

    private int left() { return (width - 300) / 2; }
    private int top() { return (height - 210) / 2; }

    private void refresh() {
        try {
            Studio.dirs();
            try (var paths = Files.list(ClientWorkspace.root().resolve("imports"))) {
                files = paths.filter(p -> Files.isRegularFile(p) && !Files.isSymbolicLink(p))
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".zip"))
                    .map(n -> n.substring(0, n.length() - 4))
                    .filter(n -> n.matches("[\\p{L}\\p{N}_-]{1,64}"))
                    .sorted(String.CASE_INSENSITIVE_ORDER).limit(1000).toList();
            }
            page = Math.max(0, Math.min(page, Math.max(0, (files.size() - 1) / 4)));
        } catch (IOException ex) {
            files = List.of(); page = 0; status = "폴더 읽기 실패";
        }
    }

    @Override protected void init() {
        setupUi();
        refresh();
        int x = left(), y = top();
        for (int i = 0; i < 4 && page * 4 + i < files.size(); i++) {
            String n = files.get(page * 4 + i);
            String shortName = font.plainSubstrByWidth(n, 195);
            button(shortName, x + 8, y + 44 + 23 * i, 211, () -> open(n));
            button("검토", x + 224, y + 44 + 23 * i, 68, () -> open(n));
        }
        button("<", x + 8, y + 145, 28, () -> { page--; rebuildWidgets(); });
        button(">", x + 40, y + 145, 28, () -> { page++; rebuildWidgets(); });
        button("폴더 열기", x + 72, y + 145, 64, () -> { try { net.minecraft.Util.getPlatform().openFile(ClientWorkspace.prepare().resolve("imports").toFile()); } catch (Exception e) { status = e.getMessage(); } });
        button("새로고침", x + 140, y + 145, 76, () -> { status = ""; rebuildWidgets(); });
        button("돌아가기", x + 220, y + 145, 72, this::onClose);
    }

    private void open(String name) {
        if (minecraft.player == null || !minecraft.player.hasPermissions(2)) {
            status = "관리자 권한 필요"; return;
        }
        try (InputStream in = Files.newInputStream(ClientWorkspace.root().resolve("imports").resolve(Studio.safe(name) + ".zip"))) {
            SharedZipReview review = SharedZipReview.inspect(in, AddonClient.state());
            minecraft.setScreen(new SharedZipReviewScreen(this, name, review));
        } catch (Exception ex) {
            status = "검증 실패: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
        }
    }

    void importReviewed(String name, SharedZipReview review) {
        if (minecraft.player == null || !minecraft.player.hasPermissions(2)) {
            status = "관리자 권한 필요";
            minecraft.setScreen(this);
            return;
        }
        try {
            String target = Studio.importSharedZip(name, review, parent.names);
            var editor = new Studio.Editor(target, Studio.load(target), false);
            editor.dirty = true;
            editor.status = "가져온 복사본 · 확인 후 저장하면 서버 적용";
            minecraft.setScreen(editor);
        } catch (Exception ex) {
            status = "가져오기 실패: " + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
            minecraft.setScreen(this);
        }
    }

    @Override protected void renderUi(GuiGraphics g, int mx, int my, float d) {
        renderBackground(g);
        int x = left(), y = top();
        EditorTheme.rounded(g,x,y,300,210,7,0xff4b5664);
        EditorTheme.rounded(g,x+1,y+1,298,208,6,0xff242932);
        g.drawCenteredString(font, title, x + 150, y + 10, 0xffeff3fa);
        g.drawString(font, "현재 작업 공간의 imports 폴더", x + 8, y + 27, 0xffb6c9dc);
        if (files.isEmpty()) g.drawCenteredString(font, "ZIP을 imports 폴더에 넣어 주세요.", x + 150, y + 85, 0xff9cabbc);
        g.drawString(font, (page+1)+"/"+Math.max(1,(files.size()+3)/4), x + 8, y + 135, 0xffb6c9dc);
        g.drawString(font, font.plainSubstrByWidth(status.isBlank() ? "검토 후 복사본 생성 · 서버 적용은 저장 후" : status,284), x+8,y+174,0xffd1deeb);
        g.drawString(font, "공유 파일 속 명령어와 거래 연결은 검토하세요.", x+8,y+189,0xff9cabbc);
        renderControls(g,mx,my,d);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
