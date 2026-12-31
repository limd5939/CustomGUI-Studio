package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import java.util.function.Consumer;
import static dev.customgui.Studio.*;

/** GUI-owned product editor; no plugin-side config or client-initiated transaction. */
final class ShopEditor extends ScaledScreen {
    final AddonCenter parent;
    final Editor owner;
    String id = "", title = "", item = "", quantity = "1", price = "1", side = "buy", status = "";
    String currency = "emerald", buyPrice = "100", sellPrice = "50", maxUnits = "64", personal = "0", global = "0";
    String currencyName = "", detailFormat = "";
    boolean directTrade;
    String quickMode = "split", quickTip = "";
    int shiftBundles = QuickTrade.DEFAULT_SHIFT;
    ShopCatalog.Product original;

    ShopEditor(AddonCenter parent) {
        super(Component.literal("상점 상품 관리"));
        this.parent = parent;
        owner = parent.owner;
        var list = products();
        if (list.isEmpty())
            newDraft();
        else
            load(list.get(0));
    }

    List<ShopCatalog.Product> products() {
        return ShopCatalog.sanitize(owner.l.shopProducts);
    }

    void load(ShopCatalog.Product p) {
        original = p;
        id = p.id();
        title = p.title();
        item = p.itemId();
        quantity = "" + p.quantity();
        price = "" + p.price();
        side = p.side();
        currency = p.currency();
        buyPrice = Long.toString(p.buyPrice());
        sellPrice = Long.toString(p.sellPrice());
        maxUnits = Integer.toString(p.money() ? p.maxUnits() : 64);
        personal = Integer.toString(p.personalLimit());
        global = Integer.toString(p.globalLimit());
        currencyName = p.currencyName();
        detailFormat = p.detailFormat();
        directTrade = p.directTrade();
        quickMode = p.quickMode();
        quickTip=p.quickTip();shiftBundles=p.shiftBundles();
    }

    void newDraft() {
        original = null;
        id = UUID.randomUUID().toString();
        title = "";
        item = "minecraft:apple";
        quantity = "1";
        price = "1";
        side = "buy";
        currency = "emerald"; buyPrice = "100"; sellPrice = "50"; maxUnits = "64"; personal = "0"; global = "0";
        currencyName = ""; detailFormat = ""; directTrade = false; quickMode = "split"; quickTip="";shiftBundles=QuickTrade.DEFAULT_SHIFT;
    }

    boolean money() { return !"emerald".equals(currency); }

    boolean changed() {
        if (original == null)
            return !title.isBlank() || !item.equals("minecraft:apple") || !quantity.equals("1") || !price.equals("1")
                || directTrade || shiftBundles!=QuickTrade.DEFAULT_SHIFT || !quickTip.isBlank() || !side.equals("buy") || !currency.equals("emerald") || !currencyName.isEmpty() || !detailFormat.isEmpty();
        return !Objects.equals(title, original.title()) || !Objects.equals(item, original.itemId())
            || !quantity.equals("" + original.quantity()) || !side.equals(original.side()) || !currency.equals(original.currency())
            || directTrade != original.directTrade() || !quickMode.equals(original.quickMode()) || shiftBundles!=original.shiftBundles() || !quickTip.equals(original.quickTip()) || !currencyName.equals(original.currencyName()) || !detailFormat.equals(original.detailFormat())
            || (money() ? !buyPrice.equals("" + original.buyPrice()) || !sellPrice.equals("" + original.sellPrice())
                || !maxUnits.equals("" + original.maxUnits()) || !personal.equals("" + original.personalLimit()) || !global.equals("" + original.globalLimit())
                : !price.equals("" + original.price()));
    }

    boolean editable() {
        return parent.shopReady() && minecraft.player != null && minecraft.player.hasPermissions(2);
    }

