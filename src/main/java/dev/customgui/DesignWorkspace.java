package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import java.nio.file.*;
import java.util.*;
import static dev.customgui.Studio.*;

/** Draft-based edit window, with explicit batch apply and reusable local presets. */
final class DesignWorkspace extends ScaledScreen {
    final Editor owner;
    final Element draft = new Element();
    final Element target;
    final Map<String, EditBox> fields = new LinkedHashMap<>();
    int tab, state, scope;
    String status = "", preset = "default";

    DesignWorkspace(Editor owner, boolean tip) {
        super(Component.literal("디자인 관리"));
        this.owner = owner;
        tab = tip ? 1 : 0;
        target = owner.selected != null && owner.l.elements.contains(owner.selected) ? owner.selected : null;
        Element source = target != null ? target : owner.l.elements.stream().filter(SurfaceStyle::eligible).findFirst().orElse(new Element());
        DesignData.copy(source, draft);
        SurfaceStyle.copySurface(source, draft);
        draft.type = source.type;
        draft.scrollBackgroundHover = true;
        draft.transparent = false;
        scope = target == null ? 1 : 0;
        if (draft.tooltipDesign == null)
            draft.tooltipDesign = new DesignData.Tip();
    }

    int pw() {
        return Math.min(440, width - 12);
    }

    int px() {
        return (width - pw()) / 2;
    }

    int py() {
        return Math.max(2, (height - 268) / 2);
    }

    void btn(String s, int x, int y, int w, Runnable r) {
        addRenderableWidget(new StudioButton(s, x, y, w, 19, r));
    }

    void field(String label, String v, int x, int y, int w, int max) {
        var f = new StudioField(font, x, y, w, 17, Component.literal(label));
        f.setMaxLength(max);
        f.setValue(Objects.toString(v, ""));
        fields.put(label, f);
        addRenderableWidget(f);
    }

    String val(String k) {
        return fields.get(k).getValue().trim();
    }

    String hex(String k, boolean optional) {
        String s = val(k);
        if (optional && s.isBlank())
            return "";
        if (!s.matches("[0-9a-fA-F]{6}"))
            throw new IllegalArgumentException();
        return s.toUpperCase(Locale.ROOT);
    }

    int num(String k, int lo, int hi) {
        int n = Integer.parseInt(val(k));
        if (n < lo || n > hi)
            throw new IllegalArgumentException();
        return n;
    }

    DesignData.State current() {
        return DesignData.state(draft, state);
    }

    DesignData.State defaults() {
        var p = SurfaceStyle.paint(draft, state == 1, state == 2, state == 3);
        var s = new DesignData.State();
        s.color = String.format("%06X", p.fill() & 0xffffff);
        s.border = String.format("%06X", p.border() & 0xffffff);
        s.radius = p.radius();
        s.opacity = draft.surfaceOpacity;
        return s;
    }

    boolean collect() {
        try {
            preset = val("프리셋 이름");
            if (!preset.matches("[\\p{L}\\p{N}_-]{1,32}"))
                throw new IllegalArgumentException();
            if (tab == 0 && current() != null) {
                var s = current();
                String color = hex("배경 HEX", false), border = hex("테두리 HEX", false), grad = hex("그라데이션 끝", true);
                int radius = num("모서리", 0, 24), op = num("불투명도", 0, 100), stroke = num("테두리 두께", 0, 5), shadow = num("그림자",
                    0, 5);
                s.color = color;
                s.border = border;
                s.gradient = grad;
                s.radius = radius;
                s.opacity = op;
                s.stroke = stroke;
                s.shadow = shadow;
            } else if (tab == 1) {
                var t = draft.tooltipDesign;
                String color = hex("배경 HEX", false), border = hex("테두리 HEX", false), title = hex("제목 HEX", false), body = hex("본문 HEX",
                    false);
                int r = num("모서리", 0, 24), op = num("불투명도", 0, 100), stroke = num("테두리 두께", 0, 5), padding = num("여백", 2,
                    16);
                t.color = color;
                t.border = border;
                t.titleColor = title;
                t.textColor = body;
                t.radius = r;
                t.opacity = op;
                t.stroke = stroke;
                t.padding = padding;
            } else if (tab == 2) {
                var t = draft.tooltipDesign;
                String content = fields.get("내용 (\\n 줄바꿈)").getValue(), fontId = val("폰트 ID");
                if (!fontId.equals("default") && net.minecraft.resources.ResourceLocation.tryParse(fontId) == null)
                    throw new IllegalArgumentException();
                int scale = num("크기 %", 50, 200), delay = num("지연 ms", 0, 3000), x = num("오프셋 X", - 4096, 4096), y = num("오프셋 Y",
                    - 4096, 4096);
                t.text = content;
                t.font = fontId;
                t.scale = scale;
                t.delay = delay;
                t.offsetX = x;
                t.offsetY = y;
            }
            return true;
        } catch (RuntimeException e) {
            status = "입력값 범위 또는 프리셋 이름을 확인하세요.";
            return false;
        }
    }

