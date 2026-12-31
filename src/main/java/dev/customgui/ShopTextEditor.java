package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Display-only draft settings; the product editor remains the single commit point. */
final class ShopTextEditor extends ScaledScreen {
    final ShopEditor parent;
    EditBox alias, format;
    String currency, detail;
    String status = "";

    ShopTextEditor(ShopEditor parent) {
        super(Component.literal("상품 표시 문구"));
        this.parent = parent;
        currency = parent.currencyName;
        detail = parent.detailFormat;
    }

    int pw() { return Math.min(440, width - 12); }
    int px() { return (width - pw()) / 2; }
    int py() { return (height - 242) / 2; }

    void btn(String name, int x, int y, int w, Runnable action) {
        addRenderableWidget(new StudioButton(name, x, y, w, 20, action));
    }

    @Override protected void init() {
        setupUi();
        int x = px() + 10, y = py(), w = pw() - 20;
        alias = new StudioField(font, x, y + 37, w - 78, 18, Component.literal("표시 화폐명"));
        alias.setMaxLength(32);
        alias.setValue(currency);
        alias.setResponder(v -> currency = v);
        addRenderableWidget(alias);
        btn("기본 이름", x + w - 74, y + 36, 74, () -> alias.setValue(""));
        format = new StudioField(font, x, y + 76, w, 18, Component.literal("상품 설명"));
        format.setMaxLength(192);
        format.setValue(detail);
        format.setResponder(v -> detail = v);
        addRenderableWidget(format);
        int part = (w - 8) / 3;
        btn("기본 문구", x, y + 100, part, () -> format.setValue(""));
        btn("가격만", x + part + 4, y + 100, part, () -> format.setValue("%row_field_price% %row_field_currency%"));
        btn("구매 · 판매", x + 2 * (part + 4), y + 100, part,
            () -> format.setValue("both".equals(parent.side)
                ? "구매 %row_field_buy_price% / 판매 %row_field_sell_price% %row_field_currency%"
                : ("sell".equals(parent.side) ? "판매" : "구매") + " %row_field_price% %row_field_currency%"));
        btn("변수 삽입 ▾", x, y + 124, w, () -> {
            var labels = java.util.List.of("상품명", "묶음 수량", "구매가", "판매가", "현재가", "화폐명", "거래 방향", "보유 잔액", "개인 남은 재고", "서버 남은 재고");
            var tokens = java.util.List.of("%row_title%", "%row_field_quantity%", "%row_field_buy_price%", "%row_field_sell_price%",
                "%row_field_price%", "%row_field_currency%", "%row_field_side%", "%row_field_balance%", "%row_field_personal_stock%", "%row_field_server_stock%");
            openChoices(labels, -1, x, y + 124, w, 20, i -> {
                String current = format.getValue(), token = tokens.get(i);
                if (current.length() + token.length() <= 192) format.setValue(current + token);
                else status = "문구 길이 제한 (192자)";
            });
        });
        int half = (w - 4) / 2;
        btn("취소", x, y + 216, half, this::onClose);
        btn("적용", x + half + 4, y + 216, half, () -> {
            if (!parent.editable()) { status = "상점 애드온 또는 권한 확인 필요"; return; }
            parent.currencyName = dev.customgui.api.DynamicListApi.clean(currency, 32).trim();
            parent.detailFormat = dev.customgui.api.DynamicListApi.clean(detail, 192).trim();
            parent.status = "표시 문구 설정 완료 · 상품 적용 필요";
            minecraft.setScreen(parent);
        });
    }

    String preview() {
        try {
            var p = new ShopCatalog.Product(parent.id, parent.title.isBlank() ? "상품" : parent.title, parent.item,
                Integer.parseInt(parent.quantity), parent.money() ? 1 : Integer.parseInt(parent.price),
                parent.side, parent.currency, parent.money() ? Long.parseLong(parent.buyPrice) : 100,
                parent.money() ? Long.parseLong(parent.sellPrice) : 50, 1, 0, 0, currency, detail, parent.directTrade, parent.quickMode);
            return ShopCatalog.row(p, "1000", ShopCatalog.currencyLabel(p.currency()), -1, -1).detail();
        } catch (RuntimeException ex) {
            return "상품의 수량과 가격을 먼저 확인하세요.";
        }
    }

    @Override protected void renderUi(GuiGraphics g, int mx, int my, float d) {
        renderBackground(g);
        int x = px() + 10, y = py(), w = pw() - 20;
        panel(g, px(), y, pw(), 242);
        g.drawCenteredString(font, "상품 표시 문구", width / 2, y + 9, 0xffe2edf8);
        g.drawString(font, "표시 화폐명 (비우면 기존 화폐명)", x, y + 25, 0xffb5cbdc, false);
        g.drawString(font, "상품 설명 (%row_detail% · 비우면 자동)", x, y + 64, 0xffb5cbdc, false);
        g.drawString(font, "미리보기", x, y + 152, 0xffb5cbdc, false);
        g.drawString(font, font.plainSubstrByWidth(preview(), w), x, y + 167, 0xffe2edf8, false);
        g.drawString(font, font.plainSubstrByWidth(status.isBlank() ? "표시 문구만 변경 · 실제 경제 및 가격은 그대로" : status, w), x, y + 185, 0xffb5cbdc, false);
        g.drawString(font, font.plainSubstrByWidth("변수: %row_field_trade_hint%, %row_field_trade_mode% 등", w), x, y + 199, 0xffb5cbdc, false);
        renderControls(g, mx, my, d);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