    void choose() {
        if (changed()) {
            status = "먼저 적용 또는 내용 되돌리기를 눌러 주세요.";
            return;
        }
        var list = products();
        if (list.isEmpty()) {
            status = "등록된 상품 없음";
            return;
        }
        var labels = list.stream().map(p -> p.title() + " ×" + p.quantity() + " · " + ShopCatalog.sideLabel(p) + " · " + ShopCatalog.currencyLabel(p.currency())).toList();
        minecraft.setScreen(new ChoiceMenu(this, "GUI 상점 상품", labels, list.indexOf(original), i -> {
            load(list.get(i));
            status = "상품 선택";
        }));
    }

    void openPicker() {
        if (!editable()) {
            status = "상점 애드온 또는 권한 확인 필요";
            return;
        }
        minecraft.setScreen(new ItemPicker(this, "상품 아이템 선택", item, v -> ShopCatalog.item(v) && (money() || !"minecraft:emerald".equals(v)), this::editable, false, v -> {
            if (!editable() || !ShopCatalog.item(v.id()))
                return;
            item = v.id();
            if (title.isBlank())
                title = dev.customgui.api.DynamicListApi.clean(v.name(), 80);
            status = "선택: " + v.name() + " · 가격 및 수량 유지";
        }));
    }

    String previewKey = "";
    net.minecraft.world.item.ItemStack preview = net.minecraft.world.item.ItemStack.EMPTY;

    void save() {
        if (!editable()) {
            status = "상점 애드온 또는 권한 확인 필요";
            return;
        }
        try {
            String name = dev.customgui.api.DynamicListApi.clean(title.trim(), 80);
            String key = item.trim().toLowerCase(Locale.ROOT);
            var p = new ShopCatalog.Product(id, name, key, Integer.parseInt(quantity), money() ? 1 : Integer.parseInt(price), side, currency,
                money() ? Long.parseLong(buyPrice) : 100, money() ? Long.parseLong(sellPrice) : 50,
                money() ? Integer.parseInt(maxUnits) : 1, money() ? Integer.parseInt(personal) : 0, money() ? Integer.parseInt(global) : 0,
                currencyName, detailFormat, directTrade, quickMode,shiftBundles,quickTip);
            var rid = ResourceLocation.tryParse(key);
            if (p.directTrade() && QuickTrade.hint(p.buys(),p.sells(),p.quickMode()).equals("거래 비활성")) {
                status = "즉시 거래 방식과 구매/판매 방향을 확인하세요.";
                return;
            }
            if (!ShopCatalog.valid(p) || rid == null || !BuiltInRegistries.ITEM.containsKey(rid)) {
                status = money() ? "이름 / 아이템 / 가격 0~10억 / 최대 묶음 1~4096 확인" : "이름 / 바닐라 아이템 / 수량 1~64 / 가격 1~4096 확인";
                return;
            }
            var list = new ArrayList<>(products());
            int index = - 1;
            for (int i = 0; i < list.size(); i++)
                if (list.get(i).id().equals(id)) {
                    index = i;
                    break;
                }
            if (index < 0 && list.size() >= ShopCatalog.MAX_PRODUCTS) {
                status = "상품 최대 100개";
                return;
            }
            owner.checkpoint();
            if (index < 0)
                list.add(p);
            else
                list.set(index, p);
            owner.l.shopProducts = list;
            owner.invalidateBindings();
            load(p);
            status = "상품 적용 완료 · GUI 저장 필요";
            rebuildWidgets();
        } catch (NumberFormatException e) {
            status = "수량과 가격은 정수로 입력하세요.";
        }
    }

    void remove() {
        if (!editable() || original == null)
            return;
        var list = new ArrayList<>(products());
        if (!list.removeIf(p -> p.id().equals(id)))
            return;
        owner.checkpoint();
        owner.l.shopProducts = list;
        owner.invalidateBindings();
        if (list.isEmpty())
            newDraft();
        else
            load(list.get(0));
        status = "상품 삭제 · Ctrl+Z 가능";
        rebuildWidgets();
    }

