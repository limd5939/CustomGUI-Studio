package dev.customgui;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import static dev.customgui.Studio.*;

/** Element animation and visibility authoring. Apply is one undo checkpoint. */
final class MotionPanel extends Studio.ScaledScreen {
    private final Studio.Editor owner;
    private final Studio.Element element;
    private ElementMotion.Settings draft;
    private final Map<String, EditBox> fields = new LinkedHashMap<>();
    private boolean conditions;
    private String status = "";

    MotionPanel(Studio.Editor owner, Studio.Element element) {
        super(Component.literal("요소 연출 / 표시 조건"));
        this.owner = owner; this.element = element;
        draft = (element.motion == null ? new ElementMotion.Settings() : element.motion).sanitized();
    }

    int pw() { return Math.min(310, width - 16); }
    int px() { return (width - pw()) / 2; }
    int py() { return Math.max(4, (height - 250) / 2); }

    private void btn(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(new StudioButton(text, x, y, w, 20, action));
    }
    private void field(String text, String value, int x, int y, int w, int max) {
        var box = new StudioField(font, x, y, w, 18, Component.literal(text));
        box.setMaxLength(max); box.setValue(value);
        fields.put(text, box); addRenderableWidget(box);
    }
    private void field(String text, int value, int x, int y, int w) { field(text, Integer.toString(value), x, y, w, 5); }
    private int num(String key, int min, int max) {
        int n = Integer.parseInt(fields.get(key).getValue());
        if (n < min || n > max) throw new IllegalArgumentException(key);
        return n;
    }

    private boolean read() {
        try {
            if (conditions) {
                int health = num("체력 기준 %", 1, 100);
                String held = fields.get("주 손 아이템 ID").getValue().trim();
                if ("holding".equals(draft.condition)) {
                    var id = ResourceLocation.tryParse(held);
                    if (id == null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id))
                        throw new IllegalArgumentException("아이템 ID");
                    held = id.toString();
                }
                draft.health = health; draft.heldItem = held;
            } else {
                int duration = num("시간 ms", 50, 2000), delay = num("지연 ms", 0, 3000);
                int distance = num("거리 px", 0, 96), hover = num("호버 %", 100, 130);
                int press = num("클릭 %", 70, 100), pulse = num("반복 폭 %", 0, 15), period = num("반복 주기 ms", 300, 5000);
                draft.duration = duration; draft.delay = delay; draft.distance = distance;
                draft.hover = hover; draft.press = press; draft.pulse = pulse; draft.period = period;
            }
            status = "";
            return true;
        } catch (IllegalArgumentException ex) {
            status = "입력 범위 또는 아이템 ID를 확인하세요.";
            return false;
        }
    }

    private void change(Runnable action) {
        if (!read()) return;
        action.run(); rebuildWidgets();
    }

    @Override protected void init() {
        setupUi(); fields.clear();
        int x = px() + 12, y = py(), w = pw() - 24, half = (w - 4) / 2, third = (w - 8) / 3;
        btn((conditions ? "" : "• ") + "애니메이션", x, y + 24, half, () -> change(() -> conditions = false));
        btn((conditions ? "• " : "") + "표시 조건", x + half + 4, y + 24, half, () -> change(() -> conditions = true));
        if (!conditions) {
            int i = ElementMotion.EFFECTS.indexOf(draft.effect);
            btn("등장: " + ElementMotion.EFFECT_LABELS.get(i) + "  ›", x, y + 50, w, () -> change(() ->
                draft.effect = ElementMotion.EFFECTS.get((i + 1) % ElementMotion.EFFECTS.size())));
            field("시간 ms", draft.duration, x, y + 84, third);
            field("지연 ms", draft.delay, x + third + 4, y + 84, third);
            field("거리 px", draft.distance, x + 2 * (third + 4), y + 84, third);
            field("호버 %", draft.hover, x, y + 117, half);
            field("클릭 %", draft.press, x + half + 4, y + 117, half);
            field("반복 폭 %", draft.pulse, x, y + 150, half);
            field("반복 주기 ms", draft.period, x + half + 4, y + 150, half);
            btn("조건 퇴장: " + (draft.exit ? "ON" : "OFF"), x, y + 176, w, () -> change(() -> draft.exit = !draft.exit));
        } else {
            int i = ElementMotion.CONDITIONS.indexOf(draft.condition);
            btn("표시: " + ElementMotion.CONDITION_LABELS.get(i) + "  ›", x, y + 50, w, () -> change(() ->
                draft.condition = ElementMotion.CONDITIONS.get((i + 1) % ElementMotion.CONDITIONS.size())));
            btn("조건 반전: " + (draft.invert ? "ON" : "OFF"), x, y + 76, w, () -> change(() -> draft.invert = !draft.invert));
            field("체력 기준 %", draft.health, x, y + 113, w);
            field("주 손 아이템 ID", draft.heldItem, x, y + 147, w, 128);
            btn("현재 손 아이템 사용", x, y + 173, w, () -> {
                var p = minecraft.player;
                if (p != null && !p.getMainHandItem().isEmpty())
                    fields.get("주 손 아이템 ID").setValue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());
            });
        }
        btn("취소", x, y + 226, half, this::onClose);
        var apply = new StudioButton("적용", x + half + 4, y + 226, half, 20, () -> {
            if (!read() || !owner.l.elements.contains(element)) return;
            owner.checkpoint();
            element.motion = draft.sanitized();
            owner.refreshSelection(element);
            onClose();
        });
        apply.primaryAction = true;
        addRenderableWidget(apply);
    }

    @Override protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        int x = px(), y = py();
        panel(g, x, y, pw(), 250);
        g.drawString(font, font.plainSubstrByWidth("요소 연출 / " + element.layerName, pw() - 24), x + 12, y + 8, EditorTheme.TEXT, false);
        for (var entry : fields.entrySet())
            g.drawString(font, entry.getKey(), entry.getValue().getX() - 4, entry.getValue().getY() - 11, 0xffb8c5d4);
        g.drawString(font, conditions ? "표시 조건은 실제 플레이어 상태를 기준으로 합니다." :
            "100% = 기본 크기 · 반복 폭 0 = 반복 없음", x + 12, y + 201, 0xffaab8c8);
        g.drawString(font, font.plainSubstrByWidth(status, pw() - 24), x + 12, y + 213, 0xffffba80);
        renderControls(g, mx, my, dt);
    }

    @Override public void onClose() { minecraft.setScreen(owner); }
}