    void change(Runnable r) {
        if (collect()) {
            r.run();
            status = "";
            rebuildWidgets();
        }
    }

    void image() {
        if (!collect())
            return;
        var s = current();
        if (tab == 0 && s == null)
            return;
        minecraft.setScreen(new Picker(owner, this, v -> {
            if (tab == 0)
                s.image = v;
            else
                draft.tooltipDesign.image = v;
        }));
    }

    void applyDesign() {
        if (!collect())
            return;
        var targets = owner.l.elements.stream().filter(e -> !e.locked && (SurfaceStyle.eligible(e) || tab != 0 && scope == 0) && (scope == 2 || scope == 1
            && (e.page == owner.currentPage || e.page == 0) || scope == 0 && e == target)).toList();
        if (targets.isEmpty()) {
            status = "수정 가능한 대상이 없습니다.";
            return;
        }
        owner.checkpoint();
        for (Element e : targets) {
            if (tab == 0) {
                e.designStates = null;
                for (int i = 0; i < 4; i++) {
                    var s = DesignData.state(draft, i);
                    if (s != null)
                        DesignData.set(e, i, s.copy());
                }
            } else
                e.tooltipDesign = draft.tooltipDesign.copy();
        }
        owner.status = "디자인 적용 · " + targets.size() + "개 · Ctrl+S";
        owner.refreshEditorWidgets();
        minecraft.setScreen(owner);
    }

    Path presetPath() throws java.io.IOException {
        Path p = ClientWorkspace.root().resolve("design-presets");
        Files.createDirectories(p);
        return p.resolve(preset + ".json");
    }