    int pw() {
        return Math.min(420, width - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int ph() { return money() ? 388 : 302; }

    int py() { return Math.max(3, (height - ph()) / 2); }

    void btn(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(new StudioButton(text, x, y, w, 20, action));
    }

    void field(String label, String value, int x, int y, int w, int max, Consumer<String> change) {
        EditBox f = new StudioField(font, x, y, w, 18, Component.literal(label));
        f.setMaxLength(max);
        f.setValue(value);
        f.setResponder(change);
        addRenderableWidget(f);
    }

    void resetStock(int mode) {
        if (!editable() || original == null || !original.money() || changed()) {
            status = "상품 적용 및 GUI 저장 후 초기화하세요.";
            return;
        }
        minecraft.setScreen(new StudioConfirm(ok -> {
            if (ok && editable()) {
                ClientSync.resetStock(owner.name, original.stockId(), mode);
                status = "초기화 요청 · 서버 메시지 확인";
            }
            minecraft.setScreen(this);
        }, Component.literal("재고 초기화"), Component.literal("저장된 상품의 " + (mode == 1 ? "서버 재고" : "개인 구매 기록 전체") + "를 초기화할까요?")));
    }

    @Override
    protected void init() {
        setupUi();
        if (height < ph() + 6) {
            uiFactor = Math.min(uiFactor, minecraft.getWindow().getGuiScaledHeight() / (float)(ph() + 6));
            width = (int)(minecraft.getWindow().getGuiScaledWidth() / uiFactor);
            height = (int)(minecraft.getWindow().getGuiScaledHeight() / uiFactor);
        }
        int x = px() + 8, y = py(), w = pw() - 16, half = (w - 4) / 2, third = (w - 8) / 3;
        btn((original == null ? "새 상품" : font.plainSubstrByWidth(original.title(), w - 80)) + "  ▾  (" + products().size() + "/100)",
            x, y + 23, w, this::choose);
        field("상품 이름", title, x, y + 57, w, 80, v -> title = v);
        field("아이템 ID", item, x, y + 91, w - 90, 100, v -> item = v);
        btn("   아이템 선택", x + w - 86, y + 90, 86, this::openPicker);
        btn("화폐: " + ShopCatalog.currencyLabel(currency) + "  ▾", x, y + 115, half, () -> {
            minecraft.setScreen(new ChoiceMenu(this, "상품 화폐", List.of("에메랄드 교환", "GUI 경제 설정 따르기", "Vault / Essentials 연동", "코어 자체 화폐"),
                ShopCatalog.CURRENCIES.indexOf(currency), i -> {
                    currency = ShopCatalog.CURRENCIES.get(i);
                    if (!money() && "both".equals(side)) side = "buy";
                }));
        });
        btn("거래: " + ("both".equals(side) ? "구매 / 판매" : "sell".equals(side) ? "판매" : "구매") + "  ▾", x + half + 4, y + 115, half, () -> {
            var sides = money() ? List.of("buy", "sell", "both") : List.of("buy", "sell");
            minecraft.setScreen(new ChoiceMenu(this, "거래 방향", money() ? List.of("구매", "판매", "구매 / 판매") : List.of("구매", "판매"),
                sides.indexOf(side), i -> side = sides.get(i)));
        });
        if (money()) {
            field("거래 수량", quantity, x, y + 151, half, 2, v -> quantity = v);
            field("최대 묶음", maxUnits, x + half + 4, y + 151, half, 4, v -> maxUnits = v);
            field("구매가", buyPrice, x, y + 185, half, 10, v -> buyPrice = v);
            field("판매가", sellPrice, x + half + 4, y + 185, half, 10, v -> sellPrice = v);
            field("인당 구매 제한", personal, x, y + 219, half, 10, v -> personal = v);
            field("서버 재고", global, x + half + 4, y + 219, half, 10, v -> global = v);
            btn("서버 재고 초기화", x, y + 243, half, () -> resetStock(1));
            btn("개인 기록 초기화", x + half + 4, y + 243, half, () -> resetStock(2));
        } else {
            field("거래 수량", quantity, x, y + 151, half, 2, v -> quantity = v);
            field("에메랄드 가격", price, x + half + 4, y + 151, half, 4, v -> price = v);
        }
        int modeY=money() ? 267 : 181;
        btn("클릭: " + (directTrade ? QuickTrade.label(true,quickMode) : money() ? "거래창 열기" : "기본 교환") + "  ▾", x, y + modeY, w, () -> {
            var labels = new ArrayList<>(QuickTrade.LABELS);
            if(!money())labels.set(0,"기본 교환 (좌클릭)");
            minecraft.setScreen(new ChoiceMenu(this, "상품 클릭 방식", labels,
                QuickTrade.index(directTrade,quickMode), i -> {directTrade=i!=0;quickMode=QuickTrade.directMode(QuickTrade.MODES.get(i));}));
        });
        int actions = modeY + 24;
        btn("적용", x, y + actions, third, this::save);
        btn("되돌리기", x + third + 4, y + actions, third, () -> {
            if (original == null)
                newDraft();
            else
                load(original);
            rebuildWidgets();
        });
        btn("삭제", x + 2 * (third + 4), y + actions, third, () -> {
            if (original == null)
                return;
            minecraft.setScreen(new StudioConfirm(ok -> {
                if (ok)
                    remove();
                minecraft.setScreen(this);
            }, Component.literal("상품 삭제"), Component.literal("선택 상품을 이 GUI에서 삭제할까요?")));
        });
        btn("상품 표시 문구", x, y + actions + 24, half, () -> minecraft.setScreen(new ShopTextEditor(this)));
        btn("Shift / 툴팁",x+half+4,y+actions+24,half,()->minecraft.setScreen(new QuickTradeSettingsScreen(this,shiftBundles,quickTip,true,
            (units,tip)->{shiftBundles=units;quickTip=tip;status="설정 완료 · 상품 적용 필요";})));
        btn("+ 새 상품", x, y + ph() - 23, half, () -> {
            if (changed()) {
                status = "먼저 적용하거나 되돌리세요.";
                return;
            }
            newDraft();
            status = "새 상품 편집";
            rebuildWidgets();
        });
        btn("돌아가기", x + half + 4, y + ph() - 23, half, this::onClose);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float d) {
        renderBackground(g);
        int x = px() + 8, y = py(), w = pw() - 16, half = (w - 4) / 2;
        panel(g, px(), y, pw(), ph());
        g.drawCenteredString(font, "상점 상품 관리 · GUI", width / 2, y + 8, 0xffe2edf8);
        g.drawString(font, "표시 이름", x, y + 46, 0xffb5cbdc, false);
        g.drawString(font, "아이템 ID", x, y + 80, 0xffb5cbdc, false);
        g.drawString(font, "수량 (1~64)", x, y + 140, 0xffb5cbdc, false);
        g.drawString(font, money() ? "최대 거래 묶음 (1~4096)" : "에메랄드 가격 (1~4096)", x + half + 4, y + 140, 0xffb5cbdc, false);
        if (money()) {
            g.drawString(font, "구매가 (묶음당)", x, y + 174, 0xffb5cbdc, false);
            g.drawString(font, "판매가 (묶음당)", x + half + 4, y + 174, 0xffb5cbdc, false);
            g.drawString(font, "인당 구매 제한 (0=무제한)", x, y + 208, 0xffb5cbdc, false);
            g.drawString(font, "서버 재고 (0=무제한)", x + half + 4, y + 208, 0xffb5cbdc, false);
        }
        g.drawString(font, font.plainSubstrByWidth(status.isBlank() ? "상품 적용 후 Ctrl+S로 GUI 저장" : status, w), x, y + ph() - 39,
            0xffb5d4ed, false);
        renderControls(g, mx, my, d);
        if (!previewKey.equals(item)) {
            previewKey = item;
            preview = ItemPicker.iconFor(item);
        }
        if (!preview.isEmpty())
            g.renderItem(preview, x + w - 82, y + 92);
    }

    @Override
    public void tick() {
        super.tick();
        if (!AddonClient.shop()) {
            owner.status = "상점 애드온 연결 해제";
            owner.invalidateBindings();
            minecraft.setScreen(owner);
        }
    }

    @Override
    public void onClose() {
        if (changed()) {
            status = "미적용 내용이 있습니다. 적용 또는 되돌리기를 눌러 주세요.";
            return;
        }
        owner.invalidateBindings();
        minecraft.setScreen(parent);
    }
}
