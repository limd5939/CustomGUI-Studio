package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** A validated, read-only snapshot; confirm imports those bytes, not a later file replacement. */
final class SharedZipReviewScreen extends ScaledScreen {
    private static final int WARNINGS_PER_PAGE = 5;
    final TemplateGallery parent;
    final String name;
    final SharedZipReview review;
    int page;

    SharedZipReviewScreen(TemplateGallery parent, String name, SharedZipReview review) {
        super(Component.literal("공유 GUI 검토"));
        this.parent = parent;
        this.name = name;
        this.review = review;
    }
    int pw() { return Math.min(400, width - 16); }
    int px() { return (width - pw()) / 2; }
    int py() { return (height - 230) / 2; }
    int pages() { return Math.max(1, (review.warnings.size() + WARNINGS_PER_PAGE - 1) / WARNINGS_PER_PAGE); }
    void button(String name, int x, int y, int w, Runnable action) {
        addRenderableWidget(new StudioButton(name, x, y, w, 20, action));
    }

    @Override protected void init() {
        setupUi();
        int x = px() + 10, y = py(), w = pw() - 20;
        button("<", x, y + 156, 30, () -> page = Math.max(0, page - 1));
        button(">", x + 34, y + 156, 30, () -> page = Math.min(pages() - 1, page + 1));
        int half = (w - 4) / 2;
        button("취소", x, y + 204, half, this::onClose);
        var confirm = new StudioButton("복사본 가져오기", x + half + 4, y + 204, half, 20, () -> parent.importReviewed(name, review));
        confirm.primaryAction = true;
        addRenderableWidget(confirm);
    }

    @Override protected void renderUi(GuiGraphics g, int mx, int my, float d) {
        renderBackground(g);
        int x = px() + 10, y = py(), w = pw() - 20;
        panel(g, px(), y, pw(), 230);
        g.drawCenteredString(font, title, width / 2, y + 10, 0xffe2edf8);
        g.drawString(font, font.plainSubstrByWidth(name + ".zip", w), x, y + 27, 0xffe2edf8, false);
        g.drawString(font, "페이지 " + review.layout.pages + " · 요소 " + review.layout.elements.size() + " · 미디어 " + review.needed.size(), x, y + 42, 0xffa9c8df, false);
        g.drawString(font, "구조/미디어 검사 완료  ·  확인 사항 " + review.warnings.size() + "개", x, y + 59, 0xff9fd8b6, false);
        if (review.warnings.isEmpty())
            g.drawString(font, "추가 확인 사항 없음", x, y + 83, 0xffa9c8df, false);
        for (int i = 0; i < WARNINGS_PER_PAGE && page * WARNINGS_PER_PAGE + i < review.warnings.size(); i++)
            g.drawString(font, font.plainSubstrByWidth("• " + review.warnings.get(page * WARNINGS_PER_PAGE + i), w), x, y + 77 + i * 14, 0xffe6c599, false);
        g.drawString(font, (page + 1) + "/" + pages(), x + 75, y + 162, 0xffb5cbdc, false);
        g.drawString(font, font.plainSubstrByWidth("서버 게시 및 거래 연결은 편집/저장 전 검토하세요.", w), x, y + 187, 0xffb5cbdc, false);
        renderControls(g, mx, my, d);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