    void savePreset() {
        if (!collect())
            return;
        try {
            Path p = presetPath();
            var temp = Files.createTempFile(p.getParent(), "design-", ".tmp");
            try {
                Files.writeString(temp, G.toJson(draft));
                Files.move(temp, p, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
            status = "프리셋 저장 완료";
        } catch (Exception e) {
            status = "프리셋 저장 실패";
        }
    }

    void loadPreset() {
        if (!collect())
            return;
        try {
            Path p = presetPath();
            if (Files.size(p) > 128 * 1024)
                throw new IllegalArgumentException();
            Element e = G.fromJson(Files.readString(p), Element.class);
            DesignData.copy(e, draft);
            if (draft.tooltipDesign == null)
                draft.tooltipDesign = new DesignData.Tip();
            status = "프리셋 불러오기 완료";
            rebuildWidgets();
        } catch (Exception e) {
            status = "프리셋 없음 또는 오류";
        }
    }

    @Override
    protected void init() {
        setupUi();
        if (height < 272) {
            uiFactor = Math.min(uiFactor, minecraft.getWindow().getGuiScaledHeight() / 272f);
            width = (int) Math.ceil(minecraft.getWindow().getGuiScaledWidth() / uiFactor);
            height = (int) Math.ceil(minecraft.getWindow().getGuiScaledHeight() / uiFactor);
        }
        fields.clear();
        int x = px() + 8, y = py(), w = pw() - 16, half = (w - 4) / 2, third = (w - 8) / 3, q = (w - 12) / 4;
        String[] tabs = {
            "표면 상태", "툴팁 표면", "툴팁 내용"
        };
        for (int i = 0; i < 3; i++) {
            final int j = i;
            btn((tab == i ? "• " : "") + tabs[i], x + i * (third + 4), y + 19, third, () -> change(() -> tab = j));
        }
        if (tab == 0) {
            for (int i = 0; i < 4; i++) {
                final int j = i;
                btn((state == i ? "• " : "") + DesignData.LABELS[i], x + i * (q + 4), y + 41, q, () -> change(() -> state = j));
            }
            var s = current();
            btn(s == null ? "기존 표면 사용 · 눌러 커스텀" : "커스텀 사용 · 눌러 기존 복원", x, y + 64, w, () -> change(() -> DesignData.set(draft,
                state, current() == null ? defaults() : null)));
            if (s != null) {
                field("배경 HEX", s.color, x, y + 100, q, 6);
                field("테두리 HEX", s.border, x + q + 4, y + 100, q, 6);
                field("그라데이션 끝", s.gradient, x + 2 * (q + 4), y + 100, q, 6);
                field("모서리", "" + s.radius, x + 3 * (q + 4), y + 100, q, 2);
                field("불투명도", "" + s.opacity, x, y + 133, q, 3);
                field("테두리 두께", "" + s.stroke, x + q + 4, y + 133, q, 1);
                field("그림자", "" + s.shadow, x + 2 * (q + 4), y + 133, q, 1);
                btn("PNG 선택", x + 3 * (q + 4), y + 131, q, this::image);
                btn("PNG 제거", x + w - 85, y + 155, 85, () -> change(() -> s.image = ""));
            }
        } else if (tab == 1) {
            var t = draft.tooltipDesign;
            btn("표시: " + (t.enabled ? "ON" : "OFF"), x, y + 42, half, () -> change(() -> t.enabled = !t.enabled));
            btn("PNG 선택", x + half + 4, y + 42, half, this::image);
            field("배경 HEX", t.color, x, y + 79, q, 6);
            field("테두리 HEX", t.border, x + q + 4, y + 79, q, 6);
            field("제목 HEX", t.titleColor, x + 2 * (q + 4), y + 79, q, 6);
            field("본문 HEX", t.textColor, x + 3 * (q + 4), y + 79, q, 6);
            field("모서리", "" + t.radius, x, y + 112, q, 2);
            field("불투명도", "" + t.opacity, x + q + 4, y + 112, q, 3);
            field("테두리 두께", "" + t.stroke, x + 2 * (q + 4), y + 112, q, 1);
            field("여백", "" + t.padding, x + 3 * (q + 4), y + 112, q, 2);
            btn("그림자: " + (t.shadow > 0 ? "ON" : "OFF"), x, y + 135, half, () -> change(() -> t.shadow = t.shadow > 0 ? 0 : 2));
            btn("PNG 제거", x + half + 4, y + 135, half, () -> change(() -> t.image = ""));
        } else {
            var t = draft.tooltipDesign;
            field("내용 (\\n 줄바꿈)", t.text, x, y + 58, w, 512);
            field("폰트 ID", t.font, x, y + 90, half, 100);
            field("크기 %", "" + t.scale, x + half + 4, y + 90, half, 3);
            field("지연 ms", "" + t.delay, x, y + 122, q, 4);
            field("오프셋 X", "" + t.offsetX, x + q + 4, y + 122, q, 5);
            field("오프셋 Y", "" + t.offsetY, x + 2 * (q + 4), y + 122, q, 5);
            btn("위치: " + switch (Objects.toString(t.position, "cursor")) {
                case "fixed" -> "고정";
                case "element" -> "요소";
                default -> "커서";
            }, x + 3 * (q + 4), y + 120, q, () -> change(() -> t.position = "cursor".equals(t.position) ? "element" : "element".equals(t.position) ? "fixed" : "cursor"));
            btn("정렬: " + ("center".equals(t.align) ? "중앙" : "좌측"), x, y + 143, half, () -> change(() -> t.align = "center".equals(t.align) ? "left" : "center"));
            btn("변수 삽입 ▾", x + half + 4, y + 143, half, () -> {
                if (collect()) {
                    var tokens = List.of("%name%", "%value%", "%quest_title%", "%quest_detail%", "%quest_reward%", "%quest_status%",
                        "%buy_price%", "%sell_price%", "%stock%", "%balance%", "%row_title%", "%row_detail%", "%row_field_progress%",
                        "%row_field_reward%", "%row_field_status%");
                    minecraft.setScreen(new ChoiceMenu(this, "툴팁 변수", tokens, - 1, i -> t.text = (t.text + tokens.get(i)).substring(0,
                        Math.min(512, t.text.length() + tokens.get(i).length()))));
                }
            });
        }
        btn("적용 대상: " + new String[] {
            "선택 요소", "현재 페이지", "전체 GUI"
        }
        [scope], x, y + 190, w, () -> change(() -> scope = (scope + 1) % 3));
        field("프리셋 이름", preset, x, y + 224, half, 32);
        btn("저장", x + half + 4, y + 222, q, this::savePreset);
        btn("불러오기", x + half + q + 8, y + 222, q, this::loadPreset);
        btn("취소", x, y + 244, half, this::onClose);
        btn("디자인 적용", x + half + 4, y + 244, half, this::applyDesign);
    }

    @Override
    protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
        renderBackground(g);
        int x = px() + 8, y = py(), w = pw() - 16;
        panel(g, px(), y, pw(), 268);
        g.drawCenteredString(font, "공용 디자인 관리", width / 2, y + 6, 0xffe2edf8);
        // Read draft fields for immediate preview; invalid partial input retains last valid values.
        String old = status;
        collect();
        status = old;
        if (tab == 0) {
            int ww = Math.min(120, w - 98);
            var s = current();
            if (s == null)
                SurfaceRenderer.draw(g, draft, x + 4, y + 166, ww, 20, state == 1, state == 2, state == 3);
            else
                DesignRenderer.draw(g, s, x + 4, y + 166, ww, 20);
            g.drawCenteredString(font, "미리보기", x + 4 + ww / 2, y + 172, 0xffffffff);
        } else {
            var t = draft.tooltipDesign;
            DesignRenderer.box(g, x + 4, y + 165, Math.min(120, w), 21, t.radius, t.opacity, t.stroke, t.shadow, t.color,
                t.border, "", t.image);
            g.drawString(font, "툴팁 예시", x + 11, y + 171, 0xff000000 | SurfaceStyle.rgb(t.titleColor, 0xffffff), false);
        }
        for (var v : fields.entrySet()) {
            var f = v.getValue();
            g.drawString(font, font.plainSubstrByWidth(v.getKey(), f.getWidth() + 2), f.getX(), f.getY() - 10, 0xffb5cbdc,
                false);
        }
        if (!status.isBlank())
            g.drawString(font, font.plainSubstrByWidth(status, w - 132), x + 130, y + 175, 0xffffc17d, false);
        renderControls(g, mx, my, dt);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(owner);
    }
}
