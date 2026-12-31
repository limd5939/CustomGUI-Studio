package dev.customgui;

import com.google.gson.*;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

@Mod.EventBusSubscriber(modid = "customgui", value = Dist.CLIENT)
// Core editor/runtime entry; nested Layout and Element classes are also the persisted JSON model.
public class Studio {
    static final Gson G = new GsonBuilder().setPrettyPrinting().create();
    static final Path ROOT = FMLPaths.CONFIGDIR.get().resolve("customgui");

    static class EventStep {
        String kind = "player", value = "";
        int delay = 0;
    }

    static int textArgb(String hex, int alpha) {
        try {
            return (Math.max(0, Math.min(255, alpha)) << 24) | (Integer.parseInt(hex, 16) & 0xffffff);
        } catch (Exception ex) {
            return (alpha << 24) | 0xffffff;
        }
    }

    static void styledText(GuiGraphics g, net.minecraft.client.gui.Font font, Element a, String value, int x, int y, int w,
        int h, boolean button, boolean trade) {
        styledText(g, font, a, value, x, y, w, h, button, trade, a.dynamicGenerated);
    }

    static void styledText(GuiGraphics g, net.minecraft.client.gui.Font font, Element a, String value, int x, int y, int w,
        int h, boolean button, boolean trade, boolean bounded) {
        styledText(g,font,a,value,x,y,w,h,button,trade,bounded,1);
    }

    static void styledText(GuiGraphics g, net.minecraft.client.gui.Font font, Element a, String value, int x, int y, int w,
        int h, boolean button, boolean trade, boolean bounded, double motionOpacity) {
        int alpha = (int)Math.round((a.textOpacity <= 0 ? 0 : Math.max(4, Math.min(255, a.textOpacity * 255 / 100))) * motionOpacity);
        if (alpha < 4) return;
        float sy = Math.max(.1f, Math.min(8f, a.textScale / 100f)), sx = sy * Math.max(.1f, Math.min(4f, a.textScaleX / 100f));
        String align = a.textAlign.equals("auto") ? (button ? "center" : "left") : a.textAlign;
        String vertical = a.textVertical.equals("auto") ? (button && (trade || SurfaceStyle.centerButton(a)) ? "center" : "top") : a.textVertical;
        int pad = Math.max(0, a.textPadding), available = Math.max(1, (int)((w - 2 * pad) / sx));
        var style = net.minecraft.network.chat.Style.EMPTY.withBold(a.textBold).withItalic(a.textItalic).withUnderlined(a.textUnderline).withStrikethrough(a.textStrike);
        if (!a.textFont.equals("default")) {
            var id = ResourceLocation.tryParse(a.textFont);
            if (id != null)
                style = style.withFont(id);
        }
        java.util.List<String> lines = new ArrayList<>();
        for (String line : value.replace("\\n", "\n").split("\\n", - 1)) {
            if (a.textWrap) {
                while (font.width(Component.literal(line).setStyle(style)) > available && !line.isEmpty()) {
                    String part = font.plainSubstrByWidth(line, available);
                    if (part.isEmpty())
                        part = line.substring(0, line.offsetByCodePoints(0, 1));
                    lines.add(part);
                    line = line.substring(part.length());
                }
            }
            lines.add(line);
        }
        float lineH = Math.max(1, font.lineHeight + a.textLineGap);
        if (bounded) {
            int maxLines = Math.max(1, (int) Math.floor((h / sy - 2 * pad / sy - font.lineHeight) / lineH) + 1);
            if (lines.size() > maxLines)
                lines = new ArrayList<>(lines.subList(0, maxLines));
            for (int i = 0; i < lines.size(); i++) {
                String ln = lines.get(i);
                if (font.width(ln) > available)
                    ln = font.plainSubstrByWidth(ln, available);
                int extra = Math.max(0, a.textSpacing);
                while (!ln.isEmpty() && font.width(Component.literal(ln).setStyle(style)) + (ln.codePointCount(0, ln.length()) - 1) * extra > available)
                    ln = ln.substring(0, ln.offsetByCodePoints(ln.length(), - 1));
                lines.set(i, ln);
            }
        }
        float total = (lines.size() - 1) * lineH + font.lineHeight;
        float yy = vertical.equals("center") ? (h / sy - total) / 2 : vertical.equals("bottom") ? h / sy - total - pad / sy : (pad + (button && !trade
            && a.textVertical.equals("auto") ? 5 : 0)) / sy;
        g.pose().pushPose();
        try {
            g.pose().translate(x + w / 2f, y + h / 2f, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(a.textRotation));
            g.pose().translate(-w / 2f, -h / 2f, 0);
            g.pose().scale(sx, sy, 1);
            int lineIndex = 0;
            for (String line : lines) {
                var comp = Component.literal(line).setStyle(style);
                int width = font.width(comp);
                int count = line.codePointCount(0, line.length());
                width += Math.max(0, count - 1) * a.textSpacing;
                float xx = align.equals("center") ? (w / sx - width) / 2 : align.equals("right") ? w / sx - width - pad / sx : pad / sx;
                int fg = textArgb(a.textColor, alpha), edge = textArgb(a.textOutlineColor, alpha);
                int outline = Math.max(0, Math.min(3, a.textOutline));
                if (a.textGlow || a.textEffect.equals("glow")) {
                    int glow = textArgb(a.textEffect.equals("glow") ? a.textOutlineColor : a.textGlowColor, alpha / 4);
                    for (int dx = - 3; dx <= 3; dx++)
                        for (int dy = - 3; dy <= 3; dy++)
                            if (dx * dx + dy * dy <= 9 && (dx != 0 || dy != 0))
                                drawTextRun(g, font, line, style, xx + dx, yy + dy, glow, a.textSpacing, false);
                }
                if (a.textShadow)
                    drawTextRun(g, font, line, style, xx + 1, yy + 1, textArgb(a.textShadowColor, alpha), a.textSpacing,
                        false);
                for (int dx = -outline; dx <= outline; dx++)
                    for (int dy = -outline; dy <= outline; dy++)
                        if (dx != 0 || dy != 0)
                            drawTextRun(g, font, line, style, xx + dx, yy + dy, edge, a.textSpacing, false);
                drawTextRun(g, font, line, style, xx, yy, fg, a.textSpacing, a.textEffect.equals("gradient"), textArgb(a.textGradientEnd,
                    alpha), a.textGradientAngle, lineIndex++, lines.size());
                yy += lineH;
            }
        } finally {
            g.pose().popPose();
        }
    }

    static void drawTextRun(GuiGraphics g, net.minecraft.client.gui.Font font, String line, net.minecraft.network.chat.Style style,
        float x, float y, int color, int spacing, boolean gradient) {
        drawTextRun(g, font, line, style, x, y, color, spacing, gradient, 0xffff96dc, 0, 0, 1);
    }

    static void drawTextRun(GuiGraphics g, net.minecraft.client.gui.Font font, String line, net.minecraft.network.chat.Style style,
        float x, float y, int color, int spacing, boolean gradient, int end, int angle, int row, int rows) {
        if (spacing == 0 && !gradient) {
            g.drawString(font, Component.literal(line).setStyle(style), (int) x, (int) y, color, false);
            return;
        }
        int n = line.codePointCount(0, line.length()), i = 0;
        for (int off = 0; off < line.length();) {
            int cp = line.codePointAt(off);
            String ch = new String(Character.toChars(cp));
            off += Character.charCount(cp);
            var c = Component.literal(ch).setStyle(style);
            int col = color;
            if (gradient) {
                float f = i / (float) Math.max(1, n - 1);
                float cosAngle = (float) Math.cos(Math.toRadians(angle));
                float sn = (float) Math.sin(Math.toRadians(angle));
                float vertical = rows > 1 ? row / (float)(rows - 1) : .5f;
                f = .5f + ((f - .5f) * cosAngle + (vertical - .5f) * sn) / Math.max(1, Math.abs(cosAngle) + Math.abs(sn));
                int r = (int)(((color >> 16) & 255) * (1 - f) + ((end >> 16) & 255) * f), gg = (int)(((color >> 8) & 255) * (1 - f) + ((end >> 8) & 255) * f),
                    b = (int)((color & 255) * (1 - f) + (end & 255) * f);
                col = (color & 0xff000000) | (r << 16) | (gg << 8) | b;
            }
            g.drawString(font, c, (int) x, (int) y, col, false);
            x += font.width(c) + spacing;
            i++;
        }
    }

    static int normAngle(double a) {
        return (int) Math.round(Math.IEEEremainder(a, 360));
    }

    static double[] rotatePoint(double x, double y, double cx, double cy, double angle) {
        double r = Math.toRadians(angle), c = Math.cos(r), s = Math.sin(r);
        return new double[] {
            cx + (x - cx) * c - (y - cy) * s, cy + (x - cx) * s + (y - cy) * c
        };
    }

    static double[] localPoint(Element e, double x, double y, int left, int top, int w, int h) {
        return rotatePoint(x, y, left + w / 2.0, top + h / 2.0, -e.rotation);
    }

    static boolean rotatedHit(Element e, double x, double y, int left, int top, int w, int h) {
        double[] p = localPoint(e, x, y, left, top, w, h);
        return p[0] >= left && p[0] < left + w && p[1] >= top && p[1] < top + h;
    }

    static void rotatePose(GuiGraphics g, double x, double y, double w, double h, int angle) {
        if (angle == 0)
            return;
        g.pose().translate(x + w / 2, y + h / 2, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(angle));
        g.pose().translate(-x - w / 2, -y - h / 2, 0);
    }

    // Persisted element model. Avoid renaming fields without a JSON migration.
    static class Element {
        DesignData.State[] designStates;
        DesignData.Tip tooltipDesign;
        ElementMotion.Settings motion;
        TimelineMotion.Settings timeline;
        ResponsiveLayout.Anchor anchor;
        ArrayList<EventStep> events = new ArrayList<>();
        ArrayList<EventStep> clickEvents = new ArrayList<>();
        VisibilityRules.Settings visibility;
        FormInput.Spec inputControl;
        transient boolean conditionHidden;
        transient Map<String,String> conditionRow;
        transient boolean runtimeHidden = false, runtimeDisabled = false, dynamicTemplateHidden = false, dynamicGenerated = false;
        String dynamicSource = "", dynamicTemplate = "";
        int dynamicColumns = 1, dynamicGap = 6, dynamicPadding = 8, dynamicLimit = 64, dynamicPreviewRows = 24, dynamicRefreshSeconds = 0;
        boolean dynamicClickable = true;
        transient boolean dynamicSelectable = false;
        transient String dynamicContainer = "", dynamicRowId = "";
        String type = "text", value = "Text", command = "", questId = "";
        String inventoryMode = "main";
        int inventoryIndex = 0, inventoryColumns = 9, inventoryGap = 2;
        boolean inventoryCount = true, inventoryTooltip = true, modelFollowMouse = true;
        boolean inventoryHotbarClick = false, inventorySelectedOutline = false, inventoryCompactTip = false;
        boolean modelFollowInside = false;
        int modelOffsetX = 0, modelOffsetY = 0, modelSensitivity = 100;
        int modelYaw = 0, modelPitch = 0, modelScale = 100;
        transient String questTitle = "", questDetail = "", questReward = "", questStatus = "";
        String surfaceStyle = "modern", surfaceColor = "", surfaceBorderColor = "";
        int surfaceRadius = 5, surfaceOpacity = 100;
        boolean slotCentered = false;
        String scrollBackgroundImage = "", scrollTrackImage = "", scrollThumbImage = "";
        String scrollDirection = "vertical", scrollBars = "auto", scrollTrackColor = "20252D", scrollThumbColor = "839DBA";
        int scrollBarRadius = 3, scrollTrackOpacity = 70, scrollThumbOpacity = 100;
        boolean scrollSmooth = false, scrollBackgroundHover = false;
        int scrollContentW = 0, scrollContentH = 0, scrollSpeed = 24, scrollThickness = 6;
        int textScale = 100, textScaleX = 100, textOpacity = 100, textSpacing = 0, textLineGap = 2, textRotation = 0, textPadding = 0;
        String textGradientEnd = "FF96DC";
        int textGradientAngle = 0;
        String textColor = "FFFFFF", textOutlineColor = "000000", textShadowColor = "000000", textFont = "default", textAlign = "auto",
            textVertical = "auto", textEffect = "none";
        boolean textBold = false, textItalic = false, textUnderline = false, textStrike = false, textShadow = true, textWrap = false, textResize = false;
        int textOutline = 0, textOutlineSaved = 1;
        boolean textGlow = false;
        String textGlowColor = "82BAFF";
        String mediaId = UUID.randomUUID().toString(), mediaTarget = "", mediaAction = "none", playingImage = "", pausedImage = "";
        String playingHover = "", pausedHover = "", sliderFill = "", sliderKnob = "";
        String sliderType = "volume", volumeMode = "default";
        String watchMode = "off", watchSave = "default", eventCommand = "";
        int watchRequired = 100, eventDelay = 0;
        boolean eventClose = false;
        boolean allowSeek = true, allowPause = true, allowStop = true, allowRestart = true, allowVolume = true, allowMute = true, seekNotice = false;
        transient Integer seekPreview = null;
        int sliderStep = 1;
        boolean sliderVertical = false, sliderReverse = false, sliderNumber = true;
        int mediaAmount = 10;
        boolean mediaClickSound = false;
        int x = 10, y = 10, w = 80, h = 20, rotation = 0;
        String layerName = "", assetName = "", layerGroup = "", layerGroupName = "";
        boolean mediaAuto = true, mediaLoop = true;
        int mediaSpeed = 100, mediaVolume = 100, mediaQuality = 720, mediaFps = 30;
        boolean mediaMute = false, mediaPreload = false;
        int mediaPriority = 1;
        transient Playback playback;
        boolean editorHidden;
        boolean transparent, locked, buy, sell;
        int tradePage = 0, savedTradePage = 0;
        String tradeIconMode = "auto";
        boolean builtinTrade = false, directTrade = false;
        String quickMode = "split", quickTarget = "", quickCatalogId = "", quickTip = "";
        int shiftBundles = QuickTrade.DEFAULT_SHIFT;
        boolean showStock = false;
        int stockX = 2, stockY = - 10, stockScale = 100;
        String stockColor = "FFFFFF", stockUnlimited = "무제한";
        int itemSize = 16, quantity = 1, maxUnits = 64, page = 1, targetPage = 0, personalLimit = 0, globalLimit = 0;
        String stockId = "";
        long buyPrice = 100, sellPrice = 50;
        String nbt = "", normalImage = "", hoverImage = "", pressedImage = "";
    }

    /** Resolve a custom button to its saved slot, independent of layer order. */
    static Element quickTarget(Layout layout, Element button) {
        if (!"button".equals(button.type) || button.quickTarget == null || button.quickTarget.isBlank()) return null;
        int index=QuickTrade.uniqueIndex(layout.elements,e -> e!=null && "slot".equals(e.type)
            && button.quickTarget.equals(e.mediaId));
        if(index<0)return null;
        Element slot=layout.elements.get(index);
        if(slot.page<0 || slot.dynamicGenerated)return null;
        for(Element marker:layout.elements)
            if(marker!=null && "scroll".equals(marker.type) && DynamicLayout.template(layout,marker,marker.dynamicTemplate).contains(slot))return null;
        return slot;
    }

    static boolean shopTemplate(Layout layout,Element e){
        for(Element marker:layout.elements)
            if(marker!=null&&"scroll".equals(marker.type)&&ShopCatalog.SOURCE.equals(marker.dynamicSource)
                && DynamicLayout.template(layout,marker,marker.dynamicTemplate).contains(e))return true;
        return false;
    }

    static class Folder {
        String id = "", name = "", parent = "";
        int page = 1;
        int emptyPosition = 0;
        boolean folded = false;
        SceneMotion.Spec motion;
    }

    // Persisted layout model; transient runtime state is not stored in JSON.
    static class Layout {
        transient String editRevision = "missing";
        String apiDefaultSource = "";
        Map<String,String> variableDefaults = new LinkedHashMap<>();
        ArrayList<String> variablePersistent=new ArrayList<>();
        String variableStorageId=UUID.randomUUID().toString();
        ArrayList<ShopCatalog.Product> shopProducts = new ArrayList<>();
        ArrayList<QuestCatalog.Quest> quests = new ArrayList<>();
        transient Map<String, BindingData.Sample> bindingSamples = new LinkedHashMap<>();
        transient Map<String, Integer> bindingDemoIndex = new LinkedHashMap<>();
        transient boolean bindingShowTokens = false;
        String dynamicToken = "";
        Map<String, dev.customgui.api.DynamicListApi.Snapshot> dynamicSnapshots = new LinkedHashMap<>();
        transient Map<String, dev.customgui.api.DynamicListApi.Snapshot> appliedDynamicSnapshots = Map.of();
        transient Map<String, String> demoSelections = new HashMap<>();
        Map<Integer, BackgroundStyle> backgrounds = new LinkedHashMap<>();
        ArrayList<Integer> verticalGuides = new ArrayList<>(), horizontalGuides = new ArrayList<>();
        ArrayList<Folder> folders = new ArrayList<>();
        ArrayList<Element> elements = new ArrayList<>();
        int canvasW = 0, canvasH = 0, pages = 1;
        String economy = "default";
        boolean confirmExit = false;
        RuntimeCanvas.Settings runtimeCanvas = new RuntimeCanvas.Settings();
        ResponsiveLayout.Settings responsive=new ResponsiveLayout.Settings();
        NoticeStyle notice = new NoticeStyle();
        ElementMotion.Settings motionPreset;
        SceneMotion.Settings sceneMotion = new SceneMotion.Settings();
    }

    static void dirs() throws IOException {
        ClientWorkspace.prepare();
        Files.createDirectories(ROOT.resolve("fonts")); // instance-wide installed font resource pack
    }

    static String safe(String s) {
        if (!s.matches("[\\p{L}\\p{N}_-]{1,64}"))
            throw new IllegalArgumentException("Use letters, numbers, _ or -");
        return s;
    }

    static Path file(String name) {
        return ClientWorkspace.root().resolve("layouts").resolve(safe(name) + ".json");
    }

    static class BackgroundStyle {
        String mode = "vanilla";
        int opacity = 60;
        String color = "000000";
    }

    static BackgroundStyle background(Layout l, int page) {
        if (l.backgrounds == null)
            return new BackgroundStyle();
        BackgroundStyle b = l.backgrounds.get(page);
        if (b == null)
            b = l.backgrounds.get(0);
        return b == null ? new BackgroundStyle() : b;
    }

    static boolean customBackground(GuiGraphics g, Layout l, int page, int w, int h) {
        return customBackground(g, background(l, page), w, h);
    }

    static boolean customBackground(GuiGraphics g, BackgroundStyle b, int w, int h) {
        if ("none".equals(b.mode))
            return true;
        if (!"dark".equals(b.mode))
            return false;
        int rgb = 0;
        try {
            rgb = Integer.parseInt(b.color, 16) & 0xffffff;
        } catch (Exception ignored) {}
        int alpha = Math.round(Math.max(0, Math.min(100, b.opacity)) * 255f / 100f);
        if (alpha > 0)
            g.fill(0, 0, w, h, (alpha << 24) | rgb);
        return true;
    }

    static Layout load(String name) throws IOException {
        dirs();
        Path p = file(name);
        return Files.exists(p) ? G.fromJson(Files.readString(p), Layout.class) : new Layout();
    }

    static void save(String name, Layout l) throws IOException {
        dirs();
        Path p = file(name);
        String json = G.toJson(l);
        if (Files.exists(p)) {
            if (Files.readString(p).equals(json))
                return;
            Files.copy(p, ClientWorkspace.root().resolve("backups").resolve(name + "-" + System.currentTimeMillis() + ".json"));
        }
        Path t = Files.createTempFile(p.getParent(), "layout", ".tmp");
        Files.writeString(t, json);
        try {
            Files.move(t, p, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(t, p, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent e) {
        var root = Commands.literal("cgui");
        root.then(Commands.literal("folder").executes(c -> {
            try { net.minecraft.Util.getPlatform().openFile(ClientWorkspace.prepare().toFile()); return 1; }
            catch (Exception ex) { c.getSource().sendFailure(Component.literal(ex.getMessage())); return 0; }
        }));
        for (String action : List.of("legacy", "localcopy", "draftcopy"))
            root.then(Commands.literal(action).then(Commands.argument("source", StringArgumentType.word())
                .then(Commands.argument("target", StringArgumentType.word()).executes(c -> {
                    try {
                        var mc = Minecraft.getInstance();
                        if (mc.player == null || !mc.player.hasPermissions(2)) throw new IOException("관리자 권한 필요");
                        String src = safe(StringArgumentType.getString(c, "source"));
                        String target = safe(StringArgumentType.getString(c, "target"));
                        dirs();
                        if (Files.exists(file(target))) throw new IOException("현재 작업 공간에 같은 이름이 있습니다");
                        Path scoped = ClientWorkspace.root();
                        Path source = "legacy".equals(action) ? ROOT : scoped;
                        Path json = source.resolve("draftcopy".equals(action) ? "drafts" : "layouts").resolve(src + ".json");
                        final var connection = mc.getConnection();
                        final var player = mc.player;
                        player.displayClientMessage(Component.literal("GUI 복사 준비 중: " + src),false);
                        Sync.IO.execute(() -> {
                            try {
                                if (!Files.isRegularFile(json) || Files.size(json) > HistoryStore.MAX_BYTES) throw new IOException("원본 GUI 없음 또는 크기 초과");
                                var data = com.google.gson.JsonParser.parseString(Files.readString(json)).getAsJsonObject();
                                data.remove("_cguiDraftRevision");
                                data.remove("_cguiEditRevision");
                                data.remove("dynamicToken");
                                data.remove("dynamicSnapshots");
                                Path payload = Sync.pack(source, src, Set.of(), false, data);
                                var model = G.fromJson(Sync.unpack(scoped, target, payload, false), Layout.class);
                                model.dynamicToken = "";
                                model.dynamicSnapshots = new LinkedHashMap<>();
                                mc.execute(() -> {
                                    if (mc.getConnection() != connection || mc.player != player || !scoped.equals(ClientWorkspace.root())) return;
                                    try {
                                        if (Files.exists(file(target))) throw new IOException("현재 작업 공간에 같은 이름이 있습니다");
                                        save(target, model);
                                        var editor = new Editor(target, model, false);
                                        editor.dirty = true;
                                        editor.status = "로컬 GUI 복사본 · 저장 시 현재 작업 공간에 새로 등록";
                                        mc.setScreen(editor);
                                    } catch (Exception ex) { player.displayClientMessage(Component.literal("GUI 복사 실패: " + ex.getMessage()),false); }
                                });
                            } catch (Exception ex) {
                                mc.execute(() -> { if (mc.getConnection() == connection && mc.player == player)
                                    player.displayClientMessage(Component.literal("GUI 복사 실패: " + ex.getMessage()),false); });
                            }
                        });
                        return 1;
                    } catch (Exception ex) { c.getSource().sendFailure(Component.literal("GUI 복사 실패: " + ex.getMessage())); return 0; }
                }))));
        root.then(Commands.literal("manage").executes(c -> {
            ClientSync.manage();
            return 1;
        }));
        for (String mode : List.of("edit", "open", "export", "import"))
            root.then(Commands.literal(mode).then(Commands.argument("name", StringArgumentType.word()).executes(c -> {
                String n = StringArgumentType.getString(c, "name");
                try {
                    safe(n);
                    if (!mode.equals("open") && !mode.equals("edit") && (Minecraft.getInstance().player == null || !Minecraft.getInstance().player.hasPermissions(2)))
                        throw new IOException("관리자 권한 필요");
                    if (mode.equals("export"))
                        exportZip(n);
                    else if (mode.equals("import"))
                        importZip(n);
                    else if (mode.equals("open")) {
                        ClientSync.open(n);
                    } else {
                        ClientSync.edit(n);
                    }
                    c.getSource().sendSuccess(() -> Component.literal("CustomGUI: OK"), false);
                } catch (Exception ex) {
                    c.getSource().sendFailure(Component.literal("CustomGUI: " + ex.getMessage()));
                }
                return 1;
            })));
        e.getDispatcher().register(root);
    }

    static Path texture(String name) {
        if (!name.matches("[\\p{L}\\p{N}_. -]{1,128}\\.(png|gif|mp4)") || name.contains(".."))
            throw new IllegalArgumentException("미디어 파일 이름 오류");
        return ClientWorkspace.root().resolve("textures").resolve(name);
    }

    static List<String> refs(Element a) {
        ArrayList<String> r = new ArrayList<>();
        if ("image".equals(a.type))
            r.add(a.value);
        if (List.of("button", "slider").contains(a.type))
            for (String f : List.of(a.normalImage, a.hoverImage, a.pressedImage, a.playingImage, a.pausedImage, a.playingHover,
                a.pausedHover, a.sliderFill, a.sliderKnob))
                if (!f.isBlank())
                    r.add(f);
        r.addAll(ScrollSkin.refs(a));
        r.addAll(DesignData.refs(a));
        return r;
    }

    static void validatePng(String name, byte[] data) throws IOException {
        texture(name);
        PngCheck.validate(name, data);
    }

    static byte[] readPng(String name) throws IOException {
        Path p = texture(name);
        if (!Files.isRegularFile(p) || Files.size(p) > 8 * 1024 * 1024)
            throw new IOException("이미지 없음 또는 크기 초과: " + name);
        byte[] b = Files.readAllBytes(p);
        validatePng(name, b);
        return b;
    }

    static boolean validPng(String name) {
        try {
            if (name.endsWith(".mp4"))
                MediaLimits.checkVideo(texture(name));
            else
                readPng(name);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void exportZip(String n) throws IOException {
        dirs();
        if (!Files.exists(file(n)))
            throw new IOException("먼저 GUI를 저장하세요.");
        Layout l = load(n);
        l.dynamicToken = "";
        l.dynamicSnapshots = new LinkedHashMap<>();
        byte[] layoutBytes = G.toJson(l).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (layoutBytes.length > SharedZipArchive.ENTRY_LIMIT)
            throw new IOException("GUI JSON 크기 초과");
        Map<String, byte[]> assets = new LinkedHashMap<>();
        long total = 0;
        for (Element a : l.elements)
            for (String f : refs(a))
                if (!assets.containsKey(f)) {
                    byte[] b = readPng(f);
                    total += b.length;
                    if (total > 30 * 1024 * 1024 || total + layoutBytes.length > SharedZipArchive.TOTAL_LIMIT || assets.size() >= 126)
                        throw new IOException("ZIP 크기 또는 파일 수 초과");
                    assets.put(f, b);
                }
        Path dest = ClientWorkspace.root().resolve("exports").resolve(n + ".zip"), tmp = Files.createTempFile(dest.getParent(), "export",
            ".tmp");
        try {
            try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(tmp), java.nio.charset.StandardCharsets.UTF_8)) {
                z.putNextEntry(new ZipEntry("layout.json"));
                z.write(layoutBytes);
                z.closeEntry();
                for (var a : assets.entrySet()) {
                    z.putNextEntry(new ZipEntry("textures/" + a.getKey()));
                    z.write(a.getValue());
                    z.closeEntry();
                }
            }
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    static void importZip(String n) throws IOException {
        dirs();
        try (InputStream source = Files.newInputStream(ClientWorkspace.root().resolve("imports").resolve(safe(n) + ".zip"))) {
            String target = importSharedZip(n, source, List.of());
            var editor = new Editor(target, load(target), false);
            editor.dirty = true;
            editor.status = "ZIP 복사본 · 저장 시 현재 작업 공간에 새로 등록";
            Minecraft.getInstance().setScreen(editor);
        }
    }

    static String importSharedZip(String n, InputStream source, Collection<String> reserved) throws IOException {
        return importSharedZip(n, SharedZipReview.inspect(source, AddonClient.state()), reserved);
    }

    static String importSharedZip(String n, SharedZipReview review, Collection<String> reserved) throws IOException {
        dirs();
        safe(n);
        String target = SharedLayoutNames.available(n, reserved, candidate -> Files.exists(file(candidate)));
        Layout l = review.layout;
        Map<String, byte[]> assets = review.assets;
        Set<String> needed = review.needed;
        l.shopProducts = new ArrayList<>(ShopCatalog.sanitize(l.shopProducts));
        l.variableDefaults = GuiVariables.sanitize(l.variableDefaults);
        l.variablePersistent=new ArrayList<>(GuiVariables.persistent(l.variablePersistent,l.variableDefaults));
        l.variableStorageId=UUID.randomUUID().toString();
        l.quests = new ArrayList<>(QuestCatalog.sanitize(l.quests));
        if (l.verticalGuides == null) l.verticalGuides = new ArrayList<>();
        if (l.horizontalGuides == null) l.horizontalGuides = new ArrayList<>();
        for (Element a : l.elements) {
            if (!SharedZipReview.safeTradeCommand(a.command))
                a.command = "";
            a.buy = false;
            a.sell = false;
            a.directTrade = false;
            a.quickTarget = "";
            a.quickCatalogId = "";
            a.eventCommand = "";
            a.events = new ArrayList<>();
            a.clickEvents = new ArrayList<>();
            a.eventClose = false;
            a.watchMode = "off";
        }
        Map<String, String> mapping = new HashMap<>();
        List<Path> created = new ArrayList<>();
        try {
            for (String f : needed) {
                byte[] b = assets.get(f);
                String dest = f;
                for (int i = 1; Files.exists(texture(dest)) && (!Files.isRegularFile(texture(dest)) || Files.size(texture(dest)) != b.length || !Arrays.equals(Files.readAllBytes(texture(dest)),
                    b)); i++)
                    dest = f.substring(0, f.length() - 4) + "_" + i + f.substring(f.length() - 4);
                if (!Files.exists(texture(dest))) {
                    Files.write(texture(dest), b, StandardOpenOption.CREATE_NEW);
                    created.add(texture(dest));
                }
                mapping.put(f, dest);
            }
            for (Element a : l.elements) {
                if (a.type.equals("image"))
                    a.value = mapping.get(a.value);
                a.normalImage = mapping.getOrDefault(a.normalImage, a.normalImage);
                a.hoverImage = mapping.getOrDefault(a.hoverImage, a.hoverImage);
                a.pressedImage = mapping.getOrDefault(a.pressedImage, a.pressedImage);
                a.playingImage = mapping.getOrDefault(a.playingImage, a.playingImage);
                a.pausedImage = mapping.getOrDefault(a.pausedImage, a.pausedImage);
                a.playingHover = mapping.getOrDefault(a.playingHover, a.playingHover);
                a.pausedHover = mapping.getOrDefault(a.pausedHover, a.pausedHover);
                a.sliderFill = mapping.getOrDefault(a.sliderFill, a.sliderFill);
                a.sliderKnob = mapping.getOrDefault(a.sliderKnob, a.sliderKnob);
                a.scrollBackgroundImage = mapping.getOrDefault(a.scrollBackgroundImage, a.scrollBackgroundImage);
                a.scrollTrackImage = mapping.getOrDefault(a.scrollTrackImage, a.scrollTrackImage);
                a.scrollThumbImage = mapping.getOrDefault(a.scrollThumbImage, a.scrollThumbImage);
                DesignData.rewrite(a, mapping);
            }
            l.dynamicToken = "";
            l.dynamicSnapshots = new LinkedHashMap<>();
            save(target, l);
        } catch (Exception ex) {
            for (Path p : created)
                Files.deleteIfExists(p);
            throw ex;
        }
        if (Minecraft.getInstance().player != null)
            Minecraft.getInstance().player.displayClientMessage(Component.literal("가져오기 완료: " + target), false);
        return target;
    }

    static class UiPrefs {
        boolean floatingDocking = true;
        boolean selectGroupOnCanvas = false;
        int previewKey = 294;
        int managerKey = 71;
        int size = 80, grid = 8, opacity = 100, volume = 35;
        String background = "grid", sound = "custom";
        int dockWidth = 150, dockSplit = 180;
        boolean propsFold = false, layersFold = false, dockHidden = false;
        int snapDistance = 6;
        boolean animations = true, shadows = true;
        int animationMs = 100;
        boolean smartSnap = true, dragGhost = true, rulers = true, customGuides = true;
        boolean guides = true, artboard = true, tips = true, thumbnails = true;
    }

    static UiPrefs prefs = readPrefs();

    static UiPrefs readPrefs() {
        try {
            UiPrefs v = G.fromJson(Files.readString(ROOT.resolve("editor-ui.json")), UiPrefs.class);
            if (v != null) {
                v.size = Math.max(60, Math.min(120, v.size));
                v.grid = Math.max(4, Math.min(32, v.grid));
                v.opacity = Math.max(30, Math.min(100, v.opacity));
                v.volume = Math.max(0, Math.min(100, v.volume));
                return v;
            }
        } catch (Exception ignored) {}
        return new UiPrefs();
    }

    static void savePrefs() {
        try {
            dirs();
            Files.writeString(ROOT.resolve("editor-ui.json"), G.toJson(prefs));
        } catch (IOException ignored) {}
    }

    static void icon(GuiGraphics g, String n, int x, int y, int size) {
        if (EditorIcons.draw(g,n,x,y,size)) return;
        int source = "quest".equals(n) ? 96 : 32;
        g.blit(new ResourceLocation("customgui", "textures/gui/" + n + ".png"), x, y, size, size, 0f, 0f, source, source,
            source, source);
    }

    static String toolIcon(String s) {
        return switch (s) {
            case "▧ 이미지" -> "image";
            case "T 텍스트" -> "text";
            case "▣ 버튼" -> "button";
            case "상점" -> "slot";
            case "퀘스트" -> "quest";
            case "애드온" -> "addon";
            case "삭제" -> "delete";
            case "레이어 관리" -> "layers";
            case "요소 설정" -> "settings";
            case "임시 복구" -> "recover";
            default -> "";
        };
    }

    static abstract class ScaledScreen extends Screen {
        ScaledScreen(Component title) {
            super(title);
        }

        @Override
        public void tick() {
            super.tick();
            AddonClient.poll();
        }

        boolean scaleUi() {
            return true;
        }

        float uiFactor = 1f;
        private PopupChoiceMenu choiceMenu;

        void openChoices(List<String> labels,int selected,int x,int y,int w,int h,java.util.function.IntConsumer chosen) {
            if(labels==null||labels.isEmpty())return;
            choiceMenu=new PopupChoiceMenu(labels,selected,x,y,w,h,width,height,font,chosen);
        }
        private void chooseChoice(int index){
            var menu=choiceMenu;choiceMenu=null;
            if(index>=0&&menu!=null)menu.choose(index);
        }
        @Override public boolean keyPressed(int key,int scan,int mods){
            if(choiceMenu!=null){
                int i=choiceMenu.key(key);
                if(i>=0||i==-2)chooseChoice(i);
                return true;
            }
            return super.keyPressed(key,scan,mods);
        }
        @Override public boolean charTyped(char c,int mods){
            return choiceMenu!=null||super.charTyped(c,mods);
        }

        void setupUi() {
            choiceMenu=null;
            int w = minecraft.getWindow().getGuiScaledWidth(), h = minecraft.getWindow().getGuiScaledHeight();
            uiFactor = scaleUi() ? Math.min(prefs.size / 100f, Math.min(w / 320f, h / 260f)) : 1f;
            width = (int) Math.ceil(w / uiFactor);
            height = (int) Math.ceil(h / uiFactor);
        }

        @Override
        public void render(GuiGraphics g, int x, int y, float d) {
            g.pose().pushPose();
            try {
                g.pose().scale(uiFactor, uiFactor, 1);
                int mx=(int)(x/uiFactor),my=(int)(y/uiFactor);
                renderUi(g,choiceMenu==null?mx:-10000,choiceMenu==null?my:-10000,d);
                if(choiceMenu!=null){
                    g.flush();g.pose().pushPose();
                    try{g.pose().translate(0,0,300);choiceMenu.draw(g,font,mx,my);g.flush();}
                    finally{g.pose().popPose();}
                }
            } finally {
                g.pose().popPose();
            }
        }

        // GuiGraphics in 1.20.1 expects untransformed GUI coordinates for scissor.
        void scaledScissor(GuiGraphics g, int x1, int y1, int x2, int y2) {
            var matrix = g.pose().last().pose();
            var a = matrix.transformPosition(new org.joml.Vector3f(x1, y1, 0));
            var b = matrix.transformPosition(new org.joml.Vector3f(x2, y2, 0));
            int left = (int) Math.floor(Math.min(a.x(), b.x())), top = (int) Math.floor(Math.min(a.y(), b.y()));
            int right = (int) Math.ceil(Math.max(a.x(), b.x())), bottom = (int) Math.ceil(Math.max(a.y(), b.y()));
            g.flush();
            g.enableScissor(left, top, right, bottom);
        }

        protected abstract void renderUi(GuiGraphics g, int x, int y, float d);

        void renderControls(GuiGraphics g, int x, int y, float d) {
            super.render(g, x, y, d);
        }

        void moveWidgets(int dx, int dy) {
            if (dx == 0 && dy == 0)
                return;
            for (var child : children())
                if (child instanceof net.minecraft.client.gui.components.AbstractWidget widget) {
                    widget.setX(widget.getX() + dx);
                    widget.setY(widget.getY() + dy);
                }
        }

        @Override
        public boolean mouseClicked(double x, double y, int b) {
            if(choiceMenu!=null){
                int i=b==0?choiceMenu.hit(x/uiFactor,y/uiFactor):-1;
                chooseChoice(i);return true;
            }
            return clickUi(x / uiFactor, y / uiFactor, b);
        }

        boolean clickUi(double x, double y, int b) {
            return super.mouseClicked(x, y, b);
        }

        @Override
        public boolean mouseReleased(double x, double y, int b) {
            return choiceMenu!=null||releaseUi(x / uiFactor, y / uiFactor, b);
        }

        boolean releaseUi(double x, double y, int b) {
            return super.mouseReleased(x, y, b);
        }

        @Override
        public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
            return choiceMenu!=null||dragUi(x / uiFactor, y / uiFactor, b, dx / uiFactor, dy / uiFactor);
        }

        boolean dragUi(double x, double y, int b, double dx, double dy) {
            return super.mouseDragged(x, y, b, dx, dy);
        }

        @Override
        public boolean mouseScrolled(double x, double y, double d) {
            if(choiceMenu!=null){choiceMenu.scroll(d);return true;}
            return scrollUi(x / uiFactor, y / uiFactor, d);
        }

        boolean scrollUi(double x, double y, double d) {
            return super.mouseScrolled(x, y, d);
        }
    }

    static class FloatPosition {
        final String key;
        int x = - 1, y = - 1, scalePercent = 100, dockSide = 0, dockOrder = 0;
        boolean pinned = false, collapsed = false;
        double dx, dy;
        boolean moving;

        FloatPosition(String key) {
            this.key = key;
            try {
                String[] a = Files.readString(ROOT.resolve(key + "-window.txt")).trim().split(" ");
                x = Integer.parseInt(a[0]);
                y = Integer.parseInt(a[1]);
                pinned = Boolean.parseBoolean(a[2]);
                if (a.length > 3)
                    collapsed = Boolean.parseBoolean(a[3]);
                if (a.length > 4)
                    scalePercent = DockGeometry.percent(Integer.parseInt(a[4]));
                if (a.length > 5)
                    dockSide = DockGeometry.side(Integer.parseInt(a[5]));
                if (a.length > 6)
                    dockOrder = Math.max(0, Math.min(1000000, Integer.parseInt(a[6])));
            } catch (Exception ignored) {}
        }

        void clamp(int w, int h, int ww, int hh) {
            double z = DockGeometry.scale(scalePercent, w, h, ww, hh);
            int vw = DockGeometry.scaled(ww, z), vh = DockGeometry.scaled(collapsed ? 20 : hh, z);
            x = DockGeometry.clampX(x < 0 ? w - vw - 8 : x, w, vw);
            y = DockGeometry.clampY(y < 0 ? (h - vh) / 2 : y, h, vh);
        }

        void save() {
            try {
                Files.createDirectories(ROOT);
                Files.writeString(ROOT.resolve(key + "-window.txt"), x + " " + y + " " + pinned + " " + collapsed + " " + scalePercent + " " + dockSide + " " + dockOrder);
            } catch (IOException ignored) {}
        }

        void start(double mx, double my) {
            if (!pinned) {
                moving = true;
                dx = mx - x;
                dy = my - y;
            }
        }

        void move(double mx, double my, int w, int h, int ww, int hh) {
            x = (int)(mx - dx);
            y = (int)(my - dy);
            x = Math.max(0, x);
            y = Math.max(0, y);
            clamp(w, h, ww, hh);
        }
    }

    static void floatingHeader(GuiGraphics g, net.minecraft.client.gui.Font font, String title, FloatPosition f, int w) {
        g.fill(f.x, f.y, f.x + w, f.y + 20, 0xff414955);
        if (f.dockSide != 0) {
            g.fill(f.x, f.y, f.x + w, f.y + 2, 0xff78a9f5);
            title = (f.dockSide == 1 ? "‹ " : "› ") + title;
        }
        g.drawString(font, font.plainSubstrByWidth(title, w - 75), f.x + 8, f.y + 6, 0xffeeeeee);
        g.drawString(font, f.pinned ? "◆" : "◇", f.x + w - 58, f.y + 6, 0xff9dc9ed);
        g.drawString(font, f.collapsed ? "+" : "-", f.x + w - 38, f.y + 6, 0xffffffff);
        g.drawString(font, "×", f.x + w - 18, f.y + 6, 0xffffffff);
    }

    static class ChoiceMenu extends ScaledScreen {
        final Screen parent;
        final List<String> labels;
        int selected;
        final java.util.function.IntConsumer choose;
        String query = "";
        int offset;
        EditBox search;

        ChoiceMenu(Screen parent, String title, List<String> labels, int selected, java.util.function.IntConsumer choose) {
            super(Component.literal(title));
            this.parent = parent;
            this.labels = labels;
            this.selected = selected;
            this.choose = choose;
        }

        int wide() {
            return Math.min(420, width - 16);
        }

        int left() {
            return (width - wide()) / 2;
        }

        int columns() {
            return wide() >= 360 ? 2 : 1;
        }

        int rows() {
            return Math.max(1, Math.min(8, Math.min((height - 78) / 22, (labels.size() + columns() - 1) / columns())));
        }

        int tall() {
            return 78 + rows() * 22;
        }

        int base() {
            return (height - tall()) / 2;
        }

        int top() {
            return base() + 42;
        }

        int cell() {
            return wide() / columns();
        }

        List<Integer> visible() {
            var out = new ArrayList<Integer>();
            for (int i = 0; i < labels.size(); i++)
                if (labels.get(i).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))
                    out.add(i);
            return out;
        }

        protected void init() {
            setupUi();
            search = new StudioField(font, left(), base() + 20, wide(), 18, Component.literal("검색"));
            search.setValue(query);
            search.setResponder(v -> {
                query = v;
                offset = 0;
            });
            addRenderableWidget(search);
            int inset = this instanceof FontWindow ? 9 : 0;
            addRenderableWidget(new StudioButton("취소", left() + inset, base() + tall() - 25, wide() - 2 * inset, 20, this::onClose));
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            renderBackground(g);
            panel(g, left() - 4, base() + 4, wide() + 8, tall() - 6);
            g.drawCenteredString(font, title, width / 2, base() + 8, 0xffffffff);
            var list = visible();
            offset = Math.max(0, Math.min(offset, Math.max(0, list.size() - rows() * columns())));
            for (int j = 0; j < rows() * columns() && offset + j < list.size(); j++) {
                int i = list.get(offset + j), yy = top() + j / columns() * 22, xx = left() + j % columns() * cell();
                g.fill(xx, yy, xx + cell() - 3, yy + 20, i == selected ? 0xff365e85 : x >= xx && x < xx + cell() - 3 && y >= yy && y < yy + 20 ? 0xff41678b : 0xff343941);
                g.drawString(font, font.plainSubstrByWidth((i == selected ? "✓ " : "  ") + labels.get(i), cell() - 10),
                    xx + 4, yy + 6, 0xffffffff);
            }
            renderControls(g, x, y, d);
        }

        boolean clickUi(double x, double y, int b) {
            if (b == 0 && x >= left() && x < left() + wide() && y >= top() && y < top() + rows() * 22) {
                var list = visible();
                int i = offset + (int)(y - top()) / 22 * columns() + Math.min(columns() - 1, (int)(x - left()) / cell());
                if (i < list.size()) {
                    choose.accept(list.get(i));
                    minecraft.setScreen(parent);
                }
                return true;
            }
            return super.clickUi(x, y, b);
        }

        boolean scrollUi(double x, double y, double d) {
            offset = Math.max(0, Math.min(offset + (d < 0 ? columns() : -columns()), Math.max(0, visible().size() - rows() * columns())));
            return true;
        }

        public void onClose() {
            minecraft.setScreen(parent);
        }
    }

    static List<String> fontIds(Minecraft mc) {
        List<String> ids = new ArrayList<>(List.of("default"));
        for (ResourceLocation id : mc.getResourceManager().listResources("font", r -> r.getPath().endsWith(".json")).keySet()) {
            String path = id.getPath();
            String name = id.getNamespace() + ":" + path.substring(5, path.length() - 5);
            if (!ids.contains(name) && !name.startsWith("minecraft:include/") && !name.equals("minecraft:alt") && !name.equals("minecraft:illageralt")
                && !name.equals("minecraft:default"))
                ids.add(name);
        }
        ids.subList(1, ids.size()).sort(String::compareTo);
        return ids;
    }

    static class FontWindow extends ChoiceMenu implements FloatingWorkspace.Window {
        private record FontRow(String name, String searchKey, Component sample) {}

        private final List<FontRow> fontRows = new ArrayList<>();
        private List<Integer> visibleRows = List.of();
        private String lastQuery = null;
        private int cachedNamesRevision = - 1;
        String status = "";
        boolean refreshing = false;
        final Editor owner;
        final FloatPosition floating = new FloatPosition("font");

        FontWindow(Editor owner, List<String> labels, int selected, java.util.function.IntConsumer choose) {
            super(owner, "리소스팩 폰트", labels, selected, choose);
            this.owner = owner;
        }

        public FloatPosition position() {
            return floating;
        }

        public int windowWidth() {
            return wide() + 8;
        }

        public int windowHeight() {
            return tall();
        }

        @Override
        int left() {
            return floating.x + 4;
        }

        @Override
        int base() {
            return floating.y;
        }

        @Override
        int wide() {
            return Math.min(340, width - 16);
        }

        @Override
        int columns() {
            return 1;
        }

        @Override
        int top() {
            return base() + 66;
        }

        @Override
        int rows() {
            return Math.max(1, Math.min(8, Math.min((height - 130) / 22, labels.size())));
        }

        @Override
        int tall() {
            return 112 + rows() * 22;
        }

        @Override
        protected void init() {
            setupUi();
            floating.clamp(width, height, wide() + 8, tall());
            if (!floating.collapsed) {
                super.init();
                int w = wide();
                addRenderableWidget(new StudioButton("폴더 열기", left(), base() + 40, w / 2 - 2, 20, () -> {
                    try {
                        FontLibrary.open();
                        status = "TTF 파일을 넣어 주세요.";
                    } catch (Exception ex) {
                        status = "폴더 열기 실패";
                    }
                }));
                addRenderableWidget(new StudioButton("새로고침", left() + w / 2, base() + 40, w - w / 2, 20, this::refreshFonts));
            }
        }

        private void invalidateRows() {
            fontRows.clear();
            lastQuery = null;
            cachedNamesRevision = - 1;
        }

        @Override
        List<Integer> visible() {
            int revision = FontLibrary.namesRevision();
            if (fontRows.size() != labels.size() || cachedNamesRevision != revision) {
                fontRows.clear();
                lastQuery = null;
                cachedNamesRevision = revision;
                for (String name : labels) {
                    String display = FontLibrary.displayName(name);
                    var style = net.minecraft.network.chat.Style.EMPTY;
                    var id = ResourceLocation.tryParse(name);
                    if (id != null && !name.equals("default"))
                        style = style.withFont(id);
                    fontRows.add(new FontRow(display, (name + " " + display).toLowerCase(Locale.ROOT), Component.literal("Aa 가나다").setStyle(style)));
                }
            }
            if (!Objects.equals(lastQuery, query)) {
                lastQuery = query;
                String q = query.toLowerCase(Locale.ROOT);
                var out = new ArrayList<Integer>();
                for (int i = 0; i < fontRows.size(); i++)
                    if (fontRows.get(i).searchKey().contains(q))
                        out.add(i);
                visibleRows = out;
            }
            return visibleRows;
        }

        void refreshFonts() {
            if (refreshing)
                return;
            refreshing = true;
            status = "폰트 등록 중...";
            try {
                FontLibrary.refresh(minecraft).whenComplete((v, ex) -> minecraft.execute(() -> {
                    refreshing = false;
                    if (ex != null) {
                        status = "폰트 재로드 실패";
                        return;
                    }
                    labels.clear();
                    labels.addAll(fontIds(minecraft));
                    invalidateRows();
                    selected = owner.selected == null ? - 1 : labels.indexOf(owner.selected.textFont);
                    status = "폰트 목록 갱신 완료";
                    if (owner.windows.contains(this))
                        rebuildWidgets();
                }));
            } catch (Exception ex) {
                refreshing = false;
                status = "폰트 등록 실패: " + ex.getClass().getSimpleName();
            }
        }

        @Override
        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            selected = owner.selected == null ? - 1 : labels.indexOf(owner.selected.textFont);
            g.pose().pushPose();
            try {
                panel(g, floating.x, floating.y, wide() + 8, floating.collapsed ? 20 : tall());
                floatingHeader(g, font, "폰트 라이브러리", floating, wide() + 8);
                if (floating.collapsed)
                    return;
                var list = visible();
                offset = Math.max(0, Math.min(offset, Math.max(0, list.size() - rows())));
                for (int j = 0; j < rows() && offset + j < list.size(); j++) {
                    int i = list.get(offset + j), yy = top() + j * 22, xx = left();
                    g.fill(xx, yy, xx + wide(), yy + 20, i == selected ? 0xff365e85 : 0xff343941);
                    var row = fontRows.get(i);
                    g.drawString(font, font.plainSubstrByWidth((i == selected ? "✓ " : "  ") + row.name(), wide() / 2 - 8),
                        xx + 4, yy + 6, 0xffffffff);
                    if (!owner.windows.geometryGesture())
                        g.drawString(font, row.sample(), xx + wide() / 2, yy + 6, 0xffeeeeee);
                }
                g.drawString(font, font.plainSubstrByWidth(status, wide() - 8), left() + 4, base() + tall() - 38, 0xffb8c5d4);
                renderControls(g, x, y, d);
                g.flush();
            } finally {
                g.pose().popPose();
            }
        }

        @Override
        boolean clickUi(double x, double y, int b) {
            int w = wide() + 8;
            if (b == 0 && x >= floating.x && x < floating.x + w && y >= base() && y < base() + 20) {
                if (x >= floating.x + w - 20)
                    onClose();
                else if (x >= floating.x + w - 40) {
                    floating.collapsed = !floating.collapsed;
                    floating.save();
                    rebuildWidgets();
                } else if (x >= floating.x + w - 60) {
                    floating.pinned = !floating.pinned;
                    floating.save();
                } else
                    floating.start(x, y);
                return true;
            }
            if (floating.collapsed)
                return true;
            if (b == 0 && x >= left() && x < left() + wide() && y >= top() && y < top() + rows() * 22) {
                var list = visible();
                int j = offset + (int)(y - top()) / 22;
                if (j < list.size() && owner.selected != null && !owner.selected.locked && List.of("text", "button").contains(owner.selected.type)) {
                    selected = list.get(j);
                    String id = labels.get(selected);
                    if (!id.equals(owner.selected.textFont)) {
                        owner.apply();
                        owner.liveChange(() -> owner.selected.textFont = id);
                        owner.refreshEditorWidgets();
                    }
                }
                return true;
            }
            return super.clickUi(x, y, b);
        }

        @Override
        boolean dragUi(double x, double y, int b, double dx, double dy) {
            if (b == 0 && floating.moving) {
                int ox = floating.x, oy = floating.y;
                floating.move(x, y, width, height, wide() + 8, tall());
                moveWidgets(floating.x - ox, floating.y - oy);
                return true;
            }
            return super.dragUi(x, y, b, dx, dy);
        }

        @Override
        boolean releaseUi(double x, double y, int b) {
            if (floating.moving) {
                floating.moving = false;
                floating.save();
                return true;
            }
            return super.releaseUi(x, y, b);
        }

        @Override
        public void onClose() {
            owner.windows.close(this);
        }
    }

    static class ElementMenu extends ScaledScreen {
        final Editor owner;
        String query = "";
        int offset;
        final Set<String> closed = new HashSet<>();
        final String[][] items = {
            {
                "기본 요소", "텍스트", "text"
            }, {
                "기본 요소", "이미지 (PNG)", "png"
            }, {
                "기본 요소", "버튼", "button"
            }, {
                "미디어", "GIF 애니메이션", "gif"
            }, {
                "미디어", "MP4 영상", "mp4"
            }, {
                "컨트롤", "스크롤 컨테이너", "scroll"
            }, {
                "컨트롤", "슬라이더 / 음량", "volume"
            }, {
                "컨트롤", "슬라이더 / 구간 이동", "seek"
            }, {
                "컨트롤", "슬라이더 / 진행률", "progress"
            }, {
                "컨트롤", "영상 재생 / 일시정지 버튼", "toggle"
            }, {
                "컨트롤", "음소거 버튼", "mute_toggle"
            }, {
                "사용자 입력", "텍스트 입력", "input_text"
            }, {
                "사용자 입력", "체크박스", "input_check"
            }, {
                "사용자 입력", "선택 목록", "input_select"
            }, {
                "사용자 입력", "숫자 입력", "input_number"
            }, {
                "사용자 입력", "라디오 버튼", "input_radio"
            }, {
                "기본 아이템", "아이템 표시", "slot"
            }, {
                "플레이어", "내 인벤토리", "inventory"
            }, {
                "플레이어", "플레이어 3D 모델", "player_model"
            }, {
                "상점", "상품 슬롯", "shop_slot"
            }, {
                "퀘스트", "퀘스트 슬롯", "quest_slot"
            }
        };

        ElementMenu(Editor e) {
            super(Component.literal("요소 추가"));
            owner = e;
        }

        int wide() {
            return Math.min(300, width - 20);
        }

        int left() {
            return (width - wide()) / 2;
        }

        int count() {
            return Math.max(1, (height - 86) / 23);
        }

        List<String[]> rows() {
            List<String[]> out = new ArrayList<>();
            String last = "";
            for (String[] a : items) {
                if (a[2].equals("quest_slot") && (!AddonClient.state().contains(QuestCatalog.SOURCE) || owner.tradeRoot != null))
                    continue;
                if (a[2].equals("shop_slot") && (!owner.shopEnabled() || owner.tradeRoot != null))
                    continue;
                if (owner.tradeRoot != null && (a[2].equals("scroll") || a[2].startsWith("input_") || PlayerElements.is(a[2])))
                    continue;
                if (!a[1].toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)) && !a[0].contains(query))
                    continue;
                if (!last.equals(a[0])) {
                    last = a[0];
                    out.add(new String[] {
                        last, last, ""
                    });
                }
                if (!closed.contains(last) || !query.isBlank())
                    out.add(a);
            }
            return out;
        }

        protected void init() {
            setupUi();
            EditBox f = new StudioField(font, left(), 27, wide(), 20, Component.literal("요소 검색"));
            f.setValue(query);
            f.setResponder(v -> {
                query = v;
                offset = 0;
            });
            addRenderableWidget(f);
            addRenderableWidget(new StudioButton("취소", left(), height - 29, wide(), 20, this::onClose));
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            renderBackground(g);
            panel(g, left() - 5, 5, wide() + 10, height - 10);
            g.drawCenteredString(font, "요소 추가 / 검색", width / 2, 13, 0xffffffff);
            var rows = rows();
            offset = Math.max(0, Math.min(offset, Math.max(0, rows.size() - count())));
            for (int i = 0; i < count() && i + offset < rows.size(); i++) {
                String[] a = rows.get(i + offset);
                int yy = 52 + i * 23;
                boolean header = a[2].isEmpty();
                g.fill(left(), yy, left() + wide(), yy + 20, header ? 0xff414955 : x >= left() && x < left() + wide() && y >= yy && y < yy + 20 ? 0xff405d78 : 0xff20252d);
                if (header)
                    g.drawString(font, (closed.contains(a[0]) ? "▸ " : "▾ ") + a[1], left() + 6, yy + 6, 0xffe4e8ef, false);
                else {
                    String ic = switch (a[2]) {
                        case "text", "input_text", "input_number" -> "text";
                        case "input_check", "input_select", "input_radio" -> "button";
                        case "slot", "shop_slot", "inventory" -> "slot";
                        case "quest_slot" -> "quest";
                        case "png", "gif", "mp4" -> "image";
                        case "button", "toggle", "mute_toggle" -> "button";
                        default -> "settings";
                    };
                    icon(g, ic, left() + 7, yy + 2, 16);
                    g.drawString(font, a[1], left() + 30, yy + 6, 0xffe4e8ef, false);
                }
            }
            renderControls(g, x, y, d);
        }

        boolean clickUi(double x, double y, int b) {
            if (b == 0 && x >= left() && x < left() + wide() && y >= 52 && y < 52 + count() * 23) {
                var rows = rows();
                int i = offset + (int)(y - 52) / 23;
                if (i < rows.size()) {
                    String[] a = rows.get(i);
                    if (a[2].isEmpty()) {
                        if (!closed.remove(a[0]))
                            closed.add(a[0]);
                    } else
                        add(a[2]);
                }
                return true;
            }
            return super.clickUi(x, y, b);
        }

        boolean scrollUi(double x, double y, double d) {
            offset = Math.max(0, Math.min(offset + (d < 0 ? 1 : - 1), Math.max(0, rows().size() - count())));
            return true;
        }

        void add(String type) {
            if(type.startsWith("input_") && (owner.tradeRoot!=null||owner.l.elements.size()>=500||GuiVariables.sanitize(owner.l.variableDefaults).size()>=GuiVariables.MAX)){owner.status="GUI 변수 한도 확인";minecraft.setScreen(owner);return;}
            if (type.equals("quest_slot")) {
                AddonTools.addQuestSlot(owner);
                return;
            }
            if (type.equals("shop_slot")) {
                if (owner.shopEnabled())
                    AddonTools.addProduct(owner);
                return;
            }
            if (type.equals("scroll")) {
                owner.addScroll();
                minecraft.setScreen(owner);
                return;
            }
            if (List.of("png", "gif", "mp4").contains(type)) {
                Picker p = new Picker(owner);
                p.filter = type.equals("png") ? 1 : type.equals("gif") ? 2 : 3;
                minecraft.setScreen(p);
                return;
            }
            owner.apply();
            owner.checkpoint();
            Element e = new Element();
            e.page = owner.currentPage;
            if(type.startsWith("input_")) {
                e.type="button"; e.inputControl=new FormInput.Spec(); e.inputControl.type=type.substring(6);e.inputControl.inline=true;
                var defaults=GuiVariables.sanitize(owner.l.variableDefaults);
                e.inputControl.key=GuiVariables.nextKey(defaults);
                defaults.put(e.inputControl.key,switch(e.inputControl.type){case "check"->"false";case "select","radio"->"항목 1";case "number"->"0";default->"";});
                owner.l.variableDefaults=defaults;
                e.value=FormInput.LABELS.get(FormInput.TYPES.indexOf(e.inputControl.type)); e.layerName=e.value; e.w=140;e.h=24;SurfaceStyle.newElement(e);
            } else if (List.of("volume", "seek", "progress").contains(type)) {
                e.type = "slider";
                e.sliderType = type;
                e.layerName = "슬라이더";
                e.value = "";
                e.w = 120;
                e.h = 12;
            } else if (List.of("toggle", "mute_toggle").contains(type)) {
                e.type = "button";
                e.mediaAction = type;
                e.value = type.equals("toggle") ? "재생 / 일시정지" : "음소거";
            } else {
                e.type = type;
                e.value = type.equals("slot") ? "minecraft:diamond" : type;
                SurfaceStyle.newElement(e);
                if (PlayerElements.is(e))
                    PlayerElements.defaults(e);
            }
            owner.l.elements.add(e);
            owner.select(e);
            minecraft.setScreen(owner);
        }

        public void onClose() {
            minecraft.setScreen(owner);
        }
    }

    static class UiSettings extends ScaledScreen {
        final Editor owner;
        int tab = 0;

        UiSettings(Editor e) {
            super(Component.literal("UI 환경 설정"));
            owner = e;
        }

        int pw() {
            return Math.min(340, width - 16);
        }

        int ph() {
            return 240;
        }

        int px() {
            return (width - pw()) / 2;
        }

        int py() {
            return Math.max(4, (height - ph()) / 2);
        }

        void btn(String t, int x, int y, int w, Runnable r) {
            addRenderableWidget(new StudioButton(t, x, y, w, 20, () -> {
                r.run();
                savePrefs();
                rebuildWidgets();
            }));
        }

        String state(boolean v) {
            return v ? "ON" : "OFF";
        }

        protected void init() {
            setupUi();
            int x = px() + 10, y = py() + 52, w = pw() - 20, h = (w - 6) / 2;
            String[] tabs = {
                "화면", "가이드", "조작 / 기타", "효과"
            };
            for (int i = 0; i < 4; i++) {
                final int t = i;
                btn((tab == i ? "• " : "") + tabs[i], x + i * (w / 4), py() + 25, w / 4 - 3, () -> tab = t);
            }
            if (tab == 0) {
                btn("UI 크기 -", x, y + 20, h, () -> prefs.size = Math.max(60, prefs.size - 5));
                btn("UI 크기 +", x + h + 6, y + 20, h, () -> prefs.size = Math.min(120, prefs.size + 5));
                btn("배경: " + prefs.background, x, y + 46, w, () -> prefs.background = switch (prefs.background) {
                    case "grid" -> "solid";
                    case "solid" -> "checker";
                    case "checker" -> "game";
                    default -> "grid";
                });
                btn("그리드: " + prefs.grid, x, y + 72, h, () -> prefs.grid = prefs.grid >= 32 ? 4 : prefs.grid * 2);
                btn("외곽선: " + state(prefs.artboard), x + h + 6, y + 72, h, () -> prefs.artboard = !prefs.artboard);
                btn("썸네일: " + state(prefs.thumbnails), x, y + 98, w, () -> prefs.thumbnails = !prefs.thumbnails);
            } else if (tab == 1) {
                btn("눈금자: " + state(prefs.rulers), x, y + 20, h, () -> prefs.rulers = !prefs.rulers);
                btn("사용자 가이드: " + state(prefs.customGuides), x + h + 6, y + 20, h, () -> prefs.customGuides = !prefs.customGuides);
                btn("중앙 가이드: " + state(prefs.guides), x, y + 46, h, () -> prefs.guides = !prefs.guides);
                btn("스마트 스냅: " + state(prefs.smartSnap), x + h + 6, y + 46, h, () -> prefs.smartSnap = !prefs.smartSnap);
                btn("감지 거리: " + prefs.snapDistance + " px", x, y + 72, h, () -> prefs.snapDistance = prefs.snapDistance >= 12 ? 2 : prefs.snapDistance + 2);
                btn("드래그 잔상: " + state(prefs.dragGhost), x + h + 6, y + 72, h, () -> prefs.dragGhost = !prefs.dragGhost);
            } else if (tab == 2) {
                btn("사운드: " + prefs.sound, x, y + 20, w, () -> prefs.sound = switch (prefs.sound) {
                    case "custom" -> "silent";
                    case "silent" -> "vanilla";
                    default -> "custom";
                });
                btn("볼륨 -", x, y + 46, h, () -> prefs.volume = Math.max(0, prefs.volume - 5));
                btn("볼륨 +", x + h + 6, y + 46, h, () -> prefs.volume = Math.min(100, prefs.volume + 5));
                btn("미리보기: F" + (prefs.previewKey - 289), x, y + 72, h, () -> prefs.previewKey = prefs.previewKey == 301 ? 291 : prefs.previewKey + 1);
                btn("관리자: " + (prefs.managerKey == 0 ? "OFF" : (char) prefs.managerKey), x + h + 6, y + 72, h, () -> prefs.managerKey = switch (prefs.managerKey) {
                    case 71 -> 72;
                    case 72 -> 74;
                    case 74 -> 0;
                    default -> 71;
                });
                btn("사전다운: " + state(PreloadClient.allowed()), x, y + 98, w, () -> PreloadClient.setAllowed(!PreloadClient.allowed()));
            } else {
                btn("호버 애니메이션: " + state(prefs.animations), x, y + 20, w, () -> prefs.animations = !prefs.animations);
                btn("메뉴 그림자: " + state(prefs.shadows), x, y + 46, w, () -> prefs.shadows = !prefs.shadows);
                btn("전환 속도: " + prefs.animationMs + " ms", x, y + 72, w, () -> prefs.animationMs = prefs.animationMs == 60 ? 100 : prefs.animationMs == 100 ? 160 : 60);
                btn("툴팁: " + state(prefs.tips), x, y + 98, w, () -> prefs.tips = !prefs.tips);
            }
            btn("설정 초기화", x, py() + ph() - 28, h, () -> prefs = new UiPrefs());
            btn("닫기", x + h + 6, py() + ph() - 28, h, this::onClose);
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            renderBackground(g);
            panel(g, px(), py(), pw(), ph());
            g.drawCenteredString(font, title, width / 2, py() + 9, 0xffe4e8ef);
            g.drawString(font, tab == 0 ? "화면 배율 · " + prefs.size + "%" : tab == 1 ? "캔버스 보조 도구" : tab == 2 ? "입력 및 사운드 · " + prefs.volume + "%" : "시각 효과 · 드래그 지연 없음",
                px() + 10, py() + 56, 0xffb8c5d4, false);
            if (tab == 1) {
                g.drawString(font, "Ctrl + R : 눈금자", px() + 10, py() + 155, 0xffb8c5d4, false);
                g.drawString(font, "Ctrl + ; : 사용자 가이드", px() + 10, py() + 169, 0xffb8c5d4, false);
            }
            renderControls(g, x, y, d);
        }

        public void onClose() {
            savePrefs();
            owner.workspace = !prefs.background.equals("game");
            minecraft.setScreen(owner);
        }
    }

    static class StudioButton extends Button {
        String iconName = "", swatch = "";
        boolean propertyIcon = false, groupHeader = false, primaryAction = false;
        int animatedBg;
        long lastFrame, pressedAt;

        @Override
        public void playDownSound(net.minecraft.client.sounds.SoundManager manager) {
            if (prefs.sound.equals("vanilla")) {
                super.playDownSound(manager);
                return;
            }
            if (prefs.sound.equals("custom") && prefs.volume > 0)
                manager.play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(new ResourceLocation("customgui",
                    "studio_click")), 1f, prefs.volume / 100f));
        }

        StudioButton(String text, int x, int y, int w, int h, Runnable action) {
            super(x, y, w, h, Component.literal(text), b -> action.run(), DEFAULT_NARRATION);
        }

        @Override
        public void onPress() {
            pressedAt = System.nanoTime();
            super.onPress();
        }

        @Override
        public void renderWidget(GuiGraphics g, int mx, int my, float dt) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            String label = getMessage().getString();
            int bg = !active ? 0xff25282e : isHoveredOrFocused() ? 0xff41678b : (primaryAction || label.startsWith("• ")) ? 0xff365e85 : label.endsWith(" ON") ? 0xff285b46 : label.endsWith(" OFF") ? 0xff44383d : 0xff343941;
            long now = System.nanoTime();
            if (active && prefs.animations && now - pressedAt < 90000000L)
                bg = 0xff294967;
            if (lastFrame == 0 || !prefs.animations)
                animatedBg = bg;
            else
                animatedBg = EditorTheme.approach(animatedBg, bg, Math.min(1, (now - lastFrame) / (Math.max(40, prefs.animationMs) * 1000000.0)));
            lastFrame = now;
            bg = animatedBg;
            if (groupHeader) {
                EditorTheme.rounded(g, x, y, w, h, 4, bg);
                g.fill(x, y, x + 2, y + h, 0xff7898b8);
                g.drawString(Minecraft.getInstance().font, label, x + 7, y + (h - 8) / 2, 0xffedf1f6, false);
                return;
            }
            EditorTheme.button(g, x, y, w, h, bg, isFocused());
            if (!iconName.isEmpty()) {
                int z = Math.min(w, h) - (propertyIcon ? 0 : 4);
                icon(g, iconName, x + (w - z) / 2, y + (h - z) / 2, z);
                return;
            }
            var f = Minecraft.getInstance().font;
            if (!swatch.isEmpty()) {
                g.fill(x + w - 25, y + 4, x + w - 5, y + h - 4, textArgb(swatch, 255));
                g.renderOutline(x + w - 25, y + 4, 20, h - 8, 0xff87919e);
                g.drawString(f, f.plainSubstrByWidth(label, w - 32), x + 5, y + (h - 8) / 2, 0xffe4e8ef, false);
                return;
            }
            g.drawCenteredString(f, f.plainSubstrByWidth(getMessage().getString(), Math.max(1, w - 4)), x + w / 2, y + (h - 8) / 2,
                active ? 0xffe4e8ef : 0xff777d87);
        }
    }

    static class StudioField extends EditBox {
        StudioField(net.minecraft.client.gui.Font f, int x, int y, int w, int h, Component label) {
            super(f, x + 4, y, w - 8, h, label);
            setBordered(false);
        }

        @Override
        public void renderWidget(GuiGraphics g, int mx, int my, float dt) {
            EditorTheme.button(g, getX() - 4, getY(), getWidth() + 8, getHeight(), EditorTheme.FIELD, isFocused());
            g.pose().pushPose();
            try {
                g.pose().translate(0, (getHeight() - 8) / 2f, 0);
                super.renderWidget(g, mx, my, dt);
            } finally {
                g.pose().popPose();
            }
        }
    }

    static Button studioButton(Component text, Button.OnPress action, int x, int y, int w, int h) {
        return new StudioButton(text.getString(), x, y, w, h, () -> action.onPress(null));
    }

    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        EditorTheme.popup(g, x, y, w, h, prefs.shadows);
    }

    // Shared GUI editor and runtime view. preview distinguishes runtime-style rendering.
    static class Editor extends ScaledScreen {
        List<String> shownModules = List.of();
        int toolIndex;

        boolean shopEnabled() {
            return AddonClient.shop();
        }

        void openModule(String id) {
            if (tradeRoot != null || !AddonClient.namespaces().contains(id))
                return;
            apply();
            minecraft.setScreen(new AddonTools(this, id));
        }

        void moduleButton(String title, String iconId, int y, Runnable action) {
            if (wideDock()) {
                StudioButton b = new StudioButton(title, 4, 22 + toolIndex++ * (toolSize() + 3), toolSize(), toolSize(),
                    action);
                b.iconName = iconId;
                b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(title)));
                addRenderableWidget(b);
            } else
                button(title, 4, y, 90, action);
        }

        int moduleButtons(int y) {
            if (tradeRoot != null)
                return y;
            var ids = AddonClient.namespaces();
            if (ids.isEmpty())
                return y;
            if (!wideDock()) {
                moduleButton("애드온", "addon", y, () -> minecraft.setScreen(new AddonTools(this, "")));
                return y + 23;
            }
            var visible = new ArrayList<String>();
            if (ids.contains(AddonModules.SHOP))
                visible.add(AddonModules.SHOP);
            if (ids.contains(AddonModules.QUEST))
                visible.add(AddonModules.QUEST);
            for (String id : ids)
                if (!visible.contains(id) && visible.size() < 3)
                    visible.add(id);
            // At minimum screen height keep room for all core tools.
            int limit = Math.max(1, Math.min(3, (height - 22) / (toolSize() + 3) - 7));
            if (visible.size() > limit || ids.size() > visible.size()) {
                visible = new ArrayList<>(visible.subList(0, Math.min(visible.size(), Math.max(0, limit - 1))));
                for (String id : visible)
                    moduleButton(AddonTools.label(id), AddonTools.iconId(id), y, () -> openModule(id));
                moduleButton("추가 애드온", "addon", y, () -> minecraft.setScreen(new AddonTools(this, "")));
                return y + 23;
            }
            for (String id : visible)
                moduleButton(AddonTools.label(id), AddonTools.iconId(id), y, () -> openModule(id));
            return y + 23;
        }

        EditBox directText;
        Element directElement;
        String directOriginal;

        void finishDirect(boolean cancel) {
            if (directText == null)
                return;
            if (cancel && directElement != null) {
                directElement.value = directOriginal;
                if (value != null && selected == directElement)
                    value.setValue(directOriginal);
            }
            directText = null;
            directElement = null;
            setFocused(null);
            rebuildWidgets();
        }

        boolean liveText = false, liveEffects = false;
        Element lastTextClick;
        long lastTextTime;
        Element liveBound;
        boolean liveLoading;
        final Map<String, EditBox> liveFields = new LinkedHashMap<>();
        final Map<EditBox, int[]> numberBounds = new HashMap<>();

        boolean liveEligible() {
            return selected != null;
        }

        boolean liveActive() {
            return liveEligible() && showProps() && wideDock();
        }

        void liveChange(Runnable r) {
            if (!liveEligible() || selected.locked)
                return;
            checkpoint();
            r.run();
        }

        void liveField(String label, String initial, int x, int y, int w, java.util.function.Consumer<String> setter) {
            EditBox f = new StudioField(font, x, y, w, 18, Component.literal(label));
            f.setMaxLength(512);
            f.setValue(initial);
            Element bound = selected;
            f.setResponder(v -> {
                if (!liveLoading && selected == bound && !bound.locked) {
                    try {
                        setter.accept(v);
                    } catch (IllegalArgumentException ignored) {}
                }
            });
            liveFields.put(label, f);
            addRenderableWidget(f);
        }

        void liveNumber(String label, int n, int x, int y, int w, int lo, int hi, java.util.function.IntConsumer setter) {
            liveField(label, "" + n, x, y, Math.max(12, w - 18), v -> {
                int k = Integer.parseInt(v);
                if (k >= lo && k <= hi)
                    liveChange(() -> setter.accept(k));
            });
            EditBox f = liveFields.get(label);
            numberBounds.put(f, new int[] {
                lo, hi
            });
            for (int dir : new int[] {
                1, - 1
            }) {
                int yy = y + (dir == 1 ? 0 : 9);
                addRenderableWidget(new StudioButton(dir == 1 ? "▲" : "▼", x + w - 18, yy, 18, 9, () -> {
                    if (selected == null || selected.locked)
                        return;
                    int k;
                    try {
                        k = Integer.parseInt(f.getValue());
                    } catch (NumberFormatException ex) {
                        k = n;
                    }
                    long next = (long) k + dir * (hasShiftDown() ? 10 : 1);
                    f.setValue("" + Math.max(lo, Math.min(hi, next)));
                }));
            }
        }

        void liveToggle() {
            apply();
            liveText = !liveText;
            rebuildWidgets();
        }

        void liveColor(String label, java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {
            Element bound = selected;
            if (bound == null || bound.locked)
                return;
            apply();
            windows.open(new ColorPicker(this, bound, label, get, set));
        }

        void openTextColor() {
            Element e = selected;
            if (e == null || e.locked || !List.of("text", "button").contains(e.type)) {
                status = "편집 가능한 문자 요소를 선택하세요";
                return;
            }
            liveColor("글자 색상", () -> e.textColor, v -> e.textColor = v);
        }

        void openFonts() {
            List<String> ids = fontIds(minecraft);
            windows.open(new FontWindow(this, ids, selected == null ? - 1 : ids.indexOf(selected.textFont), i -> {}));
        }

        void toggleFonts() {
            if (!windows.closeKey("font"))
                openFonts();
        }

        void toggleColor() {
            if (!windows.closeKey("color"))
                openTextColor();
        }

        void toggleAlignment() {
            if (!windows.closeKey("alignment"))
                openAlignment();
        }

        void toggleInspector(boolean text) {
            String key = text ? "character" : "transform";
            if (!windows.closeKey(key))
                windows.open(new FloatingWorkspace.Inspector(this, text));
        }

        void resetWorkspace() {
            windows.reset();
            changeDock(() -> {
                prefs.dockWidth = 150;
                prefs.dockSplit = 180;
                prefs.propsFold = false;
                prefs.layersFold = false;
                prefs.dockHidden = false;
            });
        }

        final FloatingWorkspace windows = new FloatingWorkspace(this);
        final List<Integer> propBands = new ArrayList<>();
        int propScroll = 0, propY, propMax;
        boolean fillOpen = false;
        final Set<String> propSections = new HashSet<>(List.of("스크롤", "변형", "문자", "단락", "채우기", "효과", "내용", "이미지", "재생",
            "음량", "디자인", "동작", "제어 대상", "슬라이더", "아이템", "거래"));

        boolean propRow(int h) {
            int y = propY;
            propY += h;
            return y >= 40 && y + h <= splitY();
        }

        void propButton(String label, int x, int y, int w, Runnable action) {
            StudioButton b = new StudioButton(label, x, y, w, 20, action);
            addRenderableWidget(b);
        }

        void propIcon(String label, String image, int x, int y, int w, boolean on, Runnable action) {
            StudioButton b = new StudioButton((on ? "• " : "") + label, x, y, w, 26, action);
            b.iconName = image;
            b.propertyIcon = true;
            b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(label)));
            addRenderableWidget(b);
        }

        void propHeader(String label, int x, int w) {
            propY += 7;
            int y = propY;
            propBands.add(y);
            if (propRow(25)) {
                StudioButton b = new StudioButton((propSections.contains(label) ? "▾ " : "▸ ") + label, x, y, w, 21, () -> {
                    if (!propSections.remove(label))
                        propSections.add(label);
                    rebuildWidgets();
                });
                b.groupHeader = true;
                addRenderableWidget(b);
            }
        }

        void propNum(String label, int n, int x, int w, int lo, int hi, java.util.function.IntConsumer setter) {
            int y = propY;
            if (propRow(31))
                liveNumber(label, n, x, y + 10, w, lo, hi, setter);
        }

        void propField(String label, String v, int x, int w, java.util.function.Consumer<String> setter) {
            int y = propY;
            if (propRow(31))
                liveField(label, v, x, y + 10, w, setter);
        }

        void propColor(String label, int x, int w, java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {
            int y = propY;
            if (propRow(23)) {
                StudioButton b = new StudioButton(label + " #" + get.get(), x, y, w, 20, () -> liveColor(label, get, set));
                b.swatch = get.get();
                addRenderableWidget(b);
            }
        }

        void propCheck(String label, boolean on, int x, int w, Runnable action) {
            int y = propY;
            if (propRow(23))
                propButton((on ? "✓ " : "□ ") + label, x, y, w, () -> {
                    liveChange(action);
                    rebuildWidgets();
                });
        }

        void propAction(String label, int x, int w, Runnable action) {
            int y = propY;
            if (propRow(23))
                propButton(label, x, y, w, action);
        }

        void propChoice(String label, String current, List<String> values, List<String> labels, int x, int w, java.util.function.Consumer<String> setter) {
            String key = "선택:" + label;
            int idx = values.indexOf(current);
            propAction(label + ": " + (idx < 0 ? current : labels.get(idx)) + " ▾", x, w, () -> {
                if (!propSections.remove(key))
                    propSections.add(key);
                rebuildWidgets();
            });
            if (propSections.contains(key))
                for (int i = 0; i < values.size(); i++) {
                    String v = values.get(i);
                    propAction((v.equals(current) ? "✓ " : "  ") + labels.get(i), x, w, () -> {
                        liveChange(() -> setter.accept(v));
                        propSections.remove(key);
                        rebuildWidgets();
                    });
                }
        }

        void propImage(String label, String file, int x, int w, boolean all, java.util.function.Consumer<String> setter) {
            Element bound = selected;
            propAction(label + ": " + (file.isBlank() ? "선택" : file), x, w, () -> {
                if (bound.locked)
                    return;
                Picker picker = new Picker(this, this, v -> {
                    if (selected == bound)
                        liveChange(() -> setter.accept(v));
                });
                picker.allMedia = all;
                if (all)
                    picker.filter = 0;
                minecraft.setScreen(picker);
            });
            if (!all && !file.isBlank())
                propAction(label + " 제거", x, w, () -> {
                    liveChange(() -> setter.accept(""));
                    rebuildWidgets();
                });
        }

        void propTargets(Element e, int x, int w) {
            String key = "선택:영상 대상";
            propAction("영상 대상 ▾", x, w, () -> {
                if (!propSections.remove(key))
                    propSections.add(key);
                rebuildWidgets();
            });
            if (propSections.contains(key)) {
                propAction((e.mediaTarget.isBlank() ? "✓ " : "") + "현재 페이지 전체", x, w, () -> {
                    liveChange(() -> e.mediaTarget = "");
                    rebuildWidgets();
                });
                for (Element v : l.elements)
                    if (videoElement(v) && v.page == e.page) {
                        String id = v.mediaId;
                        boolean on = Arrays.asList(e.mediaTarget.split(",")).contains(id);
                        propCheck(v.layerName.isBlank() ? v.value : v.layerName, on, x, w, () -> {
                            var ids = new LinkedHashSet<String>(Arrays.asList(e.mediaTarget.split(",")));
                            ids.remove("");
                            if (!ids.add(id))
                                ids.remove(id);
                            e.mediaTarget = String.join(",", ids);
                        });
                    }
            }
        }

        void liveWidgets(int px, int half) {
            Element e = selected;
            liveBound = e;
            int w = panelWidth() - 10;
            propY = 40 - propScroll;
            propBands.clear();
            if (ScrollScene.isScroll(e) || ScrollScene.owner(l, e) != null)
                propAction("스크롤 관리 / 편집", px, w, this::openScrollTools);
            else if (!scrollTargets().isEmpty())
                propAction("스크롤에 넣기", px, w, this::attachSelectionToScroll);
            if (ScrollScene.isScroll(e)) {
                propAction("동적 리스트 / API", px, w, () -> openDynamic(e, this));
                propAction("배경 호버: " + (e.scrollBackgroundHover ? "ON" : "OFF"), px, w, () -> {
                    if (!e.locked) {
                        checkpoint();
                        e.scrollBackgroundHover = !e.scrollBackgroundHover;
                        refreshEditorWidgets();
                    }
                });
            }
            Element binding = bindingTargetFor(e);
            if (binding != null)
                propAction("데이터 연결 / 카드 편집", px, w, () -> openBindings(binding, this, e));
            if (QuestSlots.is(e) && AddonClient.state().contains(QuestCatalog.SOURCE))
                propAction("퀘스트 설정", px, w, () -> AddonTools.editQuestSlot(this, e));
            if (PlayerElements.is(e))
                propAction("플레이어 요소 설정", px, w, () -> {
                    apply();
                    Properties properties = new Properties(this, e);
                    properties.tab = 20;
                    minecraft.setScreen(properties);
                });
            if (SurfaceStyle.eligible(e)) {
                propAction("표면 디자인", px, w, () -> openSurface(e, this));
                propAction("상태 / 툴팁 디자인", px, w, () -> {
                    apply();
                    minecraft.setScreen(new DesignWorkspace(this, false));
                });
            }
            propHeader("변형", px, w);
            if (propSections.contains("변형")) {
                propNum("X", e.x, px, w, - 4096, 4096, v -> e.x = v);
                propNum("Y", e.y, px, w, - 4096, 4096, v -> e.y = v);
                propNum("W", e.w, px, w, 1, 4096, v -> e.w = v);
                propNum("H", e.h, px, w, 1, 4096, v -> e.h = v);
                if (!ScrollScene.isScroll(e))
                    propNum("각도", e.rotation, px, w, - 180, 180, v -> e.rotation = v);
            }
            propHeader("내용", px, w);
            if (propSections.contains("내용")) {
                propField("이름", e.layerName, px, w, v -> liveChange(() -> e.layerName = v));
                if (!QuestSlots.is(e) && !e.type.equals("slider") && !ScrollScene.isScroll(e) && !PlayerElements.is(e))
                    propField(e.type.equals("image") ? "파일" : e.type.equals("slot") ? "아이템 ID" : "내용", e.value, px, w, v -> {
                        if (!e.value.equals(v))
                            liveChange(() -> {
                                e.value = v;
                                if (e.type.equals("image"))
                                    e.assetName = "";
                            });
                    });
            }
            if (ScrollScene.isScroll(e)) {
                propHeader("스크롤", px, w);
                if (propSections.contains("스크롤")) {
                    propChoice("방향", e.scrollDirection, List.of("vertical", "horizontal", "both"), List.of("세로", "가로", "양방향"),
                        px, w, v -> e.scrollDirection = v);
                    propNum("내용 W (0:자동)", e.scrollContentW, px, w, 0, ScrollScene.LIMIT, v -> e.scrollContentW = v);
                    propNum("내용 H (0:자동)", e.scrollContentH, px, w, 0, ScrollScene.LIMIT, v -> e.scrollContentH = v);
                    propAction("내용 크기 자동 (0)", px, w, () -> {
                        liveChange(() -> {
                            e.scrollContentW = 0;
                            e.scrollContentH = 0;
                        });
                        rebuildWidgets();
                    });
                    propNum("휠 속도", e.scrollSpeed, px, w, 1, 512, v -> e.scrollSpeed = v);
                    propChoice("스크롤바", e.scrollBars, List.of("auto", "always", "hidden"), List.of("자동", "항상", "숨김"), px,
                        w, v -> e.scrollBars = v);
                    propNum("바 두께", e.scrollThickness, px, w, 3, 20, v -> e.scrollThickness = v);
                    propColor("트랙", px, w, () -> e.scrollTrackColor, v -> e.scrollTrackColor = v);
                    propColor("손잡이", px, w, () -> e.scrollThumbColor, v -> e.scrollThumbColor = v);
                    propCheck("배경 투명", e.transparent, px, w, () -> e.transparent = !e.transparent);
                }
            }
            if (List.of("text", "button").contains(e.type)) {
                propHeader("문자", px, w);
                if (propSections.contains("문자")) {
                    propField("폰트 ID", e.textFont, px, w, v -> {
                        if (v.equals("default") || ResourceLocation.tryParse(v) != null)
                            liveChange(() -> e.textFont = v);
                    });
                    int fy = propY;
                    if (propRow(23))
                        propButton("등록된 폰트 선택", px, fy, w, () -> {
                            openFonts();
                        });
                    propNum("크기 %", e.textScale, px, w, 10, 800, v -> e.textScale = v);
                    propNum("가로 %", e.textScaleX, px, w, 10, 400, v -> e.textScaleX = v);
                    propNum("자간", e.textSpacing, px, w, - 2, 16, v -> e.textSpacing = v);
                    propNum("행간", e.textLineGap, px, w, - 8, 32, v -> e.textLineGap = v);
                    int y = propY;
                    if (propRow(29)) {
                        int q = w / 4;
                        String[] names = {
                            "굵게", "기울임", "밑줄", "취소선"
                        };
                        String[] icons = {
                            "bold", "italic", "underline", "strike"
                        };
                        boolean[] flags = {
                            e.textBold, e.textItalic, e.textUnderline, e.textStrike
                        };
                        Runnable[] actions = {
                            () -> e.textBold = !e.textBold, () -> e.textItalic = !e.textItalic, () -> e.textUnderline = !e.textUnderline, () -> e.textStrike = !e.textStrike
                        };
                        for (int i = 0; i < 4; i++) {
                            final int j = i;
                            propIcon(names[i], icons[i], px + i * q, y, q - 1, flags[i], () -> {
                                liveChange(actions[j]);
                                rebuildWidgets();
                            });
                        }
                    }
                }
                propHeader("단락", px, w);
                if (propSections.contains("단락")) {
                    for (boolean vertical : new boolean[] {
                        false, true
                    }) {
                        int y = propY;
                        if (propRow(29)) {
                            String[] vals = vertical ? new String[] {
                                "top", "center", "bottom"
                            } : new String[] {
                                "left", "center", "right"
                            };
                            for (int i = 0; i < 3; i++) {
                                String v = vals[i];
                                propIcon(v, (vertical ? "v_" : "h_") + v, px + i * (w / 3), y, w / 3 - 1, v.equals(vertical ? e.textVertical : e.textAlign),
                                    () -> {
                                    liveChange(() -> {
                                        if (vertical)
                                            e.textVertical = v;
                                        else
                                            e.textAlign = v;
                                    });
                                    rebuildWidgets();
                                });
                            }
                        }
                    }
                    propNum("회전", e.textRotation, px, w, - 180, 180, v -> e.textRotation = v);
                    propNum("여백", e.textPadding, px, w, 0, 128, v -> e.textPadding = v);
                    propCheck("자동 줄바꿈", e.textWrap, px, w, () -> e.textWrap = !e.textWrap);
                    propCheck("드래그 글자 확대", e.textResize, px, w, () -> e.textResize = !e.textResize);
                }
                propHeader("채우기", px, w);
                if (propSections.contains("채우기")) {
                    boolean grad = e.textEffect.equals("gradient");
                    int y = propY;
                    if (propRow(23))
                        propButton((grad ? "그라데이션" : "단일 색상") + " ▾", px, y, w, () -> {
                            fillOpen = !fillOpen;
                            rebuildWidgets();
                        });
                    if (fillOpen) {
                        for (String v : List.of("none", "gradient")) {
                            int yy = propY;
                            if (propRow(23))
                                propButton((v.equals(e.textEffect) || v.equals("none") && !grad ? "✓ " : "") + (v.equals("none") ? "단일 색상" : "그라데이션"),
                                    px, yy, w, () -> {
                                    liveChange(() -> {
                                        if (e.textEffect.equals("glow"))
                                            e.textGlow = true;
                                        e.textEffect = v;
                                    });
                                    fillOpen = false;
                                    rebuildWidgets();
                                });
                        }
                    }
                    propColor(grad ? "시작 색상" : "글자 색상", px, w, () -> e.textColor, v -> e.textColor = v);
                    if (grad) {
                        propColor("끝 색상", px, w, () -> e.textGradientEnd, v -> e.textGradientEnd = v);
                        propNum("각도", e.textGradientAngle, px, w, 0, 360, v -> e.textGradientAngle = v);
                    }
                    propNum("불투명도", e.textOpacity, px, w, 0, 100, v -> e.textOpacity = v);
                }
                propHeader("효과", px, w);
                if (propSections.contains("효과")) {
                    propCheck("그림자", e.textShadow, px, w, () -> e.textShadow = !e.textShadow);
                    if (e.textShadow)
                        propColor("그림자 색", px, w, () -> e.textShadowColor, v -> e.textShadowColor = v);
                    propCheck("외곽선", e.textOutline > 0, px, w, () -> {
                        if (e.textOutline > 0) {
                            e.textOutlineSaved = e.textOutline;
                            e.textOutline = 0;
                        } else
                            e.textOutline = Math.max(1, e.textOutlineSaved);
                    });
                    if (e.textOutline > 0) {
                        propColor("외곽선 색", px, w, () -> e.textOutlineColor, v -> e.textOutlineColor = v);
                        propNum("두께", e.textOutline, px, w, 1, 3, v -> e.textOutline = v);
                    }
                    propCheck("발광", e.textGlow || e.textEffect.equals("glow"), px, w, () -> {
                        boolean on = e.textGlow || e.textEffect.equals("glow");
                        if (e.textEffect.equals("glow"))
                            e.textEffect = "none";
                        e.textGlow = !on;
                    });
                    if (e.textGlow || e.textEffect.equals("glow"))
                        propColor("발광 색", px, w, () -> e.textGlowColor, v -> e.textGlowColor = v);
                }
            }
            if (e.type.equals("image")) {
                propHeader("이미지", px, w);
                if (propSections.contains("이미지"))
                    propImage("파일 교체", e.value, px, w, true, v -> {
                        e.value = v;
                        e.assetName = v;
                    });
                if (e.value.endsWith(".gif") || videoElement(e)) {
                    propHeader("재생", px, w);
                    if (propSections.contains("재생")) {
                        propNum("재생 속도 %", e.mediaSpeed, px, w, 25, videoElement(e) ? 100 : 200, v -> e.mediaSpeed = v);
                        propCheck("자동 재생", e.mediaAuto, px, w, () -> e.mediaAuto = !e.mediaAuto);
                        propCheck("반복 재생", e.mediaLoop, px, w, () -> e.mediaLoop = !e.mediaLoop);
                    }
                    if (videoElement(e)) {
                        propHeader("음량", px, w);
                        if (propSections.contains("음량")) {
                            propNum("음량 %", e.mediaVolume, px, w, 0, 100, v -> e.mediaVolume = v);
                            propCheck("음소거", e.mediaMute, px, w, () -> e.mediaMute = !e.mediaMute);
                            propChoice("해상도", "" + e.mediaQuality, List.of("360", "480", "720", "1080"), List.of("360p",
                                "480p", "720p", "1080p"), px, w, v -> e.mediaQuality = Integer.parseInt(v));
                            propChoice("FPS", "" + e.mediaFps, List.of("15", "24", "30", "60"), List.of("15", "24", "30",
                                "60"), px, w, v -> e.mediaFps = Integer.parseInt(v));
                            propCheck("미리 다운로드", e.mediaPreload, px, w, () -> e.mediaPreload = !e.mediaPreload);
                        }
                    }
                }
            }
            if (e.type.equals("button")) {
                propHeader("디자인", px, w);
                if (propSections.contains("디자인")) {
                    propImage("기본 PNG", e.normalImage, px, w, false, v -> e.normalImage = v);
                    propImage("호버 PNG", e.hoverImage, px, w, false, v -> e.hoverImage = v);
                    propImage("클릭 PNG", e.pressedImage, px, w, false, v -> e.pressedImage = v);
                    propCheck("투명 배경", e.transparent, px, w, () -> e.transparent = !e.transparent);
                }
                propHeader("동작", px, w);
                if (propSections.contains("동작")) {
                    propField("명령어", e.command, px, w, v -> liveChange(() -> e.command = v));
                    propNum("페이지 이동 (-2~)", e.targetPage, px, w, - 2, l.pages, v -> e.targetPage = v);
                    propChoice("미디어 동작", e.mediaAction, MEDIA_ACTIONS, MEDIA_ACTIONS.stream().map(Studio::actionLabel).toList(),
                        px, w, v -> e.mediaAction = v);
                    if (mediaButton(e)) {
                        propTargets(e, px, w);
                        if (e.mediaAction.startsWith("seek_") || e.mediaAction.startsWith("volume_"))
                            propNum("조절량", e.mediaAmount, px, w, 0, e.mediaAction.startsWith("seek_") ? 86400 : 100, v -> e.mediaAmount = v);
                        propCheck("클릭 소리", e.mediaClickSound, px, w, () -> e.mediaClickSound = !e.mediaClickSound);
                        if (stateButton(e)) {
                            propImage("활성 PNG", e.playingImage, px, w, false, v -> e.playingImage = v);
                            propImage("비활성 PNG", e.pausedImage, px, w, false, v -> e.pausedImage = v);
                            propImage("활성 호버", e.playingHover, px, w, false, v -> e.playingHover = v);
                            propImage("비활성 호버", e.pausedHover, px, w, false, v -> e.pausedHover = v);
                        }
                    }
                }
            }
            if (e.type.equals("slider")) {
                propHeader("슬라이더", px, w);
                if (propSections.contains("슬라이더")) {
                    propChoice("유형", e.sliderType, List.of("volume", "seek", "progress"), List.of("음량", "재생 위치", "진행률"),
                        px, w, v -> e.sliderType = v);
                    propCheck("세로 방향", e.sliderVertical, px, w, () -> e.sliderVertical = !e.sliderVertical);
                    propCheck("반전", e.sliderReverse, px, w, () -> e.sliderReverse = !e.sliderReverse);
                    propCheck("숫자 표시", e.sliderNumber, px, w, () -> e.sliderNumber = !e.sliderNumber);
                    propNum("조절 단위", e.sliderStep, px, w, 1, 100, v -> e.sliderStep = v);
                    propTargets(e, px, w);
                    propImage("배경 PNG", e.normalImage, px, w, false, v -> e.normalImage = v);
                    propImage("채움 PNG", e.sliderFill, px, w, false, v -> e.sliderFill = v);
                    propImage("손잡이 PNG", e.sliderKnob, px, w, false, v -> e.sliderKnob = v);
                }
            }
            if (QuestSlots.is(e)) {
                propHeader("아이콘", px, w);
                if (propSections.contains("아이콘"))
                    propNum("아이콘 크기", e.itemSize, px, w, 1, 128, v -> e.itemSize = v);
            }
            if (e.type.equals("slot")) {
                propHeader("아이템", px, w);
                if (propSections.contains("아이템")) {
                    propNum("아이템 크기", e.itemSize, px, w, 1, 4096, v -> e.itemSize = v);
                    propAction("아이템 선택", px, w, () -> {
                        if (!liveEligible() || e.locked)
                            return;
                        minecraft.setScreen(new ItemPicker(this, "요소 아이템 선택", e.value, ItemPicker::slotItem, () -> minecraft.player != null && minecraft.player.hasPermissions(2)
                            && l.elements.contains(e) && selected == e && !e.locked, true, v -> {
                            liveChange(() -> {
                                e.value = v.id();
                                e.nbt = v.nbt();
                            });
                        }));
                    });
                }
                if (tradeRoot == null && shopEnabled()) {
                    propHeader("거래", px, w);
                    if (propSections.contains("거래")) {
                        propCheck("구매", e.buy, px, w, () -> e.buy = !e.buy);
                        propCheck("판매", e.sell, px, w, () -> e.sell = !e.sell);
                        propAction("클릭: "+QuickTrade.label(e.directTrade,e.quickMode),px,w,() -> {
                            Properties p=new Properties(this,e);p.tab=4;minecraft.setScreen(p);
                        });
                        propField("구매가", "" + e.buyPrice, px, w, v -> {
                            long n = Long.parseLong(v);
                            if (n >= 0)
                                liveChange(() -> e.buyPrice = n);
                        });
                        propField("판매가", "" + e.sellPrice, px, w, v -> {
                            long n = Long.parseLong(v);
                            if (n >= 0)
                                liveChange(() -> e.sellPrice = n);
                        });
                        propNum("묶음", e.quantity, px, w, 1, 4096, v -> e.quantity = v);
                        propNum("최대 수량", e.maxUnits, px, w, 1, 1000000, v -> e.maxUnits = v);
                        propNum("개인 재고", e.personalLimit, px, w, 0, Integer.MAX_VALUE, v -> e.personalLimit = v);
                        propNum("서버 재고", e.globalLimit, px, w, 0, Integer.MAX_VALUE, v -> e.globalLimit = v);
                        propCheck("재고 표시", e.showStock, px, w, () -> e.showStock = !e.showStock);
                    }
                }
            }
            int y = propY;
            if (propRow(23))
                propButton("상세 설정", px, y, w, () -> minecraft.setScreen(new Properties(this, e)));
            propMax = Math.max(0, propY + propScroll - splitY() + 4);
        }

        final ScrollScene scrollScene = new ScrollScene();
        private final Map<Element, BindingData.Sample> canvasBindings = new IdentityHashMap<>();
        private boolean bindingsInvalid = true;

        void invalidateBindings() {
            bindingsInvalid = true;
        }

        void prepareBindings() {
            if (!bindingsInvalid)
                return;
            bindingsInvalid = false;
            canvasBindings.clear();
            if (preview || l.bindingShowTokens)
                return;
            for (Element v : l.elements)
                if (DynamicLayout.configured(v)) {
                    String key = DynamicLayout.key(v);
                    BindingData.Sample sample = DynamicLayout.authoringSample(l, v, l.bindingDemoIndex.getOrDefault(key,
                        0));
                    if (sample.row() != null)
                        for (Element e : DynamicLayout.template(l, v, v.dynamicTemplate))
                            canvasBindings.put(e, sample);
                }
        }

        String boundValue(Element a) {
            if(a.dynamicGenerated)return null;
            var sample = preview?null:canvasBindings.get(a);
            if(sample!=null&&BindingData.hasToken(a.value))return BindingData.bind(a.value,sample.row(),sample.index()+1);
            if(!"text".equals(a.type)&&!"button".equals(a.type))return null;
            var values=preview?variables.values():GuiVariables.sanitize(l.variableDefaults);
            if(a.inputControl!=null)return FormInput.label(a.inputControl,a.value,values.get(a.inputControl.key));
            return GuiVariables.references(a.value).isEmpty()?null:GuiVariables.expand(a.value,values);
        }

        Element bindingTargetFor(Element a) {
            Element v = scrollTargetFor(a);
            if (v == null || !DynamicLayout.configured(v))
                return null;
            return a == v || folderRow(a) || DynamicLayout.template(l, v, v.dynamicTemplate).contains(a) ? v : null;
        }

        void openBindings(Element v, Screen parent, Element target) {
            if (tradeRoot != null || !ScrollAuthoring.valid(l, v) || !DynamicLayout.configured(v) || DynamicLayout.template(l,
                v, v.dynamicTemplate).isEmpty()) {
                status = "동적 리스트의 반복 카드 템플릿을 먼저 설정하세요.";
                return;
            }
            if (parent == this)
                apply();
            minecraft.setScreen(new BindingWorkspace(this, parent, v, target));
        }

        final DynamicClient dynamicClient = new DynamicClient(this);
        final QuickTradeClient quickTrade = new QuickTradeClient(this);
        int dynamicAge = 0, dynamicRefreshTicks = 0;
        String dynamicMessage = "";
        NoticeStyle activeNoticeStyle = new NoticeStyle();
        long dynamicMessageUntil;

        void dynamicNotice(String text) {
            dynamicNotice("info", text, "", "");
        }

        void dynamicNotice(String kind, String text, String title, String count) {
            if (preview) motionRuntime.timeline.notice(kind, motionTime());
            NoticeStyle style = NoticeStyle.from(l.notice);
            activeNoticeStyle = style;
            dynamicMessage = style.format(kind, text, title, count);
            dynamicMessageUntil = System.nanoTime() + style.duration * 1_000_000L;
        }

        void reloadDynamic(boolean demo) {
            DynamicLayout.refresh(l, demo, a -> G.fromJson(G.toJson(a), Element.class));
            scrollScene.invalidate();
            dynamicAge = 0;
        }

        Element questHover, previousTip, inventoryHoverElement;
        net.minecraft.world.item.ItemStack inventoryHover = net.minecraft.world.item.ItemStack.EMPTY;
        int tipX, tipY;
        long tipSince;

        String quickHint(Element a) {
            if(!shopEnabled() || a.runtimeDisabled)return "";
            ShopCatalog.Product product=null;
            if(a.dynamicGenerated && a.conditionRow!=null && (a.dynamicSelectable || parent!=null) && dynamicClient.catalog(a))
                product=dynamicClient.product(a);
            else if(!a.dynamicGenerated&&a.directTrade&&"button".equals(a.type))
                product=ShopCatalog.find(l.shopProducts,a.quickCatalogId);
            if(product!=null){
                String custom=product.quickTip();
                if(!a.dynamicGenerated&&!QuickTrade.cleanTip(a.quickTip).isBlank())custom=a.quickTip;
                if(a.dynamicGenerated&&custom.isBlank())custom=QuickTrade.cleanTip(a.quickTip);
                if(!a.directTrade&&!product.directTrade()&&custom.isBlank())return "";
                String mode=a.dynamicGenerated?product.quickMode():a.quickMode;
                String hint=!a.directTrade&&!product.directTrade()?"클릭하여 거래":QuickTrade.hint(product.buys(),product.sells(),mode);
                return QuickTrade.tooltip(custom,hint,product.quantity(),product.quickUnits(true),product.title(),
                    product.buys()?Long.toString(product.cost(true)):"—",product.sells()?Long.toString(product.cost(false)):"—");
            }
            if(!a.dynamicGenerated && (a.directTrade||!QuickTrade.cleanTip(a.quickTip).isBlank()) && ("slot".equals(a.type)||"button".equals(a.type))){
                Element target="slot".equals(a.type)?a:quickTarget(l,a);
                if(target==null)return a.directTrade?"연결 상품 없음":"";
                String custom=QuickTrade.cleanTip(a.quickTip);
                if(custom.isBlank())custom=target.quickTip;
                String hint=a.directTrade?QuickTrade.hint(target.buy,target.sell,a.quickMode):"클릭하여 거래창 열기";
                String itemName=target.value;
                try{itemName=stack(target).getHoverName().getString();}catch(Exception ignored){}
                return QuickTrade.tooltip(custom,hint,target.quantity,QuickTrade.units(true,target.shiftBundles,target.maxUnits),itemName,
                    target.buy?Long.toString(target.buyPrice):"—",target.sell?Long.toString(target.sellPrice):"—");
            }
            return "";
        }

        void renderQuestHover(GuiGraphics g, int mx, int my) {
            Element a = questHover;
            if (a != previousTip) {
                previousTip = a;
                tipSince = System.nanoTime();
            }
            if (a == null)
                return;
            if (a.tooltipDesign != null) {
                TooltipRenderer.draw(this, g, a, mx, my, tipX, tipY, tipSince);
                return;
            }
            String hint=quickHint(a);
            String[] lines = !hint.isBlank() ? (hint+(parent!=null?"\n미리보기 · 실제 거래 없음":"")).split("\n", -1) : new String[]{
                a.questTitle, a.questDetail, a.questReward.isBlank() ? "" : "보상: " + a.questReward, parent != null ? "미리보기 · 실제 보상 없음" : "완료".equals(a.questStatus) ? "완료된 퀘스트" : a.dynamicSelectable ? "클릭하여 완료 확인 / 보상 수령" : "현재 사용할 수 없음"
            };
            int maxLines=Math.max(1,Math.min(10,(height-18)/12));
            if(lines.length>maxLines)lines=java.util.Arrays.copyOf(lines,maxLines);
            int cap = Math.max(1, Math.min(300, width - 24)), w = 90, h = 12;
            for (String line : lines)
                if (line != null && !line.isBlank()) {
                    w = Math.max(w, Math.min(cap, font.width(line)));
                    h += 12;
                }
            w = Math.min(width - 4, w + 12);
            int x = Math.max(2, Math.min(width - w - 2, mx + 12)), y = Math.max(2, Math.min(height - h - 2, my + 14));
            g.pose().pushPose();
            try {
                g.pose().translate(0, 0, 350);
                panel(g, x, y, w, h);
                int yy = y + 6;
                for (String line : lines)
                    if (line != null && !line.isBlank()) {
                        g.drawString(font, font.plainSubstrByWidth(line, w - 12), x + 6, yy, line.equals(a.questTitle) ? 0xffe2effa : 0xffb8c9d9,
                            false);
                        yy += 12;
                    }
            } finally {
                g.pose().popPose();
            }
        }

        void renderDynamicNotice(GuiGraphics g) {
            if (dynamicMessage.isBlank() || System.nanoTime() >= dynamicMessageUntil)
                return;
            NoticeRenderer.draw(g, font, activeNoticeStyle, dynamicMessage, width, height);
        }

        int sliderDragX, sliderDragY;

        void addScroll() {
            if (tradeRoot != null) {
                status = "상품 목록 GUI에서 사용하세요";
                return;
            }
            if (l.elements.size() >= 500) {
                status = "요소 최대 500개";
                return;
            }
            apply();
            checkpoint();
            Folder f = new Folder();
            f.id = UUID.randomUUID().toString();
            f.page = currentPage;
            int i = 1;
            while (folderNameExists("스크롤 컨테이너 " + i))
                i++;
            f.name = "스크롤 컨테이너 " + i;
            l.folders.add(f);
            Element a = new Element();
            a.type = "scroll";
            a.value = "";
            a.layerName = "스크롤 영역";
            a.page = currentPage;
            a.layerGroup = f.id;
            a.layerGroupName = f.name;
            a.w = Math.max(30, Math.min(190, cw() - 12));
            a.h = Math.max(30, Math.min(126, ch() - 12));
            a.x = (cw() - a.w) / 2;
            a.y = (ch() - a.h) / 2;
            a.transparent = true;
            a.scrollSmooth = true;
            l.elements.add(a);
            select(a);
            layerOffset = 0;
            status = "스크롤 관리에서 내용 추가 / 배치 (요소 메뉴)";
        }

        List<Element> scrollTargets() {
            return l.elements.stream().filter(e -> ScrollScene.isScroll(e) && e.page == currentPage).toList();
        }

        String scrollName(Element e) {
            Folder f = folder(e.layerGroup);
            return f == null ? (e.layerName.isBlank() ? "스크롤 영역" : e.layerName) : f.name;
        }

        Element scrollTargetFor(Element a) {
            if (a == null)
                return null;
            if (folderRow(a))
                return ScrollScene.marker(l, a.page, a.layerGroup);
            return ScrollScene.isScroll(a) ? a : ScrollScene.owner(l, a);
        }

        void openScrollAt(Element v) {
            if (tradeRoot != null || v == null || !scrollTargets().contains(v)) {
                status = "현재 페이지의 스크롤 영역을 선택하세요";
                return;
            }
            apply();
            minecraft.setScreen(new ScrollTools(this, v, new ArrayList<>(group)));
        }

        void openGroupMotion() {
            if (tradeRoot != null) return;
            Folder f = folder(activeFolder);
            if (f == null && selected != null) f = folder(selected.layerGroup);
            if (f == null) { status = "레이어에서 그룹을 선택하세요"; return; }
            if (!GroupMotionRuntime.eligible(l,f)) { status = "스크롤 그룹은 전체 연출만 지원합니다"; return; }
            apply();
            minecraft.setScreen(new SceneMotionPanel(this,f));
        }

        void openTimeline() {
            if (tradeRoot != null || selected == null || !ElementMotion.supports(selected.type)) {
                status="타임라인을 사용할 요소를 선택하세요";
                return;
            }
            apply();
            minecraft.setScreen(new TimelinePanel(this,selected));
        }

        void openVisibility() {
            if(tradeRoot!=null||selected==null||selected.locked||!l.elements.contains(selected)){status="편집할 요소를 선택하세요";return;}
            apply();minecraft.setScreen(new VisibilityPanel(this,selected));
        }
        void openVariables(){if(tradeRoot!=null)return;apply();minecraft.setScreen(new VariablePanel(this));}
        void openInputSettings(){
            if(tradeRoot!=null||selected==null||selected.locked||selected.inputControl==null){status="입력 요소를 선택하세요";return;}
            apply();minecraft.setScreen(new FormInputPanel(this,selected));
        }
        void openClickEvents() {
            if(tradeRoot!=null||selected==null||selected.locked||!ClickSequences.supports(selected)){status="버튼 / 텍스트 / 이미지 / 일반 슬롯을 선택하세요";return;}
            apply();minecraft.setScreen(new EventEditor(this,selected));
        }

        void openMotion() {
            if (tradeRoot != null || selected == null || !ElementMotion.supports(selected.type)) {
                status = "이미지 / 텍스트 / 버튼 / 아이템 / 퀘스트 슬롯을 선택하세요";
                return;
            }
            apply();
            minecraft.setScreen(new MotionPanel(this, selected));
        }

        void openSurface(Element a, Screen parent) {
            if (!SurfaceStyle.eligible(a) || !l.elements.contains(a)) {
                status = "버튼, 상품 슬롯 또는 스크롤 영역을 선택하세요";
                return;
            }
            if (parent == this)
                apply();
            minecraft.setScreen(new SurfaceDesign(this, parent, a));
        }

        void openAddonCenter(boolean shop) {
            if (shop && !shopEnabled())
                return;
            if (tradeRoot != null) {
                status = "일반 GUI 편집기에서 사용하세요";
                return;
            }
            apply();
            minecraft.setScreen(new AddonCenter(this, shop));
        }

        void openDynamic(Element v, Screen parent) {
            if (tradeRoot != null || !ScrollAuthoring.valid(l, v)) {
                status = "잠금 해제된 스크롤 영역을 선택하세요";
                return;
            }
            if (parent == this)
                apply();
            minecraft.setScreen(new DynamicPanel(this, parent, v));
        }

        void openScrollTools() {
            if (tradeRoot != null) {
                status = "상품 목록 GUI에서 사용하세요";
                return;
            }
            apply();
            var views = scrollTargets();
            if (views.isEmpty()) {
                status = "먼저 요소 > 스크롤 컨테이너를 추가하세요";
                return;
            }
            Element v = !activeFolder.isBlank() ? ScrollScene.marker(l, currentPage, activeFolder) : null;
            if (v == null)
                v = scrollTargetFor(selected);
            if (!views.contains(v))
                v = views.get(0);
            minecraft.setScreen(new ScrollTools(this, v, new ArrayList<>(group)));
        }

        void attachSelectionToScroll() {
            apply();
            var views = scrollTargets();
            if (views.isEmpty()) {
                status = "먼저 스크롤 컨테이너를 추가하세요";
                return;
            }
            var candidates = new ArrayList<>(group);
            if (candidates.isEmpty() && selected != null)
                candidates.add(selected);
            if (candidates.stream().noneMatch(e -> !ScrollScene.isScroll(e) && !e.locked && e.page == currentPage && ScrollScene.owner(l,
                e) == null)) {
                status = "현재 페이지의 일반 레이어를 선택하세요 (잠금/기존 스크롤 제외)";
                return;
            }
            minecraft.setScreen(new ChoiceMenu(this, "선택 레이어 넣기 · 끝에 자동 배치", views.stream().map(v -> scrollName(v) + (v.locked ? " (잠금)" : "")).toList(),
                - 1, i -> {
                Element v = views.get(i);
                int n = ScrollAuthoring.attach(l, v, candidates, true, 6, 8, this::checkpoint);
                status = n > 0 ? n + "개 추가 완료 · 미리보기에서 휠 테스트" : "추가 실패 · 잠금/범위/페이지 확인";
                if (n > 0) {
                    select(v);
                    layerOffset = 0;
                    refreshEditorWidgets();
                }
            }));
        }

        Element sliderDrag;

        void addSlider() {
            apply();
            checkpoint();
            Element e = new Element();
            e.type = "slider";
            e.value = "";
            e.layerName = "슬라이더";
            e.page = currentPage;
            e.w = 120;
            e.h = 12;
            l.elements.add(e);
            select(e);
        }

        void refreshEditorWidgets() {
            rebuildWidgets();
        }

        double balance = Double.NaN;
        int balanceTicks;
        final Map<Integer, long[]> stockCache = new HashMap<>();
        int stockCursor;
        boolean marquee;
        double markX, markY, endX, endY;
        int markMode;
        int draftTicks;
        String clipboard = "";
        Element designClipboard;
        final Set<Element> group = new LinkedHashSet<>();

        public void tick() {
            if(inlineInput!=null)inlineInput.field.tick();
            if(personalVariables!=null&&++personalTicks%40==0)personalVariables.flush();
            if (preview) {
                long now = motionTime();
                sceneMotion.start(now);
                switch (sceneMotion.advance(now)) {
                    case SWITCH_PAGE -> { inlineInput=null;currentPage = sceneMotion.targetPage(); motionRuntime.clear(); }
                    case CLOSE -> { finishRuntimeClose(); return; }
                    default -> {}
                }
            }
            AddonClient.poll();
            if (!preview && !shownModules.equals(AddonClient.state()) && !drag && !resize && !marquee && directText == null && !(getFocused() instanceof EditBox)) {
                apply();
                rebuildWidgets();
            }
            if (!preview)
                windows.tick();
            layerAutoScroll();
            if (preview && parent == null) {
                dynamicClient.tick();
                quickTrade.tick();
                if (dynamicRefreshTicks > 0 && ++ dynamicAge >= dynamicRefreshTicks) {
                    dynamicAge = 0;
                    dynamicClient.request(false);
                }
                if (++ balanceTicks % 40 == 1 && shopEnabled())
                    ClientSync.balance(name);
                if (shopEnabled() && balanceTicks % 4 == 0 && !l.elements.isEmpty()) {
                    for (int k = 0; k < l.elements.size(); k++) {
                        int i = Math.floorMod(stockCursor++, l.elements.size());
                        Element e = l.elements.get(i);
                        if (visible(e) && e.type.equals("slot") && e.showStock && (e.personalLimit > 0 || e.globalLimit > 0)) {
                            ClientSync.stock(name, i);
                            break;
                        }
                    }
                }
            }
            if (!preview && tradeRoot == null && ++ draftTicks % 600 == 0 && dirty && workspaceRoot.equals(ClientWorkspace.root())) {
                try {
                    apply();
                    Path d = workspaceRoot.resolve("drafts");
                    Files.createDirectories(d);
                    Path t = Files.createTempFile(d, "draft", ".tmp");
                    var draft = G.toJsonTree(l).getAsJsonObject();
                    draft.addProperty("_cguiDraftRevision", l.editRevision);
                    Files.writeString(t, draft.toString());
                    Files.move(t, d.resolve(safe(name) + ".json"), StandardCopyOption.REPLACE_EXISTING);
                    status = "임시 저장 완료";
                } catch (Exception e) {
                    status = "임시 저장 실패";
                }
            }
        }

        int createTradePage() {
            if (l.elements.size() > 480) {
                status = "요소 한도";
                return 0;
            }
            int p = 1;
            int w = Math.max(1, cw()), h = Math.max(1, ch());
            int x = Math.max(0, (w - 240) / 2), y = Math.max(0, (h - 210) / 2);
            String[][] rows = {
                {
                    "text", "상품 거래", "0", "0", "220", "12", ""
                }, {
                    "slot", "minecraft:diamond", "0", "18", "32", "32", ""
                }, {
                    "text", "%product_name%", "40", "18", "190", "12", ""
                }, {
                    "text", "구매 %buy_price% / 판매 %sell_price%", "40", "32", "190", "12", ""
                }, {
                    "text", "공용 재고: %server_stock%", "0", "54", "230", "12", ""
                }, {
                    "text", "개인 한도: %personal_stock%", "0", "68", "230", "12", ""
                }, {
                    "text", "%stock_status%", "0", "82", "90", "12", ""
                }, {
                    "text", "%stock_gauge%", "94", "83", "136", "8", ""
                }, {
                    "button", "-", "0", "98", "36", "20", "trade:add:-1"
                }, {
                    "button", "%quantity%", "40", "98", "150", "20", "trade:input"
                }, {
                    "button", "+", "194", "98", "36", "20", "trade:add:1"
                }, {
                    "button", "1", "0", "122", "54", "20", "trade:set:1"
                }, {
                    "button", "16", "58", "122", "54", "20", "trade:set:16"
                }, {
                    "button", "32", "116", "122", "54", "20", "trade:set:32"
                }, {
                    "button", "64", "174", "122", "56", "20", "trade:set:64"
                }, {
                    "text", "잔액: %balance%", "0", "146", "230", "12", ""
                }, {
                    "button", "구매 %total_buy_price%", "0", "160", "112", "20", "trade:buy"
                }, {
                    "button", "판매 %total_sell_price%", "118", "160", "112", "20", "trade:sell"
                }, {
                    "button", "돌아가기", "0", "184", "230", "20", "trade:close"
                }
            };
            for (String[] r : rows) {
                Element e = new Element();
                e.page = p;
                e.type = r[0];
                e.value = r[1];
                e.x = x + Integer.parseInt(r[2]);
                e.y = y + Integer.parseInt(r[3]);
                e.w = Integer.parseInt(r[4]);
                e.h = Integer.parseInt(r[5]);
                e.command = r[6];
                e.layerName = r[1];
                l.elements.add(e);
            }
            dirty = true;
            return p;
        }

        Editor tradeRoot;
        int templateId;
        Element sampleProduct;

        int nextTemplate() {
            return Math.min(- 2, l.elements.stream().mapToInt(e -> Math.min(e.page, Math.min(e.tradePage, e.savedTradePage))).min().orElse(0) - 1);
        }

        void editTemplate(Element product, int id) {
            if (!shopEnabled())
                return;
            apply();
            Layout sub = new Layout();
            sub.canvasW = l.canvasW;
            sub.responsive=l.responsive==null?new ResponsiveLayout.Settings():l.responsive.clean();
            sub.canvasH = l.canvasH;
            sub.economy = l.economy;
            for (Element e : l.elements)
                if (e.page == id) {
                    Element c = G.fromJson(G.toJson(e), Element.class);
                    c.page = 1;
                    sub.elements.add(c);
                }
            Editor child = new Editor(name, sub, false, false);
            child.tradeRoot = this;
            child.templateId = id;
            child.sampleProduct = product != null ? product : l.elements.stream().filter(e -> e.page >= 0 && e.type.equals("slot")).findFirst().orElse(null);
            if (sub.elements.isEmpty()) {
                child.createTradePage();
            }
            minecraft.setScreen(child);
        }

        Element iconSource(Element e) {
            return tradeRoot != null && sampleProduct != null && e.tradeIconMode.equals("auto") ? sampleProduct : e;
        }

        void chooseSample() {
            if (tradeRoot == null)
                return;
            var products = tradeRoot.l.elements.stream().filter(e -> e.page >= 0 && e.type.equals("slot")).toList();
            if (products.isEmpty())
                return;
            sampleProduct = products.get((products.indexOf(sampleProduct) + 1) % products.size());
            status = "미리보기 상품: " + sampleProduct.value;
        }

        void saveTemplate() {
            apply();
            if (tradeRoot == null)
                return;
            long count = tradeRoot.l.elements.stream().filter(e -> e.page != templateId).count() + l.elements.size();
            if (count > 500) {
                dirty = true;
                status = "요소 최대 500개";
                return;
            }
            tradeRoot.checkpoint();
            tradeRoot.l.elements.removeIf(e -> e.page == templateId);
            for (Element e : l.elements) {
                Element c = G.fromJson(G.toJson(e), Element.class);
                c.page = templateId;
                c.buy = false;
                c.sell = false;
                c.tradePage = 0;
                tradeRoot.l.elements.add(c);
            }
            dirty = false;
            tradeRoot.dirty = true;
            status = "거래창 적용 완료 / 상점 저장 필요";
        }

        void previewEditor() {
            apply();
            if (tradeRoot != null) {
                if (!shopEnabled())
                    return;
                Layout copy = G.fromJson(G.toJson(tradeRoot.l), Layout.class);
                copy.elements.removeIf(e -> e.page == templateId);
                for (Element e : l.elements) {
                    Element c = G.fromJson(G.toJson(e), Element.class);
                    c.page = templateId;
                    copy.elements.add(c);
                }
                Element sample = sampleProduct == null ? new Element() : G.fromJson(G.toJson(sampleProduct), Element.class);
                sample.type = "slot";
                if (sampleProduct == null) {
                    sample.value = "minecraft:diamond";
                    sample.buy = true;
                    sample.sell = true;
                    sample.globalLimit = 128;
                    sample.personalLimit = 32;
                }
                sample.tradePage = templateId;
                sample.builtinTrade = false;
                Editor v = new Editor(name, copy, true);
                v.parent = this;
                minecraft.setScreen(new Trade(v, sample));
                return;
            }
            Layout ready = G.fromJson(G.toJson(l), Layout.class);
            ready.bindingSamples.putAll(l.bindingSamples);
            if (DynamicLayout.hasConfigured(l))
                DynamicLayout.expand(ready, true, a -> G.fromJson(G.toJson(a), Element.class));
            Editor v = new Editor(name, ready, true);
            v.parent = this;
            v.currentPage = currentPage;
            minecraft.setScreen(v);
        }

        void duplicatePage() {
            apply();
            migrateFolders();
            if (l.pages >= 100)
                return;
            var items = l.elements.stream().filter(a -> a.page == currentPage).toList();
            if (l.elements.size() + items.size() > 500) {
                status = "요소 최대 500개";
                return;
            }
            checkpoint();
            int old = currentPage;
            currentPage = ++ l.pages;
            Map<String, String> ids = new HashMap<>();
            for (Element a : items)
                ids.put(a.mediaId, UUID.randomUUID().toString());
            Map<String, String> folders = new HashMap<>();
            var pageFolders = l.folders.stream().filter(f -> f.page == old).toList();
            for (Folder f : pageFolders)
                folders.put(f.id, UUID.randomUUID().toString());
            for (Folder f : pageFolders) {
                Folder c = G.fromJson(G.toJson(f), Folder.class);
                c.id = folders.get(f.id);
                c.parent = folders.getOrDefault(f.parent, "");
                c.page = currentPage;
                l.folders.add(c);
            }
            for (Element a : items) {
                Element c = G.fromJson(G.toJson(a), Element.class);
                c.mediaId = ids.get(a.mediaId);
                c.mediaTarget = remapTargets(c.mediaTarget, ids);
                if(c.quickTarget!=null)c.quickTarget=ids.getOrDefault(c.quickTarget,c.quickTarget);
                TimelineMotion.remap(c.timeline, ids);
                ClickSequences.remap(c,ids);
                ClickSequences.pageChanged(c,old,currentPage,false);
                ResponsiveLayout.remap(c.anchor,ids);
                if (!c.layerGroup.isBlank())
                    c.layerGroup = folders.computeIfAbsent(c.layerGroup, k -> UUID.randomUUID().toString());
                if (!c.dynamicTemplate.isBlank()) {
                    c.dynamicTemplate = folders.getOrDefault(c.dynamicTemplate, "");
                    if (c.dynamicTemplate.isBlank())
                        c.dynamicSource = "";
                }
                c.page = currentPage;
                if (c.targetPage == old)
                    c.targetPage = currentPage;
                c.stockId = "";
                l.elements.add(c);
            }
            select(null);
        }

        void copySelection() {
            apply();
            if (selected != null)
                clipboard = G.toJson(group.isEmpty() ? List.of(selected) : new ArrayList<>(group));
        }

        void openPalette(){
            apply();if(selected==null){status="요소를 먼저 선택하세요";return;}
            minecraft.setScreen(new PalettePanel(this));
        }

        void copyDesign(){
            apply();if(selected==null){status="요소를 선택하세요";return;}
            designClipboard=G.fromJson(G.toJson(selected),Element.class);status="디자인 복사 완료";
        }

        void pasteDesign(){
            if(designClipboard==null){status="먼저 디자인을 복사하세요";return;}
            apply();
            var targets=(group.isEmpty()?(selected==null?List.<Element>of():List.of(selected)):new ArrayList<>(group))
                .stream().filter(a->!a.locked&&DesignClipboard.compatible(designClipboard,a)).toList();
            if(targets.isEmpty()){status="같은 종류의 잠금 해제 요소를 선택하세요";return;}
            checkpoint();
            for(Element a:targets)DesignClipboard.paste(designClipboard,a);
            refreshSelection(selected);status=targets.size()+"개 디자인 적용";
        }

        void pasteSelection() {
            if (clipboard.isBlank())
                return;
            apply();
            Element[] items = G.fromJson(clipboard, Element[].class);
            if (l.elements.size() + items.length > 500)
                return;
            checkpoint();
            select(null);
            Map<String, String> ids = new HashMap<>();
            for (Element a : items)
                ids.put(a.mediaId, UUID.randomUUID().toString());
            Map<String, String> groupIds = new HashMap<>();
            for (Element a : items) {
                if (!a.layerGroup.isBlank())
                    a.layerGroup = groupIds.computeIfAbsent(a.layerGroup, k -> UUID.randomUUID().toString());
                a.mediaId = ids.get(a.mediaId);
                a.mediaTarget = remapTargets(a.mediaTarget, ids);
                if(a.quickTarget!=null)a.quickTarget=ids.getOrDefault(a.quickTarget,a.quickTarget);
                TimelineMotion.remap(a.timeline, ids);
                ClickSequences.remap(a,ids);
                ResponsiveLayout.remap(a.anchor,ids);
                a.stockId = "";
                a.dynamicSource = "";
                a.dynamicTemplate = "";
                a.page = currentPage;
                a.x += 8;
                a.y += 8;
                l.elements.add(a);
                group.add(a);
                selected = a;
            }
            refreshSelection(selected);
        }

        void recoverDraft() {
            if (tradeRoot != null)
                return;
            Path p = ClientWorkspace.root().resolve("drafts").resolve(safe(name) + ".json");
            if (!Files.isRegularFile(p)) {
                status = "임시 저장본 없음";
                return;
            }
            minecraft.setScreen(new StudioConfirm(ok -> {
                if (ok)
                    try {
                        var json = com.google.gson.JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                        if (!json.has("_cguiDraftRevision") || !Objects.equals(l.editRevision, json.get("_cguiDraftRevision").getAsString()))
                            throw new IOException("서버 버전이 다른 임시 저장본 · /cgui draftcopy 로 새 이름에 복사");
                        Layout a = G.fromJson(json, Layout.class);
                        if (a == null || a.elements == null || a.pages < 1 || a.pages > 100 || a.elements.size() > 500)
                            throw new IOException();
                        checkpoint();
                        l.elements = a.elements;
                        l.folders = a.folders;
                        l.pages = a.pages;
                        l.apiDefaultSource = Objects.toString(a.apiDefaultSource, "");
                        l.shopProducts = new ArrayList<>(ShopCatalog.sanitize(a.shopProducts));
            l.variableDefaults = GuiVariables.sanitize(a.variableDefaults);
            l.variablePersistent=new ArrayList<>(GuiVariables.persistent(a.variablePersistent,l.variableDefaults));
            l.variableStorageId=a.variableStorageId;
                        l.quests = new ArrayList<>(QuestCatalog.sanitize(a.quests));
                        l.economy = a.economy;
                        l.confirmExit = a.confirmExit;
                        l.backgrounds = a.backgrounds;
                        l.runtimeCanvas = a.runtimeCanvas == null ? new RuntimeCanvas.Settings() : a.runtimeCanvas;
                        l.responsive=a.responsive==null?new ResponsiveLayout.Settings():a.responsive.clean();
                        l.notice = NoticeStyle.from(a.notice);
                        l.motionPreset = a.motionPreset == null ? null : a.motionPreset.sanitized();
                        l.sceneMotion = SceneMotion.clean(a.sceneMotion);
                        currentPage = Math.min(currentPage, l.pages);
                        select(null);
                    } catch (Exception e) {
                        status = "복구 실패: " + e.getMessage();
                    }
                minecraft.setScreen(this);
            }, Component.literal("임시 저장 복구"), Component.literal("현재 편집 내용을 임시 저장본으로 교체할까요?\n복구 후 Ctrl+Z로 이전 작업을 되돌릴 수 있습니다."), "임시 저장 복구", "현재 작업 유지"));
        }

        String balanceText() {
            return Double.isFinite(balance) ? String.format(java.util.Locale.US, "%,.2f", balance).replaceAll("\\.00$",
                "") : "--";
        }

        int currentPage = 1;

        boolean visible(Element a) {
            return (!preview || !VisibilityRuntime.hidden(a) && !a.dynamicTemplateHidden) && (preview || !a.editorHidden) && (a.page == 0 || a.page == currentPage);
        }

        final String name;
        final java.nio.file.Path workspaceRoot;
        final String workspaceLabel;
        final Layout l;
        final GuiVariables.Bank variables;
        InlineInput inlineInput;
        boolean captureThumbnail;
        PersonalVariables personalVariables;
        int personalTicks;
        final boolean preview;
        final RuntimeCanvas runtimeView;
        final ResponsiveRuntime responsiveRuntime=new ResponsiveRuntime();
        final ResponsiveLayout.Settings responsiveConfig;
        final MotionRuntime motionRuntime = new MotionRuntime();
        final SceneMotion.Player sceneMotion;
        static long motionTime() { return System.nanoTime() / 1_000_000L; }
        Element selected;
        EditBox value, command;
        EditBox[] geometry = new EditBox[4];
        boolean drag, resize;
        double resizeRatio;
        double lastX, lastY;
        String status = "";
        final Map<String, ResourceLocation> textures = new HashMap<>();

        Editor(String n, Layout l, boolean p) {
            this(n, l, p, true);
        }

        Editor(String n, Layout l, boolean p, boolean migrate) {
            super(Component.literal(n));
            name = n;
            workspaceRoot = ClientWorkspace.root();
            workspaceLabel = Minecraft.getInstance().getSingleplayerServer() != null ? "개인 월드" : "서버 공동 작업";
            this.l = l;
            variables=new GuiVariables.Bank(l.variableDefaults);
            preview = p;
            sceneMotion = new SceneMotion.Player(l.sceneMotion);
            runtimeView = new RuntimeCanvas(l.runtimeCanvas);
            responsiveConfig=l.responsive==null?new ResponsiveLayout.Settings():l.responsive.clean();
            if (migrate)
                migrateTemplates(l);
            if (p)
                dynamicRefreshTicks = 20 * DynamicLayout.refreshSeconds(l);
        }

        static void migrateTemplates(Layout l) {
            TreeSet<Integer> old = new TreeSet<>();
            for (Element e : l.elements)
                if (e.page > 0 && !e.dynamicTemplateHidden && e.command.startsWith("trade:"))
                    old.add(e.page);
            if (old.isEmpty())
                return;
            Map<Integer, Integer> map = new HashMap<>();
            int next = Math.min(- 2, l.elements.stream().mapToInt(e -> e.page).min().orElse(0) - 1);
            for (int p : old)
                map.put(p, next--);
            for (Element e : l.elements) {
                int p = e.page;
                if (map.containsKey(p))
                    e.page = map.get(p);
                else if (p > 0)
                    e.page = p - old.headSet(p).size();
                if (map.containsKey(e.tradePage))
                    e.tradePage = map.get(e.tradePage);
                if (e.targetPage > 0) {
                    int t = e.targetPage;
                    e.targetPage = map.containsKey(t) ? 0 : t - old.headSet(t).size();
                }
            }
            for (Folder f : l.folders) {
                if (map.containsKey(f.page))
                    f.page = map.get(f.page);
                else if (f.page > 0)
                    f.page -= old.headSet(f.page).size();
            }
            l.pages = Math.max(1, l.pages - old.size());
        }

        @Override
        boolean scaleUi() {
            return !preview;
        }

        int cw() {
            return l.canvasW > 0 ? l.canvasW : Math.max(1, width - 300);
        }

        int ch() {
            return l.canvasH > 0 ? l.canvasH : Math.max(1, height - 56);
        }

        double zoom = 1, panX = 0, panY = 0;
        boolean panning;
        int panButton;
        double carryX, carryY;

        double baseScale() {
            int w = minecraft.getWindow().getGuiScaledWidth(), h = minecraft.getWindow().getGuiScaledHeight();
            return ResponsiveLayout.scale(preview?responsiveConfig.mode:"legacy",w,h,cw(),ch()) / uiFactor;
        }

        void prepareResponsive(){
            if(!preview)return;
            var blocks=scrollScene.blocks(l,currentPage);
            double base=baseScale();
            responsiveRuntime.prepare(blocks,width/base-cw(),height/base-ch());
            scrollScene.placement=responsiveRuntime::shift;
            scrollScene.sizing=responsiveRuntime::size;
        }

        double scale() {
            return baseScale() * (preview ? runtimeView.zoom : zoom);
        }

        int bx() {
            return (int) Math.round((width - cw() * scale()) / 2 + (preview ? runtimeView.x * baseScale() : panX));
        }

        int by() {
            return (int) Math.round((height - ch() * scale()) / 2 + (preview ? runtimeView.y * baseScale() : panY));
        }

        int rulerTop() {
            return wideDock() ? 18 : 28;
        }

        int rulerLeft() {
            return wideDock() ? toolSize() + 8 : 100;
        }

        int canvasLeft() {
            return cleanView ? 0 : rulerLeft() + (prefs.rulers ? 12 : 0);
        }

        int canvasRight() {
            return cleanView ? width : panelX();
        }

        int canvasTop() {
            return cleanView ? 0 : (prefs.rulers ? rulerTop() + 9 : 28);
        }

        int canvasBottom() {
            return cleanView ? height : wideDock() ? height - 40 : height - 16;
        }

        boolean inCanvas(double x, double y) {
            return x >= canvasLeft() && x < canvasRight() && y >= canvasTop() && y < canvasBottom();
        }

        int guideAxis = - 1, guideIndex = - 1;
        int guideValue;

        ArrayList<Integer> guideList(int axis) {
            return axis == 0 ? l.verticalGuides : l.horizontalGuides;
        }

        int guideCoord(int axis, double x, double y) {
            return (int) Math.round(axis == 0 ? (x - bx()) / scale() : (y - by()) / scale());
        }

        boolean rulerClick(double x, double y, int b) {
            if (preview || cleanView || !prefs.rulers)
                return false;
            int axis = y >= rulerTop() && y < canvasTop() && x >= canvasLeft() && x < canvasRight() ? 0 : x >= rulerLeft() && x < canvasLeft() && y >= canvasTop()
                && y < canvasBottom() ? 1 : - 1;
            if (axis < 0)
                return false;
            int v = guideCoord(axis, x, y);
            var list = guideList(axis);
            int near = - 1;
            double best = 6;
            for (int i = 0; i < list.size(); i++) {
                double d = Math.abs(list.get(i) - v) * scale();
                if (d < best) {
                    best = d;
                    near = i;
                }
            }
            if (b == 1) {
                if (near >= 0) {
                    checkpoint();
                    list.remove(near);
                }
                return true;
            }
            if (b == 0) {
                guideAxis = axis;
                guideIndex = near;
                guideValue = v;
                prefs.customGuides = true;
                savePrefs();
            }
            return true;
        }

        void drawUserGuides(GuiGraphics g) {
            if (cleanView || !prefs.customGuides)
                return;
            for (int a = 0; a < 2; a++) {
                var list = guideList(a);
                for (int i = 0; i < list.size(); i++) {
                    if (a == guideAxis && i == guideIndex)
                        continue;
                    drawUserGuide(g, a, list.get(i), 0xff5bc7da);
                }
            }
            if (guideAxis >= 0)
                drawUserGuide(g, guideAxis, guideValue, 0xffa0efff);
        }

        void drawUserGuide(GuiGraphics g, int a, int v, int c) {
            if (a == 0) {
                int x = sgX(v);
                g.fill(x, canvasTop(), x + 1, canvasBottom(), c);
            } else {
                int y = sgY(v);
                g.fill(canvasLeft(), y, canvasRight(), y + 1, c);
            }
        }

        void drawRulers(GuiGraphics g) {
            if (cleanView || !prefs.rulers)
                return;
            int left = canvasLeft(), top = canvasTop(), right = canvasRight(), bottom = canvasBottom();
            if (right <= left || bottom <= top)
                return;
            g.fill(rulerLeft(), rulerTop(), right, top, 0xff303640);
            g.fill(rulerLeft(), top, left, bottom, 0xff303640);
            g.fill(rulerLeft(), rulerTop(), left, top, 0xff3b4654);
            g.fill(left - 1, top - 1, right, top, 0xff526174);
            g.fill(left - 1, top, left, bottom, 0xff526174);
            int step = 1;
            while (step * scale() < 48 && step < 100000)
                step *= 2;
            for (int a = 0; a < 2; a++) {
                int lo = a == 0 ? left : top, hi = a == 0 ? right : bottom;
                double origin = a == 0 ? bx() : by();
                int first = (int) Math.floor((lo - origin) / scale() / step) * step;
                scaledScissor(g, a == 0 ? left : rulerLeft(), a == 0 ? rulerTop() : top, a == 0 ? right : left, a == 0 ? top : bottom);
                for (int v = first; v * scale() + origin < hi; v += step) {
                    int q = (int) Math.round(origin + v * scale());
                    if (a == 0)
                        g.fill(q, top - 3, q + 1, top, 0xff8291a3);
                    else
                        g.fill(left - 3, q, left, q + 1, 0xff8291a3);
                    g.pose().pushPose();
                    g.pose().translate(a == 0 ? q + 2 : rulerLeft() + 1, a == 0 ? rulerTop() + 1 : q + 2, 0);
                    if (a == 1)
                        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90));
                    g.pose().scale(.65f, .65f, 1);
                    g.drawString(font, "" + v, 0, a == 1 ? - 8 : 0, 0xffc2cbd7, false);
                    g.pose().popPose();
                    for (int j = 1; j < 4; j++) {
                        int t = (int) Math.round(origin + (v + step * j / 4.0) * scale());
                        if (a == 0)
                            g.fill(t, top - 2, t + 1, top, 0xff596575);
                        else
                            g.fill(left - 2, t, left, t + 1, 0xff596575);
                    }
                }
                g.disableScissor();
            }
        }

        void clearUserGuides() {
            if (l.verticalGuides.isEmpty() && l.horizontalGuides.isEmpty())
                return;
            checkpoint();
            l.verticalGuides.clear();
            l.horizontalGuides.clear();
        }

        void zoomAt(double next, double x, double y) {
            if (preview || drag || marquee || panning)
                return;
            double lx = (x - bx()) / scale(), ly = (y - by()) / scale();
            zoom = Math.max(.25, Math.min(3, next));
            panX = x - lx * scale() - (width - cw() * scale()) / 2;
            panY = y - ly * scale() - (height - ch() * scale()) / 2;
        }

        void zoomCenter(double next) {
            zoomAt(next, (canvasLeft() + canvasRight()) / 2.0, (canvasTop() + canvasBottom()) / 2.0);
        }

        void resetCanvas() {
            zoom = 1;
            panX = panY = 0;
        }

        void focusCanvas() {
            if (selected == null)
                return;
            panX = (canvasLeft() + canvasRight()) / 2.0 - (selected.x + selected.w / 2.0) * scale() - (width - cw() * scale()) / 2;
            panY = (canvasTop() + canvasBottom()) / 2.0 - (selected.y + selected.h / 2.0) * scale() - (height - ch() * scale()) / 2;
        }

        int zoomX() {
            return canvasRight() - 106;
        }

        boolean zoomBar() {
            return !preview && !cleanView && wideDock() && zoomX() > pageBarX() + 230;
        }

        void zoomInput() {
            apply();
            minecraft.setScreen(new ZoomInput(this));
        }

        void drawZoom(GuiGraphics g) {
            if (!zoomBar())
                return;
            int x = zoomX(), y = height - 25;
            g.fill(x, y, x + 102, y + 20, 0xff343941);
            g.renderOutline(x, y, 102, 20, 0xff596675);
            g.drawCenteredString(font, "−", x + 12, y + 6, 0xffe4e8ef);
            g.drawCenteredString(font, Math.round(zoom * 100) + "%", x + 51, y + 6, 0xffe4e8ef);
            g.drawCenteredString(font, "+", x + 90, y + 6, 0xffe4e8ef);
        }

        void inspectLayout(){
            if(tradeRoot!=null){status="일반 GUI 편집기에서 사용하세요";return;}
            apply();minecraft.setScreen(new DiagnosticsScreen(this,LayoutDiagnostics.inspect(l),null));
        }

        void persist(){persist(null);}
        void persist(Runnable after){
            if(tradeRoot!=null){saveTemplate();if(!dirty&&after!=null)after.run();return;}
            apply();
            var issues=LayoutDiagnostics.inspect(l);
            if(!issues.isEmpty()){
                minecraft.setScreen(new DiagnosticsScreen(this,issues,()->persistChecked(after)));
                return;
            }
            persistChecked(after);
        }
        void persistChecked(Runnable after){
            try {
                if (ClientSync.publishing.get()) throw new IOException("서버 저장 진행 중");
                if (!workspaceRoot.equals(ClientWorkspace.root())) throw new IOException("작업 공간이 변경되었습니다. GUI를 다시 열어주세요.");
                save(name,l);
                dirty=false;
                ClientSync.publish(name, l.editRevision, (ok, value) -> {
                    if (ok) {
                        l.editRevision = value;
                        status = "공유 원본 저장 완료";
                        if(after!=null && Minecraft.getInstance().screen == this && !dirty)after.run();
                    } else {
                        status = "서버 저장 실패 · 로컬 파일 유지: " + value;
                        dirty = true;
                        var player = Minecraft.getInstance().player;
                        if (player != null) player.displayClientMessage(Component.literal(status),false);
                    }
                });
                status="로컬 저장 완료 · 공유 원본 서버 저장 중";
            }catch(Exception e){status=e.getMessage();dirty=true;}
        }

        boolean dirty, cleanView, workspace = !prefs.background.equals("game");
        Editor parent;
        final Deque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
        final Map<Element, int[]> transformStart = new LinkedHashMap<>();
        int handleX, handleY, rotationDelta;
        boolean transformRecorded;
        double startMouseX, startMouseY;
        int[] startBounds;

        int[] transformBounds() {
            int x = Integer.MAX_VALUE, y = Integer.MAX_VALUE, r = Integer.MIN_VALUE, b = Integer.MIN_VALUE;
            for (Element e : group) {
                if (e.locked || !visible(e) || folderRow(e))
                    continue;
                x = Math.min(x, e.x);
                y = Math.min(y, e.y);
                r = Math.max(r, e.x + e.w);
                b = Math.max(b, e.y + e.h);
            }
            return x == Integer.MAX_VALUE ? null : new int[] {
                x, y, Math.max(1, r - x), Math.max(1, b - y)
            };
        }

        final ArrayList<double[]> snapTargets = new ArrayList<>();
        double[] snapOrigin, snapMoving;
        double guideX = Double.NaN, guideY = Double.NaN;

        double[] visualBounds(int x, int y, int w, int h, int angle) {
            double a = Math.toRadians(angle), c = Math.abs(Math.cos(a)), d = Math.abs(Math.sin(a)), rw = w * c + h * d, rh = w * d + h * c;
            return new double[] {
                x + (w - rw) / 2, y + (h - rh) / 2, x + (w + rw) / 2, y + (h + rh) / 2
            };
        }

        void cacheSnap() {
            snapTargets.clear();
            snapOrigin = null;
            snapMoving = null;
            guideX = guideY = Double.NaN;
            for (int[] v : transformStart.values()) {
                double[] b = visualBounds(v[0], v[1], v[2], v[3], v[5]);
                if (snapOrigin == null)
                    snapOrigin = b;
                else {
                    snapOrigin[0] = Math.min(snapOrigin[0], b[0]);
                    snapOrigin[1] = Math.min(snapOrigin[1], b[1]);
                    snapOrigin[2] = Math.max(snapOrigin[2], b[2]);
                    snapOrigin[3] = Math.max(snapOrigin[3], b[3]);
                }
            }
            for (Element e : l.elements)
                if (visible(e) && !transformStart.containsKey(e))
                    snapTargets.add(visualBounds(e.x, e.y, e.w, e.h, e.rotation));
        }

        double anchor(double[] b, int axis, int k) {
            return k == 0 ? b[axis] : k == 2 ? b[axis + 2] : (b[axis] + b[axis + 2]) / 2;
        }

        double[] snapMove(double dx, double dy) {
            guideX = guideY = Double.NaN;
            if (snapOrigin == null)
                return new double[] {
                    dx, dy
                };
            double[] b = {
                snapOrigin[0] + dx, snapOrigin[1] + dy, snapOrigin[2] + dx, snapOrigin[3] + dy
            };
            if (prefs.smartSnap && !hasControlDown()) {
                double limit = Math.max(2, Math.min(12, prefs.snapDistance)) / scale();
                double[] best = {
                    limit + 1e-6, limit + 1e-6
                }, offset = {
                    0, 0
                }, line = {
                    Double.NaN, Double.NaN
                };
                for (double[] t : snapTargets)
                    for (int a = 0; a < 2; a++)
                        for (int i = 0; i < 3; i++)
                            for (int j = 0; j < 3; j++) {
                                double target = anchor(t, a, j), delta = target - anchor(b, a, i);
                                if (Math.abs(delta) < best[a]) {
                                    best[a] = Math.abs(delta);
                                    offset[a] = delta;
                                    line[a] = target;
                                }
                            }
                for (int a = 0; a < 2; a++) {
                    double target = (a == 0 ? cw() : ch()) / 2.0, delta = target - anchor(b, a, 1);
                    if (Math.abs(delta) < best[a]) {
                        best[a] = Math.abs(delta);
                        offset[a] = delta;
                        line[a] = target;
                    }
                }
                if (prefs.customGuides)
                    for (int a = 0; a < 2; a++)
                        for (int target : guideList(a))
                            for (int i = 0; i < 3; i++) {
                                double delta = target - anchor(b, a, i);
                                if (Math.abs(delta) < best[a]) {
                                    best[a] = Math.abs(delta);
                                    offset[a] = delta;
                                    line[a] = target;
                                }
                            }
                dx += offset[0];
                dy += offset[1];
                guideX = line[0];
                guideY = line[1];
            }
            snapMoving = new double[] {
                snapOrigin[0] + dx, snapOrigin[1] + dy, snapOrigin[2] + dx, snapOrigin[3] + dy
            };
            return new double[] {
                dx, dy
            };
        }

        int sgX(double x) {
            return (int) Math.round(bx() + x * scale());
        }

        int sgY(double y) {
            return (int) Math.round(by() + y * scale());
        }

        void gapLabel(GuiGraphics g, int x, int y, double distance) {
            String label = Math.round(distance) + " px";
            int w = font.width(label) + 8;
            EditorTheme.rounded(g, x - w / 2, y - 7, w, 14, 4, 0xee77365f);
            g.drawString(font, label, x - w / 2 + 4, y - 4, 0xffffffff, false);
        }

        void drawSmartGuides(GuiGraphics g) {
            if (!drag || !transformRecorded || handleX != 0 || handleY != 0 || snapOrigin == null || snapMoving == null || cleanView)
                return;
            if (prefs.dragGhost) {
                int x = sgX(snapOrigin[0]), y = sgY(snapOrigin[1]), r = sgX(snapOrigin[2]), b = sgY(snapOrigin[3]);
                g.renderOutline(x, y, Math.max(1, r - x), Math.max(1, b - y), 0x668ba8c8);
            }
            if (!prefs.smartSnap || hasControlDown())
                return;
            int color = 0xffed76bd;
            if (Double.isFinite(guideX)) {
                int x = sgX(guideX);
                g.fill(x, canvasTop(), x + 1, canvasBottom(), color);
            }
            if (Double.isFinite(guideY)) {
                int y = sgY(guideY);
                g.fill(canvasLeft(), y, canvasRight(), y + 1, color);
            }
            double[] m = snapMoving;
            for (int a = 0; a < 2; a++) {
                double before = Double.POSITIVE_INFINITY, after = Double.POSITIVE_INFINITY;
                for (double[] t : snapTargets) {
                    int other = 1 - a;
                    if (t[other + 2] <= m[other] || t[other] >= m[other + 2])
                        continue;
                    if (t[a + 2] <= m[a])
                        before = Math.min(before, m[a] - t[a + 2]);
                    if (t[a] >= m[a + 2])
                        after = Math.min(after, t[a] - m[a + 2]);
                }
                boolean equal = Double.isFinite(before) && Double.isFinite(after) && Math.abs(before - after) <= 1;
                int ink = equal ? 0xff80e0b4 : color;
                for (int side = 0; side < 2; side++) {
                    double gap = side == 0 ? before : after;
                    if (!Double.isFinite(gap) || gap <= 0)
                        continue;
                    double edge = m[a + side * 2], end = edge + (side == 0 ? -gap : gap);
                    if (a == 0) {
                        int x = sgX(Math.min(edge, end)), r = sgX(Math.max(edge, end)), y = sgY((m[1] + m[3]) / 2);
                        g.fill(x, y, r, y + 1, ink);
                        g.fill(x, y - 3, x + 1, y + 4, ink);
                        g.fill(r, y - 3, r + 1, y + 4, ink);
                        gapLabel(g, (x + r) / 2, y - 10, gap);
                    } else {
                        int y = sgY(Math.min(edge, end)), b = sgY(Math.max(edge, end)), x = sgX((m[0] + m[2]) / 2);
                        g.fill(x, y, x + 1, b, ink);
                        g.fill(x - 3, y, x + 4, y + 1, ink);
                        g.fill(x - 3, b, x + 4, b + 1, ink);
                        gapLabel(g, x + 23, (y + b) / 2, gap);
                    }
                }
            }
        }

        void beginTransform(double x, double y, int hx, int hy) {
            transformStart.clear();
            for (Element e : group)
                if (!e.locked && visible(e) && !folderRow(e))
                    transformStart.put(e, new int[] {
                        e.x, e.y, e.w, e.h, e.textScale, e.rotation
                    });
            startBounds = transformBounds();
            cacheSnap();
            startMouseX = x;
            startMouseY = y;
            handleX = hx;
            handleY = hy;
            rotationDelta = 0;
            transformRecorded = false;
            drag = startBounds != null;
            setFocused(null);
        }

        boolean hitTransform(double x, double y) {
            int[] q = transformBounds();
            if (q == null || !inCanvas(x, y) || hasControlDown())
                return false;
            double cx = bx() + (q[0] + q[2] / 2.0) * scale(), cy = by() + (q[1] + q[3] / 2.0) * scale();
            int angle = selectionAngle();
            double rawX = x, rawY = y;
            double[] mouse = rotatePoint(x, y, cx, cy, -angle);
            double top = by() + q[1] * scale();
            if (group.stream().noneMatch(ScrollScene::isScroll) && Math.hypot(mouse[0] - cx, mouse[1] - (top - 19)) <= 7) {
                apply();
                beginTransform(x, y, 2, 2);
                return true;
            }
            x = mouse[0];
            y = mouse[1];
            for (int hx = - 1; hx <= 1; hx++)
                for (int hy = - 1; hy <= 1; hy++) {
                    if (hx == 0 && hy == 0)
                        continue;
                    double px = bx() + (q[0] + q[2] * (hx + 1) / 2.0) * scale(), py = by() + (q[1] + q[3] * (hy + 1) / 2.0) * scale();
                    if (Math.abs(x - px) <= 4 && Math.abs(y - py) <= 4) {
                        apply();
                        beginTransform(rawX, rawY, hx, hy);
                        return true;
                    }
                }
            return false;
        }

        int selectionAngle() {
            return group.size() == 1 && !ScrollScene.isScroll(group.iterator().next()) ? group.iterator().next().rotation : 0;
        }

        void moveTransform(double x, double y) {
            if (startBounds == null)
                return;
            double dx = (x - startMouseX) / scale(), dy = (y - startMouseY) / scale();
            if (!transformRecorded && Math.abs(dx) < 0.5 && Math.abs(dy) < 0.5)
                return;
            int[] q = startBounds;
            if (handleX == 2 && handleY == 2) {
                double cx = q[0] + q[2] / 2.0, cy = q[1] + q[3] / 2.0, px = bx() + cx * scale(), py = by() + cy * scale();
                double delta = Math.toDegrees(Math.atan2(y - py, x - px) - Math.atan2(startMouseY - py, startMouseX - px));
                if (hasShiftDown())
                    delta = Math.round(delta / 15) * 15;
                rotationDelta = normAngle(delta);
                if (!transformRecorded) {
                    checkpoint();
                    transformRecorded = true;
                }
                for (var entry : transformStart.entrySet()) {
                    Element e = entry.getKey();
                    int[] v = entry.getValue();
                    double[] p = rotatePoint(v[0] + v[2] / 2.0, v[1] + v[3] / 2.0, cx, cy, delta);
                    e.x = (int) Math.round(p[0] - v[2] / 2.0);
                    e.y = (int) Math.round(p[1] - v[3] / 2.0);
                    e.rotation = normAngle(v[5] + delta);
                }
                return;
            }
            boolean sizing = handleX != 0 || handleY != 0;
            if (!sizing) {
                double[] snapped = snapMove(dx, dy);
                dx = snapped[0];
                dy = snapped[1];
            }
            double sx = 1, sy = 1, nx = q[0] + dx, ny = q[1] + dy;
            if (sizing) {
                if (transformStart.size() == 1) {
                    double[] d = rotatePoint(dx, dy, 0, 0, transformStart.values().iterator().next()[5] * - 1);
                    dx = d[0];
                    dy = d[1];
                }
                boolean center = hasAltDown();
                double m = center ? 2 : 1;
                sx = handleX == 0 ? 1 : Math.max(1.0 / q[2], 1 + handleX * dx * m / q[2]);
                sy = handleY == 0 ? 1 : Math.max(1.0 / q[3], 1 + handleY * dy * m / q[3]);
                double maxX = Double.MAX_VALUE, maxY = Double.MAX_VALUE;
                for (int[] v : transformStart.values()) {
                    maxX = Math.min(maxX, 4096.0 / v[2]);
                    maxY = Math.min(maxY, 4096.0 / v[3]);
                }
                if (hasShiftDown()) {
                    double k = handleX == 0 ? sy : handleY == 0 ? sx : Math.abs(sx - 1) >= Math.abs(sy - 1) ? sx : sy;
                    sx = sy = Math.min(k, Math.min(maxX, maxY));
                } else {
                    sx = Math.min(sx, maxX);
                    sy = Math.min(sy, maxY);
                }
                nx = q[0] + q[2] * (1 - sx) * (center || handleX == 0 ? .5 : handleX < 0 ? 1 : 0);
                ny = q[1] + q[3] * (1 - sy) * (center || handleY == 0 ? .5 : handleY < 0 ? 1 : 0);
            }
            if (!transformRecorded) {
                checkpoint();
                transformRecorded = true;
            }
            for (var entry : transformStart.entrySet()) {
                Element e = entry.getKey();
                int[] v = entry.getValue();
                e.x = (int) Math.round(nx + (v[0] - q[0]) * sx);
                e.y = (int) Math.round(ny + (v[1] - q[1]) * sy);
                e.w = Math.max(1, (int) Math.round(v[2] * sx));
                e.h = Math.max(1, (int) Math.round(v[3] * sy));
                if (sizing && transformStart.size() == 1 && v[5] != 0) {
                    double[] c = rotatePoint(e.x + e.w / 2.0, e.y + e.h / 2.0, v[0] + v[2] / 2.0, v[1] + v[3] / 2.0, v[5]);
                    e.x = (int) Math.round(c[0] - e.w / 2.0);
                    e.y = (int) Math.round(c[1] - e.h / 2.0);
                }
                if (sizing && e.type.equals("text") && e.textResize)
                    e.textScale = Math.max(10, Math.min(800, (int) Math.round(v[4] * sy)));
            }
        }

        void drawTransform(GuiGraphics g) {
            int[] q = drag && handleX == 2 && group.size() > 1 && startBounds != null ? startBounds : transformBounds();
            if (q == null)
                return;
            int x = (int) Math.round(bx() + q[0] * scale()), y = (int) Math.round(by() + q[1] * scale()), r = (int) Math.round(bx() + (q[0] + q[2]) * scale()),
                b = (int) Math.round(by() + (q[1] + q[3]) * scale());
            g.pose().pushPose();
            rotatePose(g, x, y, r - x, b - y, drag && handleX == 2 && group.size() > 1 ? rotationDelta : selectionAngle());
            g.renderOutline(x, y, Math.max(1, r - x), Math.max(1, b - y), EditorTheme.ACCENT);
            int cx = (x + r) / 2;
            if (group.stream().noneMatch(ScrollScene::isScroll)) {
                g.fill(cx, y - 16, cx + 1, y, EditorTheme.ACCENT);
                EditorTheme.rounded(g, cx - 5, y - 24, 11, 11, 5, EditorTheme.ACCENT);
                EditorTheme.rounded(g, cx - 3, y - 22, 7, 7, 3, 0xff202329);
            }
            for (int hx = - 1; hx <= 1; hx++)
                for (int hy = - 1; hy <= 1; hy++) {
                    if (hx == 0 && hy == 0)
                        continue;
                    int px = x + (r - x) * (hx + 1) / 2, py = y + (b - y) * (hy + 1) / 2;
                    g.fill(px - 3, py - 3, px + 4, py + 4, EditorTheme.ACCENT);
                    g.fill(px - 2, py - 2, px + 3, py + 3, 0xffeaf3ff);
                }
            g.pose().popPose();
            if (drag && transformRecorded) {
                String label = (handleX == 2 ? (group.size() > 1 ? rotationDelta : selectionAngle()) + "°  |  " : "") + q[2] + " × " + q[3] + "  |  " + q[0] + ", " + q[1];
                int w = font.width(label) + 10;
                EditorTheme.rounded(g, x, b + 7, w, 16, 4, 0xee303945);
                g.drawString(font, label, x + 5, b + 11, 0xffeaf3ff, false);
            }
        }

        List<Element> alignmentTargets() {
            return group.stream().filter(e -> l.elements.contains(e) && !e.locked && visible(e) && !folderRow(e)).toList();
        }

        void alignSelection(int k, boolean canvas) {
            var items = new ArrayList<>(alignmentTargets());
            if (items.size() < (k >= 6 ? 3 : canvas ? 1 : 2)) {
                status = "정렬할 요소를 더 선택하세요";
                return;
            }
            Map<Element, double[]> bounds = new LinkedHashMap<>();
            double[] all = {
                Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY
            };
            for (Element e : items) {
                double[] b = visualBounds(e.x, e.y, e.w, e.h, e.rotation);
                bounds.put(e, b);
                for (int a = 0; a < 2; a++) {
                    all[a] = Math.min(all[a], b[a]);
                    all[a + 2] = Math.max(all[a + 2], b[a + 2]);
                }
            }
            Map<Element, Integer> shifts = new LinkedHashMap<>();
            int axis = k >= 6 ? k - 6 : k / 3;
            if (k < 6) {
                double[] target = canvas ? new double[] {
                    0, 0, cw(), ch()
                } : all;
                for (Element e : items)
                    shifts.put(e, (int) Math.round(anchor(target, axis, k % 3) - anchor(bounds.get(e), axis, k % 3)));
            } else {
                items.sort(Comparator.comparingDouble(e -> bounds.get(e)[axis]));
                double total = 0;
                for (Element e : items) {
                    double[] b = bounds.get(e);
                    total += b[axis + 2] - b[axis];
                }
                double gap = (all[axis + 2] - all[axis] - total) / (items.size() - 1), pos = all[axis];
                if (gap < 0) {
                    status = "공간 부족: 요소를 더 넓게 배치하세요";
                    return;
                }
                for (Element e : items) {
                    double[] b = bounds.get(e);
                    shifts.put(e, (int) Math.round(pos - b[axis]));
                    pos += b[axis + 2] - b[axis] + gap;
                }
            }
            if (shifts.values().stream().allMatch(v -> v == 0)) {
                status = "이미 정렬됨";
                return;
            }
            checkpoint();
            for (var entry : shifts.entrySet()) {
                if (axis == 0)
                    entry.getKey().x += entry.getValue();
                else
                    entry.getKey().y += entry.getValue();
            }
            refreshSelection(selected);
            status = "정렬 완료 · " + items.size() + "개";
        }

        void openAlignment() {
            apply();
            windows.open(new AlignmentPanel(this));
        }

        // Bound snapshot retention by both count and approximate UTF-16 memory.
        void pushHistory(Deque<String> history, String snapshot) {
            if (snapshot.equals(history.peek()))
                return;
            history.push(snapshot);
            long chars = 0;
            int count = 0;
            for (var it = history.iterator(); it.hasNext();) {
                String entry = it.next();
                chars += entry.length();
                if (++ count > 50 || (count > 1 && chars > 8L * 1024 * 1024))
                    it.remove();
            }
        }

        void checkpoint() {
            invalidateBindings();
            pushHistory(undo, G.toJson(l));
            redo.clear();
            dirty = true;
        }

        void restore(Deque<String> from, Deque<String> to) {
            if (from.isEmpty())
                return;
            invalidateBindings();
            windows.closeKey("color");
            pushHistory(to, G.toJson(l));
            Layout a = G.fromJson(from.pop(), Layout.class);
            l.elements = a.elements;
            l.folders = a.folders;
            l.pages = a.pages;
            l.apiDefaultSource = Objects.toString(a.apiDefaultSource, "");
            l.shopProducts = new ArrayList<>(ShopCatalog.sanitize(a.shopProducts));
            l.variableDefaults = GuiVariables.sanitize(a.variableDefaults);
            l.variablePersistent=new ArrayList<>(GuiVariables.persistent(a.variablePersistent,l.variableDefaults));
            l.variableStorageId=a.variableStorageId;
            l.quests = new ArrayList<>(QuestCatalog.sanitize(a.quests));
            l.economy = a.economy;
            l.confirmExit = a.confirmExit;
            l.backgrounds = a.backgrounds;
            l.runtimeCanvas = a.runtimeCanvas == null ? new RuntimeCanvas.Settings() : a.runtimeCanvas;
                        l.responsive=a.responsive==null?new ResponsiveLayout.Settings():a.responsive.clean();
            l.notice = NoticeStyle.from(a.notice);
            l.motionPreset = a.motionPreset == null ? null : a.motionPreset.sanitized();
            l.sceneMotion = SceneMotion.clean(a.sceneMotion);
            currentPage = Math.min(currentPage, l.pages);
            select(null);
            dirty = true;
        }

        void chooseImage() {
            minecraft.setScreen(new Picker(this));
        }

        EditBox search;
        String query = "";

        boolean wideDock() {
            return height >= 350 && width >= 490;
        }

        boolean layerDock = true;
        int layerOffset;
        boolean scrollDrag;
        double scrollRemainder;

        int panelWidth() {
            return wideDock() ? (prefs.dockHidden ? 0 : Math.max(150, Math.min(prefs.dockWidth, width - 330))) : 150;
        }

        int panelX() {
            return width - panelWidth();
        }

        int splitY() {
            return prefs.propsFold ? 40 : Math.max(194, Math.min(prefs.dockSplit, height - 130));
        }

        boolean showProps() {
            return !prefs.dockHidden && !prefs.propsFold;
        }

        boolean showLayers() {
            return !prefs.dockHidden && !prefs.layersFold;
        }

        int dockResize = 0;

        String layerEllipsis(String text, int available) {
            if (available <= 0)
                return "";
            if (font.width(text) <= available)
                return text;
            String tail = "...";
            return available < font.width(tail) ? font.plainSubstrByWidth(text, available) : font.plainSubstrByWidth(text,
                available - font.width(tail)) + tail;
        }

        int layerRow() {
            return 28;
        }

        final Set<String> foldedGroups = new HashSet<>();
        String activeFolder = "";
        final Map<String, Element> folderRows = new HashMap<>();

        Folder folder(String id) {
            return l.folders.stream().filter(f -> f.id.equals(id)).findFirst().orElse(null);
        }

        void migrateFolders() {
            Set<String> ids = new HashSet<>();
            for (Folder f : l.folders)
                ids.add(f.id);
            for (Element e : l.elements)
                if (!e.layerGroup.isBlank() && ids.add(e.layerGroup)) {
                    Folder f = new Folder();
                    f.id = e.layerGroup;
                    f.name = e.layerGroupName.isBlank() ? "그룹" : e.layerGroupName;
                    f.page = e.page;
                    l.folders.add(f);
                }
        }

        boolean folderRow(Element e) {
            return e.type.equals("__folder_row");
        }

        Element folderRow(Folder f) {
            Element e = folderRows.computeIfAbsent(f.id, k -> new Element());
            e.type = "__folder_row";
            e.layerGroup = f.id;
            e.layerGroupName = f.name;
            e.page = f.page;
            var m = groupMembers(e);
            e.editorHidden = !m.isEmpty() && m.stream().allMatch(a -> a.editorHidden);
            e.locked = !m.isEmpty() && m.stream().allMatch(a -> a.locked);
            return e;
        }

        void newFolder() {
            apply();
            migrateFolders();
            Folder parent = hasShiftDown() ? folder(activeFolder) : null;
            checkpoint();
            Folder f = new Folder();
            f.id = UUID.randomUUID().toString();
            f.page = currentPage;
            if (parent != null && parent.page == currentPage) {
                f.parent = parent.id;
                parent.folded = false;
            }
            int n = 1;
            while (folderNameExists("새 그룹 " + n))
                n++;
            f.name = "새 그룹 " + n;
            l.folders.add(f);
            select(null);
            activeFolder = f.id;
            layerOffset = 0;
            status = "빈 그룹 생성";
        }

        boolean folderNameExists(String n) {
            return l.folders.stream().anyMatch(f -> f.name.equals(n));
        }

        void duplicateFolderOrSelection() {
            Folder f = folder(activeFolder);
            if (f == null) {
                copySelection();
                pasteSelection();
                return;
            }
            apply();
            var members = groupMembers(folderRow(f));
            if (l.elements.size() + members.size() > 500)
                return;
            checkpoint();
            Map<String, String> ids = new HashMap<>(), media = new HashMap<>();
            var originals = l.folders.stream().filter(a -> under(a.id, f.id)).toList();
            for (Folder a : originals)
                ids.put(a.id, UUID.randomUUID().toString());
            for (Folder a : originals) {
                Folder b = G.fromJson(G.toJson(a), Folder.class);
                b.id = ids.get(a.id);
                b.parent = ids.getOrDefault(a.parent, a.parent);
                if (a == f)
                    b.name += " 복제";
                l.folders.add(b);
            }
            for (Element a : members)
                media.put(a.mediaId, UUID.randomUUID().toString());
            for (Element a : members) {
                Element b = G.fromJson(G.toJson(a), Element.class);
                b.layerGroup = ids.get(a.layerGroup);
                b.layerGroupName = folder(b.layerGroup).name;
                b.mediaId = media.get(a.mediaId);
                if(b.quickTarget!=null)b.quickTarget=media.getOrDefault(b.quickTarget,b.quickTarget);
                b.mediaTarget = remapTargets(a.mediaTarget, media);
                TimelineMotion.remap(b.timeline,media);
                ClickSequences.remap(b,media);
                ResponsiveLayout.remap(b.anchor,media);
                b.stockId = "";
                if (!b.dynamicTemplate.isBlank()) {
                    b.dynamicTemplate = ids.getOrDefault(b.dynamicTemplate, "");
                    if (b.dynamicTemplate.isBlank())
                        b.dynamicSource = "";
                }
                b.x += 8;
                b.y += 8;
                l.elements.add(b);
            }
            select(null);
            activeFolder = ids.get(f.id);
            dockClamp();
        }

        void removeFolder() {
            Folder f = folder(activeFolder);
            if (f == null)
                return;
            apply();
            minecraft.setScreen(new StudioConfirm(ok -> {
                if (ok) {
                    checkpoint();
                    l.elements.removeIf(e -> ScrollScene.isScroll(e) && e.page == f.page && Objects.equals(e.layerGroup,
                        f.id));
                    for (Element e : l.elements)
                        if (e.layerGroup.equals(f.id)) {
                            e.layerGroup = f.parent;
                            Folder p = folder(f.parent);
                            e.layerGroupName = p == null ? "" : p.name;
                        }
                    for (Folder child : l.folders)
                        if (Objects.equals(child.parent, f.id))
                            child.parent = f.parent;
                    l.folders.remove(f);
                    activeFolder = "";
                    select(null);
                }
                minecraft.setScreen(this);
            }, Component.literal("그룹 해제"), Component.literal("폴더와 스크롤 영역만 해제하고 내부 요소는 유지합니다.")));
        }

        void folderClick(Element a, double x, double y, int b) {
            Folder f = folder(a.layerGroup);
            if (f == null)
                return;
            apply();
            activeFolder = f.id;
            if (b == 1) {
                if (scrollTargetFor(a) != null)
                    layerContext(a, x, y);
                else
                    minecraft.setScreen(new LayerRename(this, a, true));
                return;
            }
            if (b != 0)
                return;
            if (x < panelX() + 18 || x < panelX() + 32) {
                checkpoint();
                var m = groupMembers(a);
                if (x < panelX() + 18) {
                    boolean hide = !a.editorHidden;
                    for (Element e : m)
                        e.editorHidden = hide;
                } else {
                    boolean lock = !a.locked;
                    for (Element e : m)
                        e.locked = lock;
                }
                return;
            }
            if (x < panelX() + 68 + depthOf(a) * 12) {
                checkpoint();
                f.folded = !f.folded;
                dockClamp();
                return;
            }
            group.clear();
            group.addAll(groupMembers(a));
            refreshSelection(group.stream().findFirst().orElse(null));
            layerPressed = a;
            layerStartX = layerMouseX = x;
            layerStartY = layerMouseY = y;
        }

        boolean under(String id, String ancestor) {
            if (ancestor == null || ancestor.isBlank())
                return false;
            Set<String> seen = new HashSet<>();
            while (id != null && !id.isBlank() && seen.add(id)) {
                if (id.equals(ancestor))
                    return true;
                Folder f = folder(id);
                id = f == null ? "" : f.parent;
            }
            return false;
        }

        String parentOf(Element e) {
            Folder f = folder(e.layerGroup);
            return folderRow(e) ? (f == null ? "" : f.parent) : e.layerGroup;
        }

        int depthOf(Element e) {
            int n = 0;
            String id = parentOf(e);
            Set<String> seen = new HashSet<>();
            while (id != null && !id.isBlank() && seen.add(id)) {
                Folder f = folder(id);
                if (f == null)
                    break;
                n++;
                id = f.parent;
            }
            return Math.min(8, n);
        }

        List<Element> groupMembers(Element a) {
            return l.elements.stream().filter(e -> e.page == a.page && under(e.layerGroup, a.layerGroup)).toList();
        }

        List<Element> canvasSelection(Element a) {
            if (!prefs.selectGroupOnCanvas || hasAltDown() || a.layerGroup == null || a.layerGroup.isBlank())
                return List.of(a);
            return groupMembers(a).stream().filter(e -> visible(e) && !e.locked).toList();
        }

        void makeLayerGroup() {
            apply();
            if (group.size() < 2 || selected == null)
                return;
            int page = selected.page;
            if (group.stream().anyMatch(e -> e.page != page || !e.layerGroup.isBlank() || ScrollScene.isScroll(e))) {
                status = "같은 페이지의 그룹 없는 레이어를 선택하세요";
                return;
            }
            checkpoint();
            String id = UUID.randomUUID().toString();
            for (Element e : group) {
                e.layerGroup = id;
                e.layerGroupName = "그룹 " + id.substring(0, 4);
            }
            migrateFolders();
            status = "그룹 생성";
        }

        void ungroupLayer(Element a) {
            Folder f = folder(a.layerGroup);
            if (f == null)
                return;
            activeFolder = f.id;
            removeFolder();
        }

        void selectLayerGroup(Element a) {
            var members = groupMembers(a);
            if (members.isEmpty())
                return;
            apply();
            group.clear();
            group.addAll(members);
            refreshSelection(a);
        }

        void toggleLayerGroup(Element a) {
            if (a.layerGroup.isBlank())
                return;
            migrateFolders();
            Folder f = folder(a.layerGroup);
            if (f != null) {
                checkpoint();
                f.folded = !f.folded;
            }
            dockClamp();
        }

        int layerMenuX, layerMenuY;
        Element layerMenuTarget;

        String[] legacyLayerMenuLabels() {
            Element a = layerMenuTarget;
            if (a != null && folderRow(a)) {
                var labels = new ArrayList<>(List.of("스크롤 관리 / 편집", "표면 디자인", "영역 속성", "그룹 이름 변경", "그룹 접기 / 펼치기", "그룹 잠금 / 해제",
                    "그룹 해제"));
                if (bindingTargetFor(a) != null)
                    labels.add("데이터 연결 / 카드 편집");
                return labels.toArray(String[]::new);
            }
            var labels = new ArrayList<String>();
            if (scrollTargetFor(a) != null)
                labels.add("스크롤 관리 / 편집");
            if (bindingTargetFor(a) != null)
                labels.add("데이터 연결 / 카드 편집");
            if (QuestSlots.is(a) && AddonClient.state().contains(QuestCatalog.SOURCE))
                labels.add("퀘스트 설정");
            if (SurfaceStyle.eligible(a))
                labels.add("표면 디자인");
            labels.addAll(List.of("속성 편집", "이름 변경", "복제", "숨김 / 표시", "잠금 / 해제", "맨 위로 이동", "맨 아래로 이동", "삭제", "그룹 생성", "그룹 전체 선택",
                "그룹 접기 / 펼치기", "그룹 해제", "그룹 이름 변경", "그룹 숨김 / 표시", "그룹 잠금 / 해제"));
            return labels.toArray(String[]::new);
        }

        static final int LAYER_MENU_W=174;
        record LayerAction(String label,String glyph,Runnable run) {}
        List<LayerAction> layerActions=List.of();
        String[] layerMenuLabels(){return layerActions.stream().map(LayerAction::label).toArray(String[]::new);}
        String layerActionIcon(String label){
            if(label.contains("삭제"))return "delete";
            if(label.contains("디자인"))return "surface";
            if(label.contains("스크롤"))return "scroll";
            if(label.contains("데이터"))return "link";
            if(label.contains("복제"))return "duplicate";
            if(label.contains("잠금"))return "lock";
            if(label.contains("숨김"))return "eye";
            if(label.contains("그룹"))return "folder";
            if(label.contains("이름"))return "text";
            if(label.contains("이동"))return "layers";
            return "settings";
        }
        void contextNew(List<LayerAction> list,Element a,String name,String glyph,Runnable action){
            list.add(new LayerAction(name,glyph,()->{
                layerMenuTarget=null;
                if(!l.elements.contains(a))return;
                if(!group.contains(a))select(a);else refreshSelection(a);
                action.run();
            }));
        }
        List<LayerAction> contextEntries(Element a){
            var rows=new ArrayList<LayerAction>();
            String[] labels=legacyLayerMenuLabels();
            for(int i=0;i<labels.length;i++){
                int idx=i;String label=labels[i];
                rows.add(new LayerAction(label,layerActionIcon(label),()->legacyLayerContextAction(idx)));
                if(!folderRow(a)&&"속성 편집".equals(label)){
                    contextNew(rows,a,"디자인 복사","duplicate",this::copyDesign);
                    if(!a.locked&&designClipboard!=null&&DesignClipboard.compatible(designClipboard,a))
                        contextNew(rows,a,"디자인 붙여넣기","paste",this::pasteDesign);
                    if(!a.locked&&PaletteStyles.supports(a,0))
                        contextNew(rows,a,"색상 / 디자인 프리셋","surface",this::openPalette);
                    if(!a.locked&&tradeRoot==null&&ElementMotion.supports(a.type))
                        contextNew(rows,a,"요소 연출","motion",this::openMotion);
                    if(!a.locked&&tradeRoot==null)
                        contextNew(rows,a,"표시 조건","settings",this::openVisibility);
                    if(!a.locked&&tradeRoot==null&&ClickSequences.supports(a))
                        contextNew(rows,a,"클릭 이벤트","timeline",this::openClickEvents);
                }
            }
            return List.copyOf(rows);
        }
        void layerContextAction(int i){
            if(i>=0&&i<layerActions.size())layerActions.get(i).run().run();
            else layerMenuTarget=null;
        }

        void layerContext(Element a, double x, double y) {
            apply();
            if (!folderRow(a) && !group.contains(a))
                select(a);
            layerMenuTarget = a;
            layerActions=contextEntries(a);
            layerMenuOffset = 0;
            layerMenuX = Math.max(0, Math.min(width - LAYER_MENU_W, (int) x));
            layerMenuY = Math.max(18, Math.min(height - layerMenuRows() * 19 - 4, (int) y));
        }

        int layerMenuOffset;

        int layerMenuRows() {
            return Math.min(layerMenuLabels().length, Math.max(1, (height - 24) / 19));
        }

        void legacyLayerContextAction(int i) {
            Element a = layerMenuTarget;
            layerMenuTarget = null;
            if (a == null)
                return;
            Element view = scrollTargetFor(a);
            if (folderRow(a)) {
                Folder f = folder(a.layerGroup);
                if (f == null || view == null)
                    return;
                switch (i) {
                    case 0 -> openScrollAt(view);
                    case 1 -> openSurface(view, this);
                    case 2 -> {
                        select(view);
                        minecraft.setScreen(new Properties(this, view));
                    }
                    case 3 -> minecraft.setScreen(new LayerRename(this, a, true));
                    case 4 -> {
                        checkpoint();
                        f.folded = !f.folded;
                        dockClamp();
                    }
                    case 5 -> {
                        checkpoint();
                        var m = groupMembers(a);
                        boolean lock = m.stream().anyMatch(e -> !e.locked);
                        for (Element e : m)
                            e.locked = lock;
                    }
                    case 6 -> {
                        if (groupMembers(a).stream().anyMatch(e -> e.locked)) {
                            status = "잠긴 레이어를 먼저 해제하세요";
                            return;
                        }
                        activeFolder = f.id;
                        removeFolder();
                    }
                    case 7 -> openBindings(view, this, null);
                }
                return;
            }
            if (!l.elements.contains(a))
                return;
            if (view != null) {
                if (i == 0) {
                    openScrollAt(view);
                    return;
                }
                i--;
            }
            if (bindingTargetFor(a) != null) {
                if (i == 0) {
                    openBindings(view, this, a);
                    return;
                }
                i--;
            }
            if (QuestSlots.is(a) && AddonClient.state().contains(QuestCatalog.SOURCE)) {
                if (i == 0) {
                    AddonTools.editQuestSlot(this, a);
                    return;
                }
                i--;
            }
            if (SurfaceStyle.eligible(a)) {
                if (i == 0) {
                    openSurface(a, this);
                    return;
                }
                i--;
            }
            switch (i) {
                case 0 -> minecraft.setScreen(new Properties(this, a));
                case 1 -> minecraft.setScreen(new LayerRename(this, a));
                case 2 -> {
                    copySelection();
                    pasteSelection();
                }
                case 3 -> {
                    checkpoint();
                    a.editorHidden = !a.editorHidden;
                }
                case 4 -> {
                    checkpoint();
                    a.locked = !a.locked;
                }
                case 5, 6 -> {
                    layerDrop = i == 5 ? 0 : dockRows().size();
                    commitLayerDrop();
                    layerDrop = - 1;
                }
                case 7 -> confirmDelete();
                case 8 -> makeLayerGroup();
                case 9 -> selectLayerGroup(a);
                case 10 -> toggleLayerGroup(a);
                case 11 -> ungroupLayer(a);
                case 12 -> {
                    if (!a.layerGroup.isBlank())
                        minecraft.setScreen(new LayerRename(this, a, true));
                }
                case 13 -> {
                    var m = groupMembers(a);
                    if (!m.isEmpty()) {
                        checkpoint();
                        boolean hide = m.stream().anyMatch(e -> !e.editorHidden);
                        for (Element e : m)
                            e.editorHidden = hide;
                    }
                }
                case 14 -> {
                    var m = groupMembers(a);
                    if (!m.isEmpty()) {
                        checkpoint();
                        boolean lock = m.stream().anyMatch(e -> !e.locked);
                        for (Element e : m)
                            e.locked = lock;
                    }
                }
            }
        }

        void drawLayerContext(GuiGraphics g, int mx, int my) {
            if (layerMenuTarget == null)
                return;
            g.pose().pushPose();
            try {
                g.pose().translate(0, 0, 450);
                String[] labels = layerMenuLabels();
                int rows = Math.min(labels.length, Math.max(1, (height - 24) / 19));
                layerMenuOffset = Math.min(layerMenuOffset, labels.length - rows);
                EditorTheme.popup(g, layerMenuX, layerMenuY, LAYER_MENU_W, 4 + rows * 19, prefs.shadows);
                for (int i = 0; i < rows; i++) {
                    int y = layerMenuY + 2 + i * 19;
                    if (mx >= layerMenuX && mx < layerMenuX + LAYER_MENU_W && my >= y && my < y + 19)
                        EditorTheme.rounded(g, layerMenuX + 2, y, LAYER_MENU_W-4, 19, 4, EditorTheme.SELECTED);
                    icon(g,layerActions.get(i+layerMenuOffset).glyph(),layerMenuX+6,y+3,13);
                    g.drawString(font, font.plainSubstrByWidth(labels[i + layerMenuOffset],LAYER_MENU_W-30), layerMenuX + 24, y + 5, 0xffe4e8ef, false);
                }
            } finally {
                g.pose().popPose();
            }
        }

        Element layerAnchor, layerPressed, lastLayerClick;
        long lastLayerTime;
        boolean layerDragging, layerCollapseClick;
        double layerStartX, layerStartY, layerMouseX, layerMouseY;
        int layerDrop = - 1, layerScrollTicks;
        String hoverFolder = "";
        int hoverTicks;

        void cancelLayerDrag() {
            hoverFolder = "";
            hoverTicks = 0;
            layerPressed = null;
            layerDragging = false;
            layerDrop = - 1;
            layerCollapseClick = false;
            layerScrollTicks = 0;
        }

        boolean layerTarget(double x, double y) {
            return layerDock && x >= panelX() + 4 && x < width - 16 && y >= dockTop() - 5 && y <= dockBottom() + 5;
        }

        void updateLayerDrop() {
            layerDrop = layerTarget(layerMouseX, layerMouseY) ? Math.max(0, Math.min(dockRows().size(), layerOffset + (int) Math.floor((layerMouseY - dockTop() + layerRow() / 2.0) / layerRow()))) : - 1;
        }

        void layerAutoScroll() {
            if (!layerDragging || !layerTarget(layerMouseX, layerMouseY))
                return;
            Element hit = dropHit();
            if (hit != null && folderRow(hit) && dropInside(hit) && folder(hit.layerGroup).folded && !(folderRow(layerPressed) && under(hit.layerGroup,
                layerPressed.layerGroup))) {
                if (!hit.layerGroup.equals(hoverFolder)) {
                    hoverFolder = hit.layerGroup;
                    hoverTicks = 0;
                }
                if (++ hoverTicks >= 12) {
                    folder(hit.layerGroup).folded = false;
                    dirty = true;
                    hoverTicks = 0;
                    updateLayerDrop();
                }
            } else {
                hoverFolder = "";
                hoverTicks = 0;
            }
            if (++ layerScrollTicks % 2 != 0)
                return;
            if (layerMouseY < dockTop() + 12)
                layerOffset--;
            else if (layerMouseY > dockBottom() - 12)
                layerOffset++;
            dockClamp();
            updateLayerDrop();
        }

        // Root blocks include empty and collapsed folders; children never disappear from the reorder model.
        List<Element> rootRows() {
            migrateFolders();
            return childRows("");
        }

        List<Element> childRows(String parent) {
            var roots = new ArrayList<Element>();
            var seen = new HashSet<String>();
            for (int i = l.elements.size() - 1; i >= 0; i--) {
                Element e = l.elements.get(i);
                if (e.page != 0 && e.page != currentPage)
                    continue;
                String id = e.layerGroup;
                if (Objects.equals(id, parent)) {
                    roots.add(e);
                    continue;
                }
                Set<String> visited = new HashSet<>();
                while (id != null && !id.isBlank() && visited.add(id)) {
                    Folder f = folder(id);
                    if (f == null)
                        break;
                    if (Objects.equals(f.parent, parent)) {
                        if (seen.add(f.id))
                            roots.add(folderRow(f));
                        break;
                    }
                    id = f.parent;
                }
            }
            for (Folder f : l.folders.stream().sorted(Comparator.comparingInt(f -> f.emptyPosition)).toList())
                if ((f.page == 0 || f.page == currentPage) && Objects.equals(f.parent, parent) && !seen.contains(f.id))
                    roots.add(Math.min(Math.max(0, f.emptyPosition), roots.size()), folderRow(f));
            return roots;
        }

        void appendRows(List<Element> out, String parent, Set<String> seen, boolean expanded) {
            for (Element r : childRows(parent)) {
                if (folderRow(r)) {
                    if (!seen.add(r.layerGroup))
                        continue;
                    if (expanded)
                        out.add(r);
                    if (!expanded || !folder(r.layerGroup).folded)
                        appendRows(out, r.layerGroup, seen, expanded);
                } else
                    out.add(r);
            }
        }

        Element rootOf(Element e) {
            Folder f = folder(e.layerGroup);
            return f == null ? e : folderRow(f);
        }

        Element dropHit() {
            var rows = dockRows();
            int i = layerOffset + (int) Math.floor((layerMouseY - dockTop()) / layerRow());
            return i >= 0 && i < rows.size() ? rows.get(i) : null;
        }

        boolean dropInside(Element hit) {
            if (hit == null || layerPressed == null)
                return false;
            double local = layerMouseY - dockTop();
            double part = local - Math.floor(local / layerRow()) * layerRow();
            if (folderRow(hit) || ScrollScene.isScroll(hit))
                return part >= layerRow() / 4.0 && part < layerRow() * 0.75;
            return !hit.layerGroup.isBlank() && layerMouseX >= panelX() + 45 + Math.max(0, depthOf(hit) - 1) * 12;
        }

        void commitLayerDrop() {
            if (layerDrop < 0 || !query.isBlank())
                return;
            boolean movingFolder = layerDragging && layerPressed != null && folderRow(layerPressed);
            Element hit = layerDragging ? dropHit() : null;
            boolean inside = layerDragging && dropInside(hit);
            String dest = hit == null ? "" : inside && folderRow(hit) ? hit.layerGroup : inside ? parentOf(hit) : folderRow(hit) ? parentOf(hit) : layerMouseX >= panelX() + 45 ? parentOf(hit) : "";
            if (!layerDragging)
                dest = "";
            Folder target = folder(dest);
            var moving = new ArrayList<Element>();
            if (movingFolder)
                moving.add(layerPressed);
            else
                for (int i = l.elements.size() - 1; i >= 0; i--)
                    if (group.contains(l.elements.get(i)))
                        moving.add(l.elements.get(i));
            if (moving.isEmpty() || moving.contains(hit))
                return;
            for (Element e : moving) {
                if (target != null && e.page != target.page)
                    return;
                if (ScrollScene.isScroll(e) && !Objects.equals(dest, e.layerGroup)) {
                    status = "스크롤 영역은 전용 그룹과 함께 이동하세요";
                    return;
                }
                if (folderRow(e) && groupMembers(e).stream().anyMatch(ScrollScene::isScroll)) {
                    boolean nested = false;
                    for (Element a : l.elements)
                        if (ScrollScene.isScroll(a) && a.page == e.page && under(dest, a.layerGroup)) {
                            nested = true;
                            break;
                        }
                    if (nested) {
                        status = "스크롤 컨테이너 중첩은 아직 지원하지 않습니다";
                        return;
                    }
                }
                if (folderRow(e) && under(dest, e.layerGroup)) {
                    status = "하위 그룹으로 이동할 수 없습니다";
                    return;
                }
            }
            boolean after = hit == null ? layerDrop > 0 : (layerMouseY - dockTop()) % layerRow() >= layerRow() / 2.0;
            var tree = new HashMap<String, List<Element>>();
            tree.put("", childRows(""));
            for (Folder f : l.folders)
                if (f.page == currentPage || f.page == 0)
                    tree.put(f.id, childRows(f.id));
            var list = tree.get(dest);
            if (list == null)
                return;
            Element anchor = hit;
            while (anchor != null && !Objects.equals(parentOf(anchor), dest)) {
                Folder f = folder(parentOf(anchor));
                anchor = f == null ? null : folderRow(f);
            }
            if (moving.contains(anchor))
                return;
            apply();
            checkpoint();
            for (var v : tree.values())
                v.removeAll(moving);
            int pos = inside && (folderRow(hit) || ScrollScene.isScroll(hit)) ? 0 : anchor == null ? (after ? list.size() : 0) : list.indexOf(anchor) + (after ? 1 : 0);
            list.addAll(Math.max(0, Math.min(pos, list.size())), moving);
            for (Element e : moving) {
                if (folderRow(e))
                    folder(e.layerGroup).parent = dest;
                else {
                    e.layerGroup = dest;
                    e.layerGroupName = target == null ? "" : target.name;
                }
            }
            if (target != null)
                target.folded = false;
            var ordered = new ArrayList<Element>();
            flattenTree(tree, "", ordered, new HashSet<>());
            Collections.reverse(ordered);
            Set<Element> affected = new HashSet<>(ordered);
            int k = 0;
            for (int i = 0; i < l.elements.size(); i++)
                if (affected.contains(l.elements.get(i)))
                    l.elements.set(i, ordered.get(k++));
            dockClamp();
            status = "레이어 순서 변경";
        }

        void flattenTree(Map<String, List<Element>> tree, String parent, List<Element> out, Set<String> seen) {
            var rows = tree.getOrDefault(parent, List.of());
            for (int i = 0; i < rows.size(); i++) {
                Element e = rows.get(i);
                if (folderRow(e)) {
                    Folder f = folder(e.layerGroup);
                    f.emptyPosition = i;
                    if (seen.add(f.id))
                        flattenTree(tree, f.id, out, seen);
                } else
                    out.add(e);
            }
        }

        void layerClick(Element a, double x, double y) {
            activeFolder = "";
            apply();
            setFocused(null);
            var rows = dockRows();
            if (hasShiftDown()) {
                int start = rows.indexOf(layerAnchor), end = rows.indexOf(a);
                if (start < 0)
                    start = end;
                if (!hasControlDown())
                    group.clear();
                for (int i = Math.min(start, end); i <= Math.max(start, end); i++) {
                    if (!folderRow(rows.get(i)))
                        group.add(rows.get(i));
                }
                refreshSelection(a);
            } else if (hasControlDown()) {
                if (!group.add(a))
                    group.remove(a);
                refreshSelection(group.contains(a) ? a : group.stream().findFirst().orElse(null));
                layerAnchor = a;
            } else {
                layerCollapseClick = group.contains(a) && group.size() > 1;
                if (!group.contains(a))
                    select(a);
                else
                    refreshSelection(a);
                layerAnchor = a;
            }
            if (group.contains(a)) {
                layerPressed = a;
                layerStartX = layerMouseX = x;
                layerStartY = layerMouseY = y;
            }
        }

        void changeDock(Runnable action) {
            apply();
            action.run();
            savePrefs();
            rebuildWidgets();
        }

        int dockTop() {
            return wideDock() ? splitY() + 58 : 76;
        }

        int dockBottom() {
            return Math.max(dockTop() + layerRow(), height - (wideDock() ? 30 : 72));
        }

        int dockMax() {
            return Math.max(0, dockRows().size() - dockCount());
        }

        void scrollTo(double y) {
            int span = Math.max(1, dockBottom() - dockTop());
            layerOffset = (int) Math.round(dockMax() * Math.max(0, Math.min(1, (y - dockTop()) / span)));
            dockClamp();
        }

        List<Element> dockRows() {
            var rows = new ArrayList<Element>();
            if (!query.isBlank()) {
                String needle = query.toLowerCase(Locale.ROOT);
                for (int i = l.elements.size() - 1; i >= 0; i--) {
                    Element a = l.elements.get(i);
                    if ((a.page == 0 || a.page == currentPage) && (a.layerName + " " + a.type + " " + a.value + " " + a.layerGroupName).toLowerCase(Locale.ROOT).contains(needle))
                        rows.add(a);
                }
                return rows;
            }
            migrateFolders();
            appendRows(rows, "", new HashSet<>(), true);
            return rows;
        }

        int dockCount() {
            return Math.max(1, (dockBottom() - dockTop()) / layerRow());
        }

        void dockClamp() {
            layerOffset = Math.max(0, Math.min(layerOffset, Math.max(0, dockRows().size() - dockCount())));
        }

        void dockMove(int d) {
            if (selected == null)
                return;
            int i = l.elements.indexOf(selected), j = i + d;
            if (j >= 0 && j < l.elements.size()) {
                checkpoint();
                Collections.swap(l.elements, i, j);
            }
        }

        void toggleDock() {
            if (wideDock())
                return;
            apply();
            layerDock = !layerDock;
            rebuildWidgets();
        }

        int toolSize() {
            return 20;
        }

        int pageBarX() {
            return toolSize() + 12;
        }

        final Map<String, Runnable> menuActions = new HashMap<>();
        int openMenu = - 1,menuOffset=0;
        int menuRows(){return Math.max(1,(height-24)/19);}
        boolean menuCapture;
        final String[] menuNames = {
            "파일", "편집", "요소", "보기", "페이지", "디자인", "연출", "레이아웃", "창", "API", "도움말"
        };

        record MenuEntry(String label, String icon, String shortcut, Runnable action) {}

        int menuPadding() {
            int text = 0;
            for (String name : menuNames)
                text += font.width(name);
            return Math.max(4, Math.min(16, (width - 12 - text) / menuNames.length));
        }

        int menuX(int index) {
            int x = 6, pad = menuPadding();
            for (int i = 0; i < index; i++)
                x += font.width(menuNames[i]) + pad;
            return x;
        }

        int menuWidth(int index) {
            return font.width(menuNames[index]) + menuPadding();
        }

        void menuSound() {
            new StudioButton("", 0, 0, 1, 1, () -> {}).playDownSound(minecraft.getSoundManager());
        }

        MenuEntry entry(String label, String icon, String shortcut, String action) {
            return new MenuEntry(label, icon, shortcut, menuActions.get(action));
        }

        void zipAction(boolean exporting) {
            if (tradeRoot != null) {
                status = "상점 편집기에서 사용하세요";
                return;
            }
            if (minecraft.player == null || !minecraft.player.hasPermissions(2)) {
                status = "관리자 권한 필요";
                return;
            }
            try {
                if (exporting) {
                    persist(()->{
                        try{exportZip(name);status="ZIP 내보내기 완료";}
                        catch(Exception e){status="ZIP 오류: "+e.getMessage();}
                    });
                } else {
                    importZip(name);
                    status = "ZIP 가져오기 완료 (imports/" + name + ".zip)";
                }
            } catch (Exception e) {
                status = "ZIP 오류: " + e.getMessage();
            }
        }

        List<MenuEntry> menuEntries(int i) {
            List<MenuEntry> entries = switch (i) {
                case 0 -> List.of(entry("저장", "save", "Ctrl+S", "저장"), new MenuEntry("GUI 제작 검사", "settings", "", this::inspectLayout), new MenuEntry("ZIP 내보내기", "export", "", () -> zipAction(true)),
                    new MenuEntry("현재 이름 ZIP 가져오기", "import", "", () -> zipAction(false)), new MenuEntry("GUI 관리", "layers",
                    "", () -> {
                    if (tradeRoot != null) {
                        status = "먼저 상점으로 돌아가세요";
                        return;
                    }
                    apply();
                    if (dirty) {
                        status = "먼저 저장하세요";
                        return;
                    }
                    ClientSync.manage();
                }), entry("환경 설정", "settings", "", "UI 설정"), new MenuEntry("ESC 종료 확인: " + (l.confirmExit ? "ON" : "OFF"), "close", "", () -> {
                    checkpoint();l.confirmExit = !l.confirmExit;dirty = true;
                }), new MenuEntry("편집기 닫기", "close", "Esc", this::onClose));
                case 1 -> List.of(new MenuEntry("실행 취소", "recover", "Ctrl+Z", () -> restore(undo, redo)), new MenuEntry("다시 실행",
                    "redo", "Ctrl+Y", () -> restore(redo, undo)), new MenuEntry("복사", "duplicate", "Ctrl+C", this::copySelection),
                    new MenuEntry("붙여넣기", "paste", "Ctrl+V", this::pasteSelection),
                    new MenuEntry("디자인 복사", "duplicate", "", this::copyDesign),
                    new MenuEntry("디자인 붙여넣기", "paste", "", this::pasteDesign),
                    new MenuEntry("그룹 단위 선택: " + (prefs.selectGroupOnCanvas ? "ON" : "OFF"), "layers", "Alt: 개별", () -> {
                        prefs.selectGroupOnCanvas = !prefs.selectGroupOnCanvas;
                        savePrefs();
                    }), entry("삭제", "delete", "", "삭제"), entry("맨 앞으로",
                    "layers", "", "맨 앞으로"), new MenuEntry("정렬 / 균등 배치", "align", "", this::openAlignment), new MenuEntry("레이어 관리",
                    "layers", "", () -> {
                    apply();
                    minecraft.setScreen(new Layers(this));
                }), entry("임시 복구", "recover", "", "임시 복구"));
                case 2 -> List.of(new MenuEntry("요소 추가 / 검색", "element_add", "", () -> minecraft.setScreen(new ElementMenu(this))),
                    new MenuEntry("GUI 변수 관리", "settings", "", this::openVariables), new MenuEntry("입력 요소 설정", "text", "", this::openInputSettings),
                    new MenuEntry("스크롤 컨테이너", "scroll", "", this::addScroll), new MenuEntry("스크롤 관리 / 편집", "scroll",
                    "", this::openScrollTools), new MenuEntry("동적 리스트 / API", "link", "", () -> {
                    Element v = scrollTargetFor(selected);
                    if (v == null && !activeFolder.isBlank())
                        v = ScrollScene.marker(l, currentPage, activeFolder);
                    openDynamic(v, this);
                }), new MenuEntry("데이터 연결 / 카드 편집", "link", "", () -> {
                    Element v = bindingTargetFor(selected);
                    if (v == null && !activeFolder.isBlank())
                        v = ScrollScene.marker(l, currentPage, activeFolder);
                    openBindings(v, this, selected);
                }), new MenuEntry("선택 레이어 넣기", "folder_add", "", this::attachSelectionToScroll), entry("요소 설정", "settings",
                    "", "요소 설정"));
                case 3 -> List.of(entry("미리보기", "eye", "F" + (prefs.previewKey - 289), "미리보기"), entry("텍스처 새로고침", "recover",
                    "", "새로고침"), new MenuEntry("중앙 가이드: " + (prefs.guides ? "ON" : "OFF"), "focus", "", () -> {
                    prefs.guides = !prefs.guides;
                    savePrefs();
                }), new MenuEntry("GUI 외곽선: " + (prefs.artboard ? "ON" : "OFF"), "canvas", "", () -> {
                    prefs.artboard = !prefs.artboard;
                    savePrefs();
                }), new MenuEntry("눈금자: " + (prefs.rulers ? "ON" : "OFF"), "ruler", "Ctrl+R", () -> {
                    prefs.rulers = !prefs.rulers;
                    savePrefs();
                }), new MenuEntry("사용자 가이드: " + (prefs.customGuides ? "ON" : "OFF"), "ruler", "Ctrl+;", () -> {
                    prefs.customGuides = !prefs.customGuides;
                    savePrefs();
                }), new MenuEntry("사용자 가이드 전체 삭제", "delete", "", this::clearUserGuides), new MenuEntry("캔버스 배율 입력", "zoom", "", this::zoomInput),
                    new MenuEntry("캔버스 초기화", "recover", "Home", this::resetCanvas), new MenuEntry("선택 요소 중심", "focus", "F", this::focusCanvas),
                    new MenuEntry("도구 숨기기", "hidden", "F1", () -> cleanView = true), new MenuEntry("오른쪽 패널 표시 / 숨김", "panel",
                    "", () -> changeDock(() -> prefs.dockHidden = !prefs.dockHidden)), new MenuEntry("패널 배치 초기화", "recover",
                    "", () -> changeDock(() -> {
                    prefs.dockWidth = 150;
                    prefs.dockSplit = 180;
                    prefs.propsFold = false;
                    prefs.layersFold = false;
                    prefs.dockHidden = false;
                })));
                case 4 -> tradeRoot != null ? List.of(new MenuEntry("거래창 적용 후 돌아가기", "settings", "", this::onClose), new MenuEntry("미리보기 상품 변경",
                    "slot", "", this::chooseSample)) : List.of(new MenuEntry("상점 공용 거래창 편집", "slot", "", () -> editTemplate(null,
                    - 1)), entry("이전 페이지", "prev", "", "<"), entry("다음 페이지", "next", "", ">"), entry("페이지 추가", "element_add", "", "+ 페이지"),
                    entry("페이지 삭제", "delete", "", "페이지 삭제"), entry("페이지 복제", "duplicate", "", "페이지 복제"));
                case 5 -> List.of(new MenuEntry("색상 팔레트 / 디자인 프리셋","surface","",this::openPalette),new MenuEntry("표면 디자인 관리", "surface", "", () -> {
                    apply();
                    minecraft.setScreen(new DesignWorkspace(this, false));
                }), new MenuEntry("툴팁 디자인 관리", "tooltip", "", () -> {
                    apply();
                    minecraft.setScreen(new DesignWorkspace(this, true));
                }), new MenuEntry("GUI 배경 효과", "image", "", () -> {
                    apply();
                    minecraft.setScreen(new BackgroundPanel(this));
                }), new MenuEntry(windows.mark("character") + "문자 편집 창", "text", "", () -> toggleInspector(true)),
                    new MenuEntry(windows.mark("font") + "폰트 라이브러리", "text", "", this::toggleFonts),
                    new MenuEntry(windows.mark("color") + "색상 선택", "surface", "", this::toggleColor));
                case 6 -> List.of(new MenuEntry("선택 요소 연출 / 조건", "motion", "", this::openMotion),
                new MenuEntry("고급 표시 조건 (AND / OR)", "settings", "", this::openVisibility), new MenuEntry("클릭 이벤트 / 순차 실행", "timeline", "", this::openClickEvents),
                new MenuEntry("애니메이션 타임라인", "timeline", "", this::openTimeline), new MenuEntry("GUI 전체 전환 연출", "transition", "", () -> {
                    if (tradeRoot != null) return;
                    apply();
                    minecraft.setScreen(new SceneMotionPanel(this, null));
                }), new MenuEntry("그룹 전체 연출", "group_motion", "", this::openGroupMotion),
                new MenuEntry("이벤트 알림 설정", "notice", "", () -> {
                    if (tradeRoot != null) return;
                    apply();
                    minecraft.setScreen(new NoticePanel(this));
                }));
                case 7 -> List.of(new MenuEntry("반응형 GUI / 앵커", "anchor", "", () -> {
                    if (tradeRoot != null) return;
                    apply();
                    minecraft.setScreen(new ResponsivePanel(this));
                }),
                new MenuEntry("컴포넌트 라이브러리", "components", "", () -> {
                    if (tradeRoot != null) return;
                    apply();
                    minecraft.setScreen(new ComponentLibraryPanel(this));
                }), new MenuEntry("사용자 캔버스 설정", "canvas", "", () -> {
                    if (tradeRoot != null) return;
                    apply();
                    minecraft.setScreen(new RuntimeCanvasPanel(this));
                }),
                    new MenuEntry("요소 자동 크기 / 간격", "resize", "", () -> { if (tradeRoot == null) { apply(); minecraft.setScreen(new ResponsiveSizingPanel(this)); } }),
                    new MenuEntry("해상도 배치 미리보기", "monitor", "", () -> { if (tradeRoot == null) { apply(); minecraft.setScreen(new ResponsivePreviewPanel(this)); } }),
                    new MenuEntry(windows.mark("transform") + "변형 창", "resize", "", () -> toggleInspector(false)),
                    new MenuEntry(windows.mark("alignment") + "정렬 및 간격", "align", "", this::toggleAlignment));
                case 8 -> List.of(new MenuEntry((showProps() ? "✓ " : "□ ") + "속성 패널", "panel", "", () -> changeDock(() -> {
                    boolean was = showProps();
                    prefs.dockHidden = false;
                    prefs.propsFold = was;
                })), new MenuEntry((showLayers() ? "✓ " : "□ ") + "레이어 패널", "layers", "", () -> changeDock(() -> {
                    boolean was = showLayers();
                    prefs.dockHidden = false;
                    prefs.layersFold = was;
                })), new MenuEntry("자동 도킹: " + (prefs.floatingDocking ? "ON" : "OFF"), "dock",
                    "", () -> {
                    prefs.floatingDocking = !prefs.floatingDocking;
                    savePrefs();
                }), new MenuEntry("모든 창 도킹 해제", "undock", "", windows::undockAll), new MenuEntry("모든 독립 창 닫기", "close", "", windows::closeAll),
                    new MenuEntry("작업 공간 초기화", "recover", "", this::resetWorkspace));
                case 9 -> List.of(new MenuEntry("API / 애드온 관리", "addon", "", () -> openAddonCenter(false)), new MenuEntry("선택 요소 개별 연결",
                    "link", "", () -> {
                    Element v = scrollTargetFor(selected);
                    if (v == null && !activeFolder.isBlank())
                        v = ScrollScene.marker(l, currentPage, activeFolder);
                    openDynamic(v, this);
                }), new MenuEntry("상점 상품 관리", "slot", "", () -> openAddonCenter(true)), entry("경제 방식 변경", "slot", "", "경제"));
                default -> List.of(new MenuEntry("단축키 안내", "keyboard", "", () -> minecraft.setScreen(new ShortcutHelp(this))),
                    new MenuEntry("스크롤 사용 / 관리", "scroll", "", this::openScrollTools), new MenuEntry("버전 1.0.0", "",
                    "", null));
            };
            if (!shopEnabled())
                entries = entries.stream().filter(e -> !List.of("상점 공용 거래창 편집", "경제 방식 변경", "상점 상품 관리", "미리보기 상품 변경").contains(e.label())).toList();
            return entries;
        }

        int popupX() {
            return Math.max(0, Math.min(menuX(openMenu), width - 208));
        }

        final String[] quickLabels = {
            "왼쪽 정렬", "가로 중앙 정렬", "오른쪽 정렬", "상단 정렬", "세로 중앙 정렬", "하단 정렬", "가로 균등 간격", "세로 균등 간격"
        };
        boolean quickCanvas = false;

        int quickX() {
            return menuX(menuNames.length) + 8;
        }

        boolean quickFits() {
            return quickX() + 9 * 19 < width - 4;
        }

        void quickIcon(GuiGraphics g, int x, int y, int k, int c) {
            if (k < 6) {
                boolean horizontal = k >= 3;
                int a = k % 3;
                for (int j = 0; j < 3; j++) {
                    int n = 5 + j * 2, pos = a == 0 ? 3 : a == 1 ? (16 - n) / 2 : 13 - n;
                    if (horizontal)
                        g.fill(x + 2 + j * 5, y + pos, x + 5 + j * 5, y + pos + n, c);
                    else
                        g.fill(x + pos, y + 2 + j * 5, x + pos + n, y + 5 + j * 5, c);
                }
                int line = a == 0 ? 2 : a == 1 ? 8 : 14;
                if (horizontal)
                    g.fill(x + 1, y + line, x + 16, y + line + 1, c);
                else
                    g.fill(x + line, y + 1, x + line + 1, y + 16, c);
            } else {
                for (int j = 0; j < 3; j++) {
                    if (k == 6)
                        g.fill(x + 2 + j * 5, y + 4, x + 5 + j * 5, y + 12, c);
                    else
                        g.fill(x + 4, y + 2 + j * 5, x + 12, y + 5 + j * 5, c);
                }
            }
        }

        void drawQuick(GuiGraphics g, int mx, int my) {
            if (!quickFits())
                return;
            int count = alignmentTargets().size();
            if (count == 0)
                return;
            int start = quickX();
            for (int k = 0; k < 9; k++) {
                int x = start + k * 19;
                boolean enabled = k == 8 || count >= (k >= 6 ? 3 : quickCanvas ? 1 : 2);
                boolean hover = mx >= x && mx < x + 18 && my >= 1 && my < 17;
                EditorTheme.rounded(g, x, 1, 18, 16, 3, hover && enabled ? 0xff40536a : 0xff303640);
                int c = enabled ? 0xffdce6f3 : 0xff69727e;
                if (k == 8)
                    g.drawCenteredString(font, quickCanvas ? "C" : "S", x + 9, 5, c);
                else
                    quickIcon(g, x + 1, 1, k, c);
                if (hover && prefs.tips && openMenu < 0) {
                    String t = k == 8 ? "정렬 기준: " + (quickCanvas ? "캔버스" : "선택 영역") : quickLabels[k] + (enabled ? "" : " · 선택 부족");
                    int w = font.width(t) + 12, tx = Math.max(0, Math.min(width - w, x));
                    g.pose().pushPose();
                    try {
                        g.pose().translate(0, 0, 60);
                        EditorTheme.popup(g, tx, 20, w, 18, prefs.shadows);
                        g.drawString(font, t, tx + 6, 25, 0xffe4e8ef, false);
                    } finally {
                        g.pose().popPose();
                    }
                }
            }
        }

        boolean quickClick(double x, double y, int b) {
            if (b != 0 || !quickFits() || group.isEmpty() || y < 1 || y >= 17 || x < quickX() || x >= quickX() + 171)
                return false;
            int k = (int)(x - quickX()) / 19;
            if (k == 8)
                quickCanvas = !quickCanvas;
            else {
                apply();
                alignSelection(k, quickCanvas);
            }
            menuSound();
            return true;
        }

        void drawMenu(GuiGraphics g, int mx, int my) {
            g.pose().pushPose();
            try {
                g.pose().translate(0, 0, 400);
                g.fill(0, 0, width, 18, 0xff292d34);
                g.fill(0, 17, width, 18, 0xff46505e);
                for (int i = 0; i < menuNames.length; i++) {
                    int x = menuX(i), w = menuWidth(i);
                    if (i == openMenu || mx >= x && mx < x + w && my >= 0 && my < 18)
                        EditorTheme.rounded(g, x, 1, w, 16, 3, 0xff40536a);
                    g.drawString(font, menuNames[i], x + menuPadding() / 2, 5, 0xffe4e8ef, false);
                }
                drawQuick(g, mx, my);
                if (openMenu >= 0) {
                    var rows = menuEntries(openMenu);
                    int x = popupX();
                    int visible=Math.min(menuRows(),rows.size());
                    menuOffset=Math.max(0,Math.min(menuOffset,rows.size()-visible));
                    EditorTheme.popup(g, x, 18, 208, 4 + visible * 19, prefs.shadows);
                    for (int i = 0; i < visible; i++) {
                        var e = rows.get(i+menuOffset);
                        int y = 20 + i * 19;
                        if (mx >= x && mx < x + 208 && my >= y && my < y + 19)
                            EditorTheme.rounded(g, x + 2, y, 204, 19, 4, 0xff40536a);
                        if (!e.icon().isEmpty())
                            icon(g, e.icon(), x + 6, y + 3, 13);
                        g.drawString(font, layerEllipsis(e.label(), Math.max(0, 174 - (e.shortcut().isEmpty() ? 0 : font.width(e.shortcut()) + 6))), x + 25, y + 6, e.action() == null ? 0xff88919d : 0xffe4e8ef, false);
                        g.drawString(font, e.shortcut(), x + 201 - font.width(e.shortcut()), y + 6, 0xffaab5c2, false);
                    }
                    if(rows.size()>visible){
                        int h=visible*19,knob=Math.max(8,h*visible/rows.size());
                        int shift=(h-knob)*menuOffset/Math.max(1,rows.size()-visible);
                        g.fill(x+205,20,x+207,20+h,0xff3b4551);
                        g.fill(x+205,20+shift,x+207,20+shift+knob,0xff9cb5d2);
                    }
                }
            } finally {
                g.pose().popPose();
            }
        }

        boolean menuClick(double x, double y, int b) {
            if (y >= 0 && y < 18) {
                if (openMenu < 0 && quickClick(x, y, b))
                    return true;
                if (b == 0) {
                    int next = - 1;
                    for (int i = 0; i < menuNames.length; i++)
                        if (x >= menuX(i) && x < menuX(i) + menuWidth(i))
                            next = i;
                    openMenu = next == openMenu ? - 1 : next;
                    menuOffset=0;
                    if (next >= 0)
                        menuSound();
                }
                return true;
            }
            if (openMenu < 0)
                return false;
            int px = popupX();
            var rows = menuEntries(openMenu);
            int row = (int) Math.floor((y - 20) / 19);
            openMenu = - 1;
            if (b == 0 && x >= px && x < px + 208 && row >= 0 && row < Math.min(menuRows(),rows.size()) && row+menuOffset<rows.size()) {
                var e = rows.get(row+menuOffset);
                if (e.action() != null) {
                    menuSound();
                    e.action().run();
                }
            }
            return true;
        }

        void layerFooter(String label, String iconId, int x, int w, Runnable action) {
            StudioButton b = new StudioButton(label, x, height - 25, w, 20, action);
            b.iconName = iconId;
            b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(label)));
            addRenderableWidget(b);
        }

        void button(String s, int x, int y, int w, Runnable r) {
            if (tradeRoot != null && List.of("<", ">", "+ 페이지", "페이지 삭제", "페이지 복제", "경제", "임시 복구").contains(s))
                return;
            menuActions.put(s, r);
            String ti = toolIcon(s);
            if (!ti.isEmpty())
                menuActions.put(ti, r);
            if (y <= 4)
                return;
            StudioButton b;
            if (wideDock() && x == 4 && y >= 34 && !toolIcon(s).isEmpty()) {
                int i = toolIndex++;
                b = new StudioButton(s, 4, 22 + i * (toolSize() + 3), toolSize(), toolSize(), r);
                b.iconName = toolIcon(s);
                if (prefs.tips)
                    b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(s)));
            } else
                b = new StudioButton(s, x, y, w, 20, r);
            addRenderableWidget(b);
        }

        protected void init() {
            setupUi();
            AddonClient.poll();
            shownModules = AddonClient.state();
            toolIndex = 0;
            invalidateBindings();
            windows.resize();
            openMenu = - 1;
            menuActions.clear();
            if (l.canvasW <= 0) {
                l.canvasW = Math.max(1, minecraft.getWindow().getGuiScaledWidth() - 300);
                l.canvasH = Math.max(1, minecraft.getWindow().getGuiScaledHeight() - 56);
            }
            if (preview) {
                if(parent==null&&tradeRoot==null&&personalVariables==null)personalVariables=new PersonalVariables(this);
                return;
            }
            if (!wideDock()) {
                layerDock = true;
                legacyInit();
                return;
            }
            layerDock = showLayers();
            liveFields.clear();
            numberBounds.clear();
            liveBound = null;
            value = null;
            command = null;
            geometry = new EditBox[4];
            search = null;
            button("<", pageBarX() + 0, height - 25, 24, () -> {
                apply();
                currentPage = Math.max(1, currentPage - 1);
                select(null);
                if (wideDock())
                    rebuildWidgets();
            });
            button(">", pageBarX() + 26, height - 25, 24, () -> {
                apply();
                currentPage = Math.min(l.pages, currentPage + 1);
                select(null);
                if (wideDock())
                    rebuildWidgets();
            });
            button("+ 페이지", pageBarX() + 52, height - 25, 48, () -> {
                apply();
                checkpoint();
                if (l.pages < 100)
                    currentPage = ++ l.pages;
                select(null);
                if (wideDock())
                    rebuildWidgets();
            });
            button("페이지 삭제", pageBarX() + 102, height - 25, 62, () -> {
                if (l.pages <= 1)
                    return;
                apply();
                int deleted = currentPage;
                minecraft.setScreen(new StudioConfirm(ok -> {
                    if (ok) {
                        checkpoint();
                        l.elements.removeIf(a -> a.page == deleted);
                        l.folders.removeIf(f -> f.page == deleted);
                        for (Folder f : l.folders)
                            if (f.page > deleted)
                                f.page--;
                        for (Element a : l.elements) {
                            if (a.page > deleted)
                                a.page--;
                            if (a.tradePage == deleted)
                                a.tradePage = 0;
                            else if (a.tradePage > deleted)
                                a.tradePage--;
                            ClickSequences.pageChanged(a,deleted,0,true);
                            if (a.targetPage == deleted)
                                a.targetPage = 0;
                            else if (a.targetPage > deleted)
                                a.targetPage--;
                        }
                        l.pages--;
                        currentPage = Math.min(deleted, l.pages);
                        selected = null;
                        dirty = true;
                    }
                    minecraft.setScreen(this);
                }, Component.literal("페이지 삭제"), Component.literal(deleted + "번 페이지를 삭제하시겠습니까?")));
            });
            int y = 34;
            for (String t : List.of("image", "text", "button")) {
                button(switch (t) {
                    case "image" -> "▧ 이미지";
                    case "text" -> "T 텍스트";
                    case "button" -> "▣ 버튼";
                    default -> "◇ 상품";
                }, 4, y, 90, () -> {
                    if (t.equals("image")) {
                        chooseImage();
                        return;
                    }
                    apply();
                    checkpoint();
                    Element a = new Element();
                    a.page = currentPage;
                    a.type = t;
                    a.value = t.equals("image") ? "background.png" : t.equals("slot") ? "minecraft:diamond" : t;
                    SurfaceStyle.newElement(a);
                    l.elements.add(a);
                    select(a);
                });
                y += 23;
            }
            y = moduleButtons(y);
            button("삭제", 4, y, 90, this::confirmDelete);
            button("저장", 4, 2, 38, () -> {
                persist();
            });
            button("미리보기", 44, 2, 54, () -> {
                previewEditor();
            });
            button("맨 앞으로", 100, 2, 54, () -> {
                if (selected != null) {
                    checkpoint();
                    l.elements.remove(selected);
                    l.elements.add(selected);
                }
            });
            button("새로고침", 156, 2, 54, () -> {
                releaseTextures();
            });
            if (shopEnabled())
                button("경제", 212, 2, 36, () -> {
                    checkpoint();
                    l.economy = switch (l.economy) {
                        case "default" -> "internal";
                        case "internal" -> "vault";
                        case "vault" -> "auto";
                        default -> "default";
                    };
                    status = "경제: " + l.economy;
                });
            button("요소 설정", 4, 172, 90, () -> {
                if (selected != null) {
                    apply();
                    minecraft.setScreen(new Properties(this, selected));
                }
            });
            button("페이지 복제", pageBarX() + 166, height - 25, 62, this::duplicatePage);
            button("임시 복구", 4, 288, 90, this::recoverDraft);
            button("UI 설정", 250, 2, 54, () -> {
                apply();
                minecraft.setScreen(new UiSettings(this));
            });
            int px = panelX() + 4;
            int half = (panelWidth() - 12) / 2;
            if (liveActive()) {
                liveWidgets(px, half);
            } else if (showProps()) {
                value = new StudioField(font, px, 51, panelWidth() - 10, 18, Component.literal("Value"));
                value.setMaxLength(512);
                addRenderableWidget(value);
                command = new StudioField(font, px, 81, panelWidth() - 10, 18, Component.literal("Command"));
                command.setMaxLength(512);
                addRenderableWidget(command);
                for (int i = 0; i < 4; i++) {
                    geometry[i] = new StudioField(font, px + (i % 2) * (half + 2), 113 + (i / 2) * 30, half, 18, Component.literal("XYWH"));
                    geometry[i].setMaxLength(6);
                    addRenderableWidget(geometry[i]);
                }
                button(liveEligible() ? "문자 편집" : "적용", px, 168, half, () -> {
                    if (liveEligible())
                        liveToggle();
                    else
                        apply();
                });
                button("상세", px + half + 2, 168, half, () -> {
                    if (selected != null) {
                        apply();
                        minecraft.setScreen(new Properties(this, selected));
                    }
                });
            }
            if (showLayers()) {
                int bw = Math.max(20, (panelWidth() - 14) / 5);
                layerFooter("그룹 추가", "folder_add", px, bw, this::newFolder);
                layerFooter("요소 추가", "element_add", px + bw, bw, () -> minecraft.setScreen(new ElementMenu(this)));
                layerFooter("복제", "duplicate", px + bw * 2, bw, this::duplicateFolderOrSelection);
                layerFooter("그룹 해제", "folder_remove", px + bw * 3, bw, this::removeFolder);
                layerFooter("삭제", "delete", px + bw * 4, bw, this::confirmDelete);
                search = new StudioField(font, px, splitY() + 22, panelWidth() - 10, 18, Component.literal("레이어 검색"));
                search.setValue(query);
                search.setResponder(v -> {
                    query = v;
                    layerOffset = 0;
                });
                addRenderableWidget(search);
            }
            int tabs = Math.max(0, ((zoomBar() ? zoomX() - 4 : panelX()) - pageBarX() - 230) / 34);
            int first = Math.max(1, currentPage - tabs / 2);
            for (int i = 0; i < tabs && first + i <= l.pages; i++) {
                int page = first + i;
                button((page == currentPage ? "•" : "") + page, pageBarX() + 230 + i * 34, height - 25, 32, () -> {
                    apply();
                    currentPage = page;
                    select(null);
                    rebuildWidgets();
                });
            }
            refreshSelection(selected);
        }

        void legacyInit() {
            if (l.canvasW <= 0) {
                l.canvasW = Math.max(1, minecraft.getWindow().getGuiScaledWidth() - 300);
                l.canvasH = Math.max(1, minecraft.getWindow().getGuiScaledHeight() - 56);
            }
            if (preview)
                return;
            search = null;
            button("<", 4, 196, 42, () -> {
                apply();
                currentPage = Math.max(1, currentPage - 1);
                select(null);
                if (wideDock())
                    rebuildWidgets();
            });
            button(">", 50, 196, 42, () -> {
                apply();
                currentPage = Math.min(l.pages, currentPage + 1);
                select(null);
                if (wideDock())
                    rebuildWidgets();
            });
            button("+ 페이지", 4, 219, 90, () -> {
                apply();
                checkpoint();
                if (l.pages < 100)
                    currentPage = ++ l.pages;
                select(null);
                if (wideDock())
                    rebuildWidgets();
            });
            button("페이지 삭제", 4, 242, 90, () -> {
                if (l.pages <= 1)
                    return;
                apply();
                int deleted = currentPage;
                minecraft.setScreen(new StudioConfirm(ok -> {
                    if (ok) {
                        checkpoint();
                        l.elements.removeIf(a -> a.page == deleted);
                        l.folders.removeIf(f -> f.page == deleted);
                        for (Folder f : l.folders)
                            if (f.page > deleted)
                                f.page--;
                        for (Element a : l.elements) {
                            if (a.page > deleted)
                                a.page--;
                            if (a.tradePage == deleted)
                                a.tradePage = 0;
                            else if (a.tradePage > deleted)
                                a.tradePage--;
                            ClickSequences.pageChanged(a,deleted,0,true);
                            if (a.targetPage == deleted)
                                a.targetPage = 0;
                            else if (a.targetPage > deleted)
                                a.targetPage--;
                        }
                        l.pages--;
                        currentPage = Math.min(deleted, l.pages);
                        selected = null;
                        dirty = true;
                    }
                    minecraft.setScreen(this);
                }, Component.literal("페이지 삭제"), Component.literal(deleted + "번 페이지를 삭제하시겠습니까?")));
            });
            int y = 30;
            for (String t : List.of("image", "text", "button")) {
                button(switch (t) {
                    case "image" -> "+ 이미지";
                    case "text" -> "+ 텍스트";
                    case "button" -> "+ 버튼";
                    default -> "+ 상품";
                }, 4, y, 90, () -> {
                    if (t.equals("image")) {
                        chooseImage();
                        return;
                    }
                    apply();
                    checkpoint();
                    Element a = new Element();
                    a.page = currentPage;
                    a.type = t;
                    a.value = t.equals("image") ? "background.png" : t.equals("slot") ? "minecraft:diamond" : t;
                    SurfaceStyle.newElement(a);
                    l.elements.add(a);
                    select(a);
                });
                y += 23;
            }
            y = moduleButtons(y);
            button("삭제", 4, y, 90, this::confirmDelete);
            button("저장", 4, 4, 60, () -> {
                persist();
            });
            button("미리보기", 68, 4, 65, () -> {
                previewEditor();
            });
            button("맨 앞으로", 137, 4, 55, () -> {
                if (selected != null) {
                    checkpoint();
                    l.elements.remove(selected);
                    l.elements.add(selected);
                }
            });
            button("새로고침", 196, 4, 65, () -> {
                releaseTextures();
            });
            button("UI 설정", 314, 4, 65, () -> {
                apply();
                minecraft.setScreen(new UiSettings(this));
            });
            if (shopEnabled())
                button("경제", 265, 4, 45, () -> {
                    checkpoint();
                    l.economy = switch (l.economy) {
                        case "default" -> "internal";
                        case "internal" -> "vault";
                        case "vault" -> "auto";
                        default -> "default";
                    };
                    status = "경제: " + l.economy;
                });
            button("요소 설정", 4, 172, 90, () -> {
                if (selected != null) {
                    apply();
                    minecraft.setScreen(new Properties(this, selected));
                }
            });
            button("페이지 복제", 4, 265, 90, this::duplicatePage);
            button("임시 복구", 4, 288, 90, this::recoverDraft);
            int px = Math.max(100, width - 146);
            button(layerDock ? "속성 보기" : "레이어 보기", px, 29, 140, this::toggleDock);
            if (layerDock) {
                value = null;
                command = null;
                geometry = new EditBox[4];
                button("위로", px, height - 48, 45, () -> dockMove(1));
                button("아래로", px + 47, height - 48, 45, () -> dockMove(- 1));
                button("상세", px + 94, height - 48, 46, () -> {
                    apply();
                    minecraft.setScreen(new Layers(this));
                });
                button("이전", px, height - 25, 68, () -> {
                    layerOffset -= dockCount();
                    dockClamp();
                });
                button("다음", px + 70, height - 25, 68, () -> {
                    layerOffset += dockCount();
                    dockClamp();
                });
                return;
            }
            value = new StudioField(font, px, 65, 140, 20, Component.literal("Value"));
            value.setMaxLength(512);
            addRenderableWidget(value);
            command = new StudioField(font, px, 105, 140, 20, Component.literal("Command"));
            command.setMaxLength(512);
            addRenderableWidget(command);
            button("적용", px, 128, 140, this::apply);
            for (int i = 0; i < 4; i++) {
                geometry[i] = new StudioField(font, px + (i % 2) * 70, 166 + (i / 2) * 34, 66, 20, Component.literal("XYWH"));
                geometry[i].setMaxLength(6);
                addRenderableWidget(geometry[i]);
            }
            button("중앙 정렬", px, 234, 140, () -> {
                if (selected != null) {
                    apply();
                    checkpoint();
                    selected.x = (cw() - selected.w) / 2;
                    selected.y = (ch() - selected.h) / 2;
                    select(selected);
                }
            });
            button("복제", px, 257, 68, () -> {
                if (selected != null) {
                    apply();
                    checkpoint();
                    Element a = G.fromJson(G.toJson(selected), Element.class);
                    a.stockId = "";
                    String oldId=a.mediaId;
                    a.mediaId = UUID.randomUUID().toString();
                    if(oldId!=null){TimelineMotion.remap(a.timeline,Map.of(oldId,a.mediaId));ClickSequences.remap(a,Map.of(oldId,a.mediaId));}
                    if (ScrollScene.isScroll(a)) {
                        Folder f = new Folder();
                        f.id = UUID.randomUUID().toString();
                        f.name = "스크롤 컨테이너 복제";
                        f.page = a.page;
                        l.folders.add(f);
                        a.layerGroup = f.id;
                        a.layerGroupName = f.name;
                    }
                    a.x += 8;
                    a.y += 8;
                    l.elements.add(a);
                    select(a);
                }
            });
            button("뒤로", px + 70, 257, 68, () -> {
                if (selected != null) {
                    checkpoint();
                    l.elements.remove(selected);
                    l.elements.add(0, selected);
                }
            });
            button("잠금 전환", px, 280, 140, () -> {
                if (selected != null) {
                    apply();
                    checkpoint();
                    selected.locked = !selected.locked;
                    status = selected.locked ? "요소 잠금" : "잠금 해제";
                }
            });
            button("실행 취소", px, 303, 68, () -> restore(undo, redo));
            button("다시 실행", px + 70, 303, 68, () -> restore(redo, undo));
            select(selected);
        }

        void select(Element a) {
            activeFolder = "";
            group.clear();
            if (a != null)
                group.add(a);
            refreshSelection(a);
        }

        void refreshSelection(Element a) {
            Element old = selected;
            selected = a;
            if (wideDock() && showProps() && old != a) {
                propScroll = 0;
                fillOpen = false;
                rebuildWidgets();
                return;
            }
            if (value != null) {
                value.setValue(a == null ? "" : a.value);
                command.setValue(a == null ? "" : a.command);
                if (geometry[0] != null) {
                    int[] v = a == null ? new int[4] : new int[] {
                        a.x, a.y, a.w, a.h
                    };
                    for (int i = 0; i < 4; i++)
                        geometry[i].setValue(a == null ? "" : Integer.toString(v[i]));
                }
            }
        }

        void apply() {
            if (selected != null && value != null) {
                int[] v = {
                    selected.x, selected.y, selected.w, selected.h
                };
                try {
                    for (int i = 0; i < 4; i++)
                        v[i] = Integer.parseInt(geometry[i].getValue());
                } catch (Exception ignored) {}
                v[2] = Math.max(1, Math.min(4096, v[2]));
                v[3] = Math.max(1, Math.min(4096, v[3]));
                if (!Objects.equals(selected.value, value.getValue()) || !Objects.equals(selected.command, command.getValue()) || selected.x != v[0]
                    || selected.y != v[1] || selected.w != v[2] || selected.h != v[3]) {
                    checkpoint();
                    selected.value = value.getValue();
                    selected.command = command.getValue();
                    selected.x = v[0];
                    selected.y = v[1];
                    selected.w = v[2];
                    selected.h = v[3];
                }
            }
        }

        final Map<String, GifTexture> gifs = new HashMap<>();
        final Set<String> failedGifs = new HashSet<>();

        boolean drawMedia(GuiGraphics g, Element a, int x, int y, int w, int h) {
            if (a.value.endsWith(".mp4"))
                return VideoTexture.draw(g, a, a.value, a.mediaAuto, a.mediaLoop, a.mediaSpeed, VideoTexture.muted(a) ? 0 : VideoTexture.volume(a),
                    a.mediaQuality, a.mediaFps, x, y, w, h);
            if (!a.value.endsWith(".gif"))
                return drawPng(g, a.value, x, y, w, h);
            var e = MediaCache.get(a.value, false);
            if (e.gif == null)
                return false;
            if (a.playback == null)
                a.playback = new Playback();
            long t = a.playback.time(minecraft.screen, a.mediaAuto, a.mediaLoop, a.mediaSpeed, e.gif.duration);
            e.gif.drawAt(g, x, y, w, h, t);
            return true;
        }

        boolean drawPng(GuiGraphics g, String f, int x, int y, int w, int h) {
            return MediaCache.draw(g, f, x, y, w, h);
        }

        void releaseTextures() {
            VideoTexture.clear();
        }

        public void removed() {
            inlineInput=null;if(personalVariables!=null)personalVariables.flush();
            dynamicClient.close();
            scrollScene.cancel();
            sliderDrag = null;
            windows.suspend();
            layerMenuTarget = null;
            openMenu = - 1;
            menuCapture = false;
            marquee = false;
            drag = false;
            panning = false;
            runtimeView.cancel();
            scrollDrag = false;
            cancelLayerDrag();
            releaseTextures();
        }

        public boolean isPauseScreen() {
            return false;
        }

        void paintPageElement(GuiGraphics g, Element a, int x, int y, int mx, int my, List<Element> frameElements, boolean hoverAllowed) {
            if(!preview){paintSizedElement(g,a,x,y,mx,my,frameElements,hoverAllowed);return;}
            var dimensions=responsiveRuntime.size(a);
            int w=a.w,h=a.h;
            try{a.w=dimensions.w();a.h=dimensions.h();paintSizedElement(g,a,x,y,mx,my,frameElements,hoverAllowed);}
            finally{a.w=w;a.h=h;}
        }

        void paintSizedElement(GuiGraphics g, Element a, int x, int y, int mx, int my, List<Element> frameElements, boolean hoverAllowed) {
            double lx = (mx - bx()) / scale(), ly = (my - by()) / scale();
            double centerX = x + a.w / 2.0, centerY = y + a.h / 2.0;
            ElementMotion.Frame motion = ElementMotion.Frame.IDENTITY;
            if (preview && motionRuntime.animated(a)) {
                motion = motionRuntime.paint(a, x, y, lx, ly, hoverAllowed,
                    org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), 0) == 1);
                if (!motion.draw()) return;
                double[] inverse = motion.inverse(lx,ly,centerX,centerY);
                lx=inverse[0];ly=inverse[1];
                hoverAllowed &= motion.interactive();
            }
            // Item models and video use independent render pipelines; they retain geometric motion only.
            final double fadeOpacity = ("text".equals(a.type) || "button".equals(a.type)
                || "image".equals(a.type) && !a.value.endsWith(".mp4")) ? motion.opacity() : 1;
            String bound = boundValue(a);
            if (preview && hoverAllowed && rotatedHit(a,lx,ly,x,y,a.w,a.h) && (a.tooltipDesign != null || QuestSlots.is(a) || !quickHint(a).isBlank())) {
                questHover = a;
                tipX = (int) Math.round(bx() + (centerX + motion.dx() - a.w * motion.scale() / 2) * scale());
                tipY = (int) Math.round(by() + (centerY + motion.dy() + a.h * motion.scale() / 2) * scale());
            }
            g.pose().pushPose();
            try {
                MotionRuntime.transform(g, motion, centerX, centerY);
                rotatePose(g, x, y, a.w, a.h, a.rotation);
                switch (a.type) {
                    case "image" -> {
                        if (!MotionPaint.texture(g, fadeOpacity, () -> drawMedia(g, a, x, y, a.w, a.h))) {
                            g.fill(x, y, x + a.w, y + a.h, MotionPaint.alpha(0xff663333,fadeOpacity));
                            if(fadeOpacity >= .02) g.drawString(font, "이미지 오류: " + a.value, x, y, MotionPaint.alpha(0xffffffff,fadeOpacity));
                        }
                    }
                    case "button" -> {
                        boolean hover = hoverAllowed && (!a.dynamicGenerated || a.dynamicSelectable) && rotatedHit(a, lx,
                            ly, x, y, a.w, a.h);
                        boolean pressed = hover && org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),
                            0) == 1;
                        if (DesignData.active(a, hover, pressed, a.runtimeDisabled) != null || !MotionPaint.texture(g, fadeOpacity, () -> drawButtonImage(g, a, frameElements,
                            hover, pressed, x, y, a.w, a.h)))
                            SurfaceRenderer.draw(g, a, x, y, a.w, a.h, hover, pressed, a.runtimeDisabled, fadeOpacity);
                        if(preview&&inlineInput!=null&&inlineInput.element==a)inlineInput.draw(g,x,y,a.w,a.h);
                        else styledText(g, font, a, bound == null ? a.value : bound, x, y, a.w, a.h, true, false, bound != null || a.dynamicGenerated, fadeOpacity);
                    }
                    case "inventory", "player_model" -> {
                        double[] pointer = localPoint(a, lx, ly, x, y, a.w, a.h);
                        if (a.type.equals("inventory")) {
                            var hovered = PlayerElements.inventory(g, a, x, y, pointer[0], pointer[1], hoverAllowed);
                            if (preview && !hovered.isEmpty()) {
                                inventoryHover = hovered;
                                inventoryHoverElement = a;
                            }
                        } else {
                            // Axis-aligned clip of all four transformed corners also works in a rotated group.
                            var matrix = g.pose().last().pose();
                            var p1 = matrix.transformPosition(new org.joml.Vector3f(x, y, 0));
                            var p2 = matrix.transformPosition(new org.joml.Vector3f(x + a.w, y, 0));
                            var p3 = matrix.transformPosition(new org.joml.Vector3f(x, y + a.h, 0));
                            var p4 = matrix.transformPosition(new org.joml.Vector3f(x + a.w, y + a.h, 0));
                            int left = (int)Math.floor(Math.min(Math.min(p1.x(), p2.x()), Math.min(p3.x(), p4.x())));
                            int top = (int)Math.floor(Math.min(Math.min(p1.y(), p2.y()), Math.min(p3.y(), p4.y())));
                            int right = (int)Math.ceil(Math.max(Math.max(p1.x(), p2.x()), Math.max(p3.x(), p4.x())));
                            int bottom = (int)Math.ceil(Math.max(Math.max(p1.y(), p2.y()), Math.max(p3.y(), p4.y())));
                            g.flush();
                            g.enableScissor(left, top, right, bottom);
                            try {
                                PlayerElements.model(g, a, x, y, pointer[0], pointer[1], hoverAllowed);
                            } finally {
                                try { g.flush(); } finally { g.disableScissor(); }
                            }
                        }
                    }
                    case "slider" -> drawSlider(g, a, frameElements, x, y, a.w, a.h);
                    case "slot", "quest_slot" -> {
                        boolean hover = hoverAllowed && (!a.dynamicGenerated || a.dynamicSelectable) && rotatedHit(a, lx,
                            ly, x, y, a.w, a.h);
                        boolean pressed = hover && org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),
                            0) == 1;
                        SurfaceRenderer.draw(g, a, x, y, a.w, a.h, hover, pressed, a.runtimeDisabled || (preview && QuestSlots.is(a) && parent == null
                            && !a.dynamicSelectable));
                        try {
                            g.pose().pushPose();
                            try {
                                g.pose().translate(x + SurfaceStyle.iconOffset(a.w, a.itemSize, a.slotCentered), y + SurfaceStyle.iconOffset(a.h,
                                    a.itemSize, a.slotCentered), 0);
                                g.pose().scale(a.itemSize / 16f, a.itemSize / 16f, 1);
                                g.renderItem(bound == null ? stack(iconSource(a)) : stack(a, bound, true), 0, 0);
                            } finally {
                                g.pose().popPose();
                            }
                        } catch (Exception ignored) {}
                        if (!QuestSlots.is(a) && shopEnabled() && a.showStock) {
                            long[] r = stockCache.get(l.elements.indexOf(a));
                            String st = a.personalLimit <= 0 && a.globalLimit <= 0 ? "무제한" : r == null ? "조회 중" : Long.toString(Math.min(a.personalLimit > 0 ? r[0] : Long.MAX_VALUE,
                                a.globalLimit > 0 ? r[1] : Long.MAX_VALUE));
                            if (st.equals("무제한"))
                                st = a.stockUnlimited;
                            int sc = 0xffffffff;
                            try {
                                sc = 0xff000000 | Integer.parseInt(a.stockColor, 16);
                            } catch (Exception ignored) {}
                            g.pose().pushPose();
                            g.pose().translate(x + a.stockX, y + a.h + a.stockY, 0);
                            float ss = Math.max(50, Math.min(200, a.stockScale)) / 100f;
                            g.pose().scale(ss, ss, 1);
                            g.drawString(font, st, 0, 0, st.equals("0") ? 0xffff7777 : sc);
                            g.pose().popPose();
                        }
                    }
                    default -> styledText(g, font, a, bound != null ? bound : a.dynamicGenerated ? a.value : mediaText(a,
                        frameElements).replace("%balance%", balanceText()).replace("%player%", minecraft.player == null ? "" : minecraft.player.getName().getString()).replace("%economy%",
                        l.economy).replace("%page%", "" + currentPage).replace("%maxpage%", "" + l.pages), x, y, a.w, a.h,
                        false, false, bound != null || a.dynamicGenerated, fadeOpacity);
                }
                if (!preview && group.contains(a)) {
                    g.renderOutline(x, y, a.w, a.h, 0xff70c9e8);
                }
            } finally {
                g.pose().popPose();
            }
        }

        void scrollBox(GuiGraphics g, ScrollScene.Box box, int color) {
            if (box.w() > 0 && box.h() > 0)
                g.fill(box.x(), box.y(), box.right(), box.bottom(), color);
        }

        void scrollBar(GuiGraphics g, Element a, ScrollScene.Bar bar) {
            SurfaceRenderer.bar(g, a, bar);
        }

        void paintScrollPage(GuiGraphics g, int mx, int my, List<Element> frameElements) {
            prepareResponsive();
            scrollScene.advance(l, currentPage, System.nanoTime());
            double lx = (mx - bx()) / scale(), ly = (my - by()) / scale();
            for (var block : scrollScene.blocks(l, currentPage)) {
                Element a = block.element;
                if (VisibilityRuntime.hidden(a))
                    continue;
                if (!block.scroll()) {
                    var shift=responsiveRuntime.shift(a);
                    paintPageElement(g, a, a.x+shift.x(), a.y+shift.y(), mx, my, frameElements, true);
                    continue;
                }
                var r = scrollScene.region(block);
                boolean scrollHover = r.hitClip(lx, ly);
                if (preview && scrollHover && a.tooltipDesign != null) {
                    questHover = a;
                    tipX = (int) Math.round(bx() + r.outer.x() * scale());
                    tipY = (int) Math.round(by() + r.outer.bottom() * scale());
                }
                SurfaceRenderer.draw(g, a, r.outer.x(), r.outer.y(), r.outer.w(), r.outer.h(), scrollHover, scrollHover && org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),
                    0) == 1, a.runtimeDisabled);
                // One scissor per container, in GUI coordinates, shared by all its contents.
                scaledScissor(g, r.clip.x(), r.clip.y(), r.clip.right(), r.clip.bottom());
                try {
                    boolean hover = r.hitClip(lx, ly) && !a.runtimeDisabled;
                    for (Element child : block.children)
                        if (r.draws(child))
                            paintPageElement(g, child, r.x(child), r.y(child), mx, my, frameElements, hover);
                } finally {
                    try {
                        g.flush();
                    } finally {
                        g.disableScissor();
                    }
                }
                scrollBar(g, a, r.vertical);
                scrollBar(g, a, r.horizontal);
            }
        }

        Element lastScrollClick;
        long lastScrollTime;

        Element quickScrollView() {
            if (preview || cleanView)
                return null;
            Element a = ScrollScene.isScroll(selected) ? selected : null;
            if (a == null && !activeFolder.isBlank())
                a = ScrollScene.marker(l, currentPage, activeFolder);
            return a != null && visible(a) ? a : null;
        }

        int[] scrollQuickBounds(Element a) {
            int qw = 112, qh = 17;
            int left = (int) Math.round(bx() + a.x * scale()), top = (int) Math.round(by() + a.y * scale());
            int right = (int) Math.round(bx() + (a.x + a.w) * scale()), bottom = (int) Math.round(by() + (a.y + a.h) * scale());
            if (right < canvasLeft() || left > canvasRight() || bottom < canvasTop() || top > canvasBottom() || canvasRight() - canvasLeft() < qw + 4)
                return null;
            return new int[] {
                Math.max(canvasLeft() + 2, Math.min(canvasRight() - qw - 2, left)), Math.max(canvasTop() + 2, Math.min(canvasBottom() - qh - 2,
                    top - qh - 14)), qw, qh
            };
        }

        void drawScrollQuick(GuiGraphics g, int mx, int my) {
            Element a = quickScrollView();
            if (a == null)
                return;
            int[] q = scrollQuickBounds(a);
            if (q == null)
                return;
            boolean hover = mx >= q[0] && mx < q[0] + q[2] && my >= q[1] && my < q[1] + q[3];
            g.pose().pushPose();
            try {
                g.pose().translate(0, 0, 200);
                EditorTheme.button(g, q[0], q[1], q[2], q[3], hover ? 0xff3f6d83 : 0xff294550, false);
                g.drawCenteredString(font, "스크롤 관리 / 편집", q[0] + q[2] / 2, q[1] + 5, 0xffd8f5f2);
            } finally {
                g.pose().popPose();
            }
        }

        boolean scrollQuickClick(double x, double y, int b) {
            if (b != 0)
                return false;
            Element a = quickScrollView();
            if (a == null)
                return false;
            int[] q = scrollQuickBounds(a);
            if (q == null || x < q[0] || x >= q[0] + q[2] || y < q[1] || y >= q[1] + q[3])
                return false;
            openScrollAt(a);
            return true;
        }

        final Map<Element, ScrollScene.Region> scrollGuides = new IdentityHashMap<>();
        long scrollGuideTime;

        ScrollScene.Region editorScrollGuide(Element a) {
            long now = System.nanoTime();
            if (scrollGuides.isEmpty() || now - scrollGuideTime >= 100_000_000L) {
                scrollGuides.clear();
                scrollGuideTime = now;
                var scene = new ScrollScene();
                for (var block : scene.blocks(l, currentPage))
                    if (block.scroll())
                        scrollGuides.put(block.element, scene.region(block));
            }
            return scrollGuides.computeIfAbsent(a, v -> ScrollAuthoring.region(l, v));
        }

        void paintEditorPage(GuiGraphics g, int mx, int my, List<Element> frameElements) {
            prepareBindings();
            // Authoring coordinates stay unchanged. Draw the mask boundary over the content
            // so layers below/right of the viewport can be positioned without scrolling.
            for (Element a : frameElements)
                if (ScrollScene.isScroll(a))
                    SurfaceRenderer.draw(g, a, a.x, a.y, a.w, a.h, false, false, false);
            for (Element a : frameElements)
                if (!ScrollScene.isScroll(a))
                    paintPageElement(g, a, a.x, a.y, mx, my, frameElements, true);
            for (Element a : frameElements)
                if (ScrollScene.isScroll(a)) {
                    var visual = editorScrollGuide(a);
                    scrollBar(g, a, visual.vertical);
                    scrollBar(g, a, visual.horizontal);
                    g.renderOutline(a.x, a.y, Math.max(1, a.w), Math.max(1, a.h), 0xff78d9d5);
                    if (!cleanView) {
                        String label = "스크롤 · " + ScrollAuthoring.direction(a);
                        if (DynamicLayout.configured(a)) {
                            var sample = BindingData.sample(l.bindingSamples, DynamicLayout.key(a), a.dynamicSource);
                            label += l.bindingShowTokens ? " · 변수" : ShopCatalog.SOURCE.equals(a.dynamicSource) ? " · 상점 상품" : sample == null ? " · 예시 값" : sample.row() == null ? " · 서버 데이터 없음" : " · 서버 조회 값";
                        }
                        if (selected == a) {
                            var r = editorScrollGuide(a);
                            int n = r.block.children.size();
                            label += " · 내용 " + n + "개 · 이동 " + r.maxX + "/" + r.maxY;
                            if (n == 0)
                                label += " · 관리에서 추가";
                            if (r.maxX > 0 || r.maxY > 0) {
                                int ew = r.clip.w() + r.maxX, eh = r.clip.h() + r.maxY;
                                g.renderOutline(a.x, a.y, Math.max(a.w, ew), Math.max(a.h, eh), 0x9978d9d5);
                            }

                        }
                        g.drawString(font, label, a.x + 2, a.y - 10, 0xff78d9d5, false);
                    }
                }
        }

        protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
            questHover = null;
            inventoryHover = net.minecraft.world.item.ItemStack.EMPTY;
            inventoryHoverElement = null;
            int realMx = mx, realMy = my;
            if (preview) sceneMotion.start(motionTime());
            if (preview && (sceneMotion.busy() || runtimeControlHit(mx, my) || runtimeView.dragButton != -1)) {
                mx = -100000;
                my = -100000;
            }
            if (!preview && !cleanView && openMenu < 0 && windows.covers(mx, my)) {
                mx = - 1000;
                my = - 1000;
            }
            if (!preview || !customBackground(g, l, currentPage, width, height))
                renderBackground(g);
            if (!preview && workspace) {
                g.fill(0, 0, width, height, EditorTheme.WORKSPACE);
                if (prefs.background.equals("checker")) {
                    for (int gx = 0; gx < width; gx += prefs.grid)
                        for (int gy = 0; gy < height; gy += prefs.grid)
                            if ((gx / prefs.grid + gy / prefs.grid) % 2 == 0)
                                g.fill(gx, gy, gx + prefs.grid, gy + prefs.grid, 0xff30343a);
                } else if (!prefs.background.equals("solid")) {
                    double step = Math.max(3, prefs.grid * zoom);
                    for (double gx = ((bx() % step) + step) % step; gx < width; gx += step)
                        g.fill((int) gx, 0, (int) gx + 1, height, 0xff242a33);
                    for (double gy = ((by() % step) + step) % step; gy < height; gy += step)
                        g.fill(0, (int) gy, width, (int) gy + 1, 0xff242a33);
                }
            }
            if (!preview)
                scaledScissor(g, canvasLeft(), canvasTop(), canvasRight(), canvasBottom());
            g.pose().pushPose();
            g.pose().translate(bx(), by(), 0);
            g.pose().scale((float) scale(), (float) scale(), 1);
            if (!preview && !cleanView && prefs.artboard)
                EditorTheme.artboard(g, cw(), ch());
            if (preview) VisibilityRuntime.refresh(l,variables.values());
            var frameElements = l.elements.stream().filter(this::visible).toList();
            if (preview) {
                MotionRuntime.transform(g, sceneMotion.frame(motionTime()), cw()/2.0, ch()/2.0);
                prepareResponsive();
                motionRuntime.begin(currentPage, frameElements, l,responsiveRuntime::shift,responsiveRuntime::size);
                if(inlineInput!=null&&(inlineInput.element.runtimeDisabled||!visible(inlineInput.element)))inlineInput=null;
                if(inlineInput!=null)inlineInput.painted=false;
                paintScrollPage(g, mx, my, frameElements);
                if(inlineInput!=null&&!inlineInput.painted)inlineInput=null;
            } else
                paintEditorPage(g, mx, my, frameElements);
            g.pose().popPose();
            if (preview) {
                renderDynamicNotice(g);
                if (!inventoryHover.isEmpty())
                    PlayerElements.tooltip(g, font, inventoryHover, inventoryHoverElement, mx, my, width, height);
                else
                    renderQuestHover(g, mx, my);
                if (!sceneMotion.busy()) renderRuntimeControls(g, realMx, realMy);
            }
            if (!preview) {
                drawUserGuides(g);
                drawSmartGuides(g);
                drawTransform(g);
                drawScrollQuick(g, mx, my);
            }
            if (marquee && !preview) {
                int x1 = (int) Math.floor(Math.min(markX, endX)), y1 = (int) Math.floor(Math.min(markY, endY)), x2 = (int) Math.ceil(Math.max(markX,
                    endX)), y2 = (int) Math.ceil(Math.max(markY, endY));
                g.fill(x1, y1, x2, y2, 0x3360a5fa);
                g.renderOutline(x1, y1, Math.max(1, x2 - x1), Math.max(1, y2 - y1), 0xff60a5fa);
            }
            if (!preview && !cleanView && prefs.guides) {
                int gx = (int) Math.round(bx() + cw() * scale() / 2), gy = (int) Math.round(by() + ch() * scale() / 2);
                g.fill(gx, canvasTop(), gx + 1, canvasBottom(), 0x5588ffff);
                g.fill(canvasLeft(), gy, canvasRight(), gy + 1, 0x5588ffff);
            }
            if (!preview)
                g.disableScissor();
            if (!preview && !cleanView) {
                int left = wideDock() ? toolSize() + 8 : 98;
                g.fill(0, 0, width, 18, 0xff292d34);
                g.fill(0, 18, left, height, 0xff292d34);
                g.fill(panelX(), 18, width, height, 0xff292d34);
                g.fill(left, 18, left + 1, height, 0xff465466);
                g.fill(panelX() - 1, 18, panelX(), height, 0xff465466);
                drawRulers(g);
                if (layerDock) {
                    dockClamp();
                    var rows = dockRows();
                    int px = panelX() + 4;
                    scaledScissor(g, px, dockTop(), width - 16, dockBottom());
                    for (int i = 0; i < dockCount() && i + layerOffset < rows.size(); i++) {
                        Element a = rows.get(i + layerOffset);
                        int y = dockTop() + i * layerRow();
                        EditorTheme.rounded(g, px, y, width - 16 - px, layerRow() - 1, 4, (group.contains(a) || folderRow(a) && activeFolder.equals(a.layerGroup)) ? EditorTheme.SELECTED : mx >= px
                            && mx < width - 16 && my >= y && my < y + layerRow() - 1 ? 0xff373c45 : EditorTheme.PANEL);
                        icon(g, a.editorHidden ? "hidden" : "eye", px + 2, y + 8, 11);
                        icon(g, a.locked ? "lock" : "unlock", px + 16, y + 8, 11);
                        if (folderRow(a)) {
                            Folder f = folder(a.layerGroup);
                            int fx = px + depthOf(a) * 12;
                            EditorTheme.rounded(g, fx + 29, y + 3, 24, 22, 4, 0xff293440);
                            icon(g, f.folded ? "folder" : "folder_open", fx + 33, y + 6, 16);
                            icon(g, f.folded ? "next" : "down", fx + 51, y + 9, 8);
                            int tx = fx + 60;
                            g.drawString(font, layerEllipsis(f.name, width - 18 - tx), tx, y + 4, 0xffe4e8ef, false);
                            var members = groupMembers(a);
                            boolean scrollFolder = members.stream().anyMatch(e -> ScrollScene.isScroll(e) && Objects.equals(e.layerGroup,
                                a.layerGroup));
                            long contentCount = members.stream().filter(e -> !ScrollScene.isScroll(e)).count();
                            g.drawString(font, layerEllipsis(scrollFolder ? "스크롤 · 내용 " + contentCount + "개" : "그룹 · " + members.size() + "개",
                                width - 18 - tx), tx, y + 16, 0xff9aa4b2, false);
                            continue;
                        }
                        boolean child = !a.layerGroup.isBlank();
                        int indent = depthOf(a) * 12;
                        int ix = px + 29 + indent;
                        if (child) {
                            for (int d = 0; d < depthOf(a); d++)
                                g.fill(px + 29 + d * 12, y, px + 30 + d * 12, y + layerRow(), 0xff526274);
                            g.fill(ix - 12, y + 14, ix - 2, y + 15, 0xff526274);
                        }
                        if (prefs.thumbnails) {
                            EditorTheme.rounded(g, ix, y + 3, 24, 22, 4, 0xff293440);
                            scaledScissor(g, ix + 1, y + 4, ix + 23, y + 24);
                            try {
                                if (a.type.equals("image") || a.type.equals("button") && !a.normalImage.isBlank()) {
                                    var thumb = MediaCache.get(a.type.equals("image") ? a.value : a.normalImage, true);
                                    if (thumb.id != null)
                                        g.blit(thumb.id, ix + 2, y + 5, 0, 0, 20, 18, 20, 18);
                                    else
                                        icon(g, "image", ix + 5, y + 6, 14);
                                } else if (QuestSlots.is(a)) {
                                    icon(g, "quest", ix + 5, y + 7, 14);
                                } else if (a.type.equals("slot")) {
                                    try {
                                        g.renderItem(stack(iconSource(a)), ix + 4, y + 6);
                                    } catch (Exception ignored) {icon(g,"slot",ix+5,y+7,14);}
                                } else {
                                    String kind=switch(a.type){
                                        case "inventory" -> "inventory";
                                        case "player_model" -> "player";
                                        case "scroll" -> "scroll";
                                        case "slider" -> "settings";
                                        case "button" -> "button";
                                        default -> "text";
                                    };
                                    icon(g,kind,ix+5,y+7,14);
                                }
                                g.flush();
                            } finally {
                                g.disableScissor();
                            }
                        }
                        String n = a.layerName.isBlank() ? a.type + ": " + (a.type.equals("image") && !a.assetName.isBlank() ? a.assetName : a.value) : a.layerName;
                        int tx = px + (prefs.thumbnails ? 58 : 32) + indent;
                        g.drawString(font, layerEllipsis(n, width - 18 - tx), tx, y + 5, 0xffe4e8ef, false);
                        g.drawString(font, layerEllipsis(ScrollScene.isScroll(a) ? "스크롤 영역" : QuestSlots.is(a) ? "퀘스트 슬롯" : a.type,
                            width - 18 - tx), tx, y + 16, 0xff9aa4b2, false);
                    }
                    g.disableScissor();
                    if (layerDragging && layerDrop >= 0) {
                        int line = dockTop() + (layerDrop - layerOffset) * layerRow();
                        line = Math.max(dockTop(), Math.min(dockBottom(), line));
                        Element target = dropHit();
                        if (dropInside(target)) {
                            int row = rows.indexOf(target) - layerOffset;
                            int yy = dockTop() + row * layerRow();
                            g.renderOutline(px, yy, width - 16 - px, layerRow() - 1, 0xff78a9f5);
                        } else
                            EditorTheme.insertion(g, px, line, width - 16);
                        if (layerPressed != null) {
                            int yy = Math.max(dockTop(), Math.min(dockBottom() - 16, (int) layerMouseY + 8));
                            int ww = Math.max(1, width - px - 18);
                            EditorTheme.rounded(g, px, yy, ww, 16, 4, 0xee354d70);
                            g.drawString(font, font.plainSubstrByWidth("이동 중 · " + (folderRow(layerPressed) ? "그룹" : layerPressed.type),
                                Math.max(1, ww - 8)), px + 4, yy + 4, 0xffe4e8ef, false);
                        }
                    }
                    g.drawString(font, "레이어 " + rows.size() + " / " + group.size() + " 선택", px, wideDock() ? splitY() + 44 : 59,
                        0xffb8c5d4);
                    EditorTheme.rounded(g, width - 11, dockTop(), 5, dockBottom() - dockTop(), 2, 0xff191d24);
                    int span = dockBottom() - dockTop();
                    int thumb = Math.max(10, span * dockCount() / Math.max(dockCount(), rows.size()));
                    int sy = dockTop() + (span - thumb) * layerOffset / Math.max(1, dockMax());
                    if (dockMax() > 0)
                        EditorTheme.rounded(g, width - 11, sy, 5, thumb, 2, mx >= width - 13 && my >= dockTop() && my < dockBottom() ? 0xff9aaec5 : 0xff65778e);
                } else if (!wideDock()) {
                    g.drawString(font, "값 / PNG / 아이템 ID", panelX() + 4, 54, 0xffffff);
                    g.drawString(font, "플레이어 명령어", panelX() + 4, 94, 0xffffff);
                }
                int statusX = wideDock() ? pageBarX() : 104;
                g.drawString(font, font.plainSubstrByWidth(workspaceLabel + " · " + (tradeRoot != null ? (templateId == - 1 ? "상점 공용 거래창" : "상품 전용 거래창") : "페이지 " + currentPage + "/" + l.pages) + " · 선택 " + group.size() + "  " + status, Math.max(1,width-statusX-6)),
                    statusX, wideDock() ? height - 37 : height - 12, 0xffffff);
                if (wideDock()) {
                    if (!prefs.dockHidden) {
                        int px = panelX();
                        g.fill(px, 18, width, 38, EditorTheme.HEADER);
                        g.drawString(font, prefs.propsFold ? "+ 속성" : "- 속성", px + 5, 24, 0xffe4e8ef);
                        g.drawString(font, "×", width - 13, 24, 0xffe4e8ef);
                        if (liveActive()) {
                            for (int i = 0; i < propBands.size(); i++) {
                                int bandTop = Math.max(40, propBands.get(i)), bandBottom = Math.min(splitY(), i + 1 < propBands.size() ? propBands.get(i + 1) - 5 : propY);
                                if (bandBottom > bandTop)
                                    g.fill(px + 2, bandTop, width - 3, bandBottom, 0xff20252d);
                            }
                            for (var entry : liveFields.entrySet()) {
                                var f = entry.getValue();
                                g.drawString(font, entry.getKey(), f.getX(), f.getY() - 10, 0xffb8c5d4);
                            }
                        } else if (showProps()) {
                            g.drawString(font, "값 / PNG / 아이템 ID", px + 4, 40, 0xffb8c5d4);
                            g.drawString(font, "명령어", px + 4, 70, 0xffb8c5d4);
                            g.drawString(font, "X", px + 4, 102, 0xffb8c5d4);
                            g.drawString(font, "Y", px + 4 + (panelWidth() - 12) / 2 + 2, 102, 0xffb8c5d4);
                            g.drawString(font, "W", px + 4, 132, 0xffb8c5d4);
                            g.drawString(font, "H", px + 4 + (panelWidth() - 12) / 2 + 2, 132, 0xffb8c5d4);
                        }
                        int sy = splitY();
                        g.fill(px, sy, width, sy + 4, 0xff70869e);
                        g.fill(px, sy + 4, width, sy + 21, EditorTheme.HEADER);
                        g.drawString(font, prefs.layersFold ? "+ 레이어" : "- 레이어", px + 5, sy + 8, 0xffe4e8ef);
                    }
                } else if (!layerDock) {
                    g.drawString(font, "X             Y", panelX() + 4, 155, 0xffb8c5d4);
                    g.drawString(font, "W             H", panelX() + 4, 189, 0xffb8c5d4);
                }
            }
            if (!cleanView) {
                renderControls(g, mx, my, dt);
                if (!preview) {
                    drawZoom(g);
                    drawMenu(g, mx, my);
                    drawLayerContext(g, mx, my);
                    windows.render(g, realMx, realMy, dt);
                    if (openMenu >= 0 || layerMenuTarget != null) {
                        g.flush();
                        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
                        if (openMenu >= 0)
                            drawMenu(g, realMx, realMy);
                        if (layerMenuTarget != null)
                            drawLayerContext(g, realMx, realMy);
                    }
                }
            }
            if(captureThumbnail&&preview&&parent!=null){
                captureThumbnail=false;g.flush();
                dynamicNotice(ManagerThumbs.capture(name)?"GUI 썸네일 저장 완료":"썸네일 저장 실패");
            }
        }

        boolean previewAction(Element a, double lx, double ly, int ax, int ay, List<Element> frameElements, int button) {
            var dimensions=responsiveRuntime.size(a);
            int w=a.w,h=a.h;
            try{a.w=dimensions.w();a.h=dimensions.h();return previewSizedAction(a,lx,ly,ax,ay,frameElements,button);}
            finally{a.w=w;a.h=h;}
        }

        boolean previewSizedAction(Element a, double lx, double ly, int ax, int ay, List<Element> frameElements,int button) {
            var motion = motionRuntime.click(a);
            if (motion == null) return false;
            double[] inverse=motion.inverse(lx,ly,ax+a.w/2.0,ay+a.h/2.0);
            lx=inverse[0];ly=inverse[1];
            double[] point = localPoint(a, lx, ly, ax, ay, a.w, a.h);
            double rx = point[0] - ax, ry = point[1] - ay;
            if (rx < 0 || ry < 0 || rx >= a.w || ry >= a.h)
                return false;
            if (a.runtimeDisabled)
                return true;
            if(!a.dynamicGenerated && a.directTrade && ("slot".equals(a.type)||"button".equals(a.type))){
                if(shopEnabled())quickTrade.clickElement(a,button);
                else dynamicNotice("error","상점 기능 비활성화","","");
                return true;
            }
            // Right click must never trigger ordinary actions, sliders or commands.
            if(button==1){
                if(a.dynamicGenerated){dynamicClient.click(a,button);return true;}
                return !("text".equals(a.type)||"image".equals(a.type));
            }
            if(a.inputControl!=null&&!a.dynamicGenerated){FormInputRuntime.click(this,a);return true;}
            boolean timelineFired=motionRuntime.timeline.click(a,motionTime());
            if(ClickSequences.configured(a)){ClickSequences.click(this,a);return true;}
            if (PlayerElements.is(a)) {
                if ("inventory".equals(a.type) && a.inventoryHotbarClick && minecraft.player != null && !minecraft.player.isSpectator()) {
                    int slot = PlayerInventoryLayout.hotbarAt(a.inventoryMode, a.inventoryIndex, ax, ay, a.w, a.h,
                        a.inventoryColumns, a.inventoryGap, point[0], point[1]);
                    if (slot >= 0) {
                        if (parent == null && tradeRoot == null)
                            minecraft.player.getInventory().selected = slot;
                        else
                            dynamicNotice("미리보기 · 핫바 선택 " + (slot + 1));
                    }
                }
                return true;
            }
            if (QuestSlots.is(a)) {
                if (parent != null)
                    dynamicNotice("미리보기 · 실제 보상 없음");
                else if ("완료".equals(a.questStatus))
                    dynamicNotice("이미 완료한 퀘스트");
                else if (a.dynamicSelectable)
                    dynamicClient.click(a,button);
                else
                    dynamicNotice("연결된 퀘스트 없음 또는 권한 확인 필요");
                return true;
            }
            if (a.dynamicGenerated) {
                dynamicClient.click(a,button);
                return true;
            }
            if (a.type.equals("slider")) {
                sliderDrag = a;
                sliderDragX = ax;
                sliderDragY = ay;
                sliderSet(a, frameElements, rx, ry, a.w, a.h);
                return true;
            }
            if (a.type.equals("button") && mediaButton(a)) {
                runMedia(a, frameElements);
                return true;
            }
            if (a.type.equals("text") || a.type.equals("image"))
                return timelineFired;
            if (a.type.equals("button") && a.targetPage != 0) {
                int nextPage = Math.max(1, Math.min(l.pages, a.targetPage == - 1 ? currentPage - 1 : a.targetPage == - 2 ? currentPage + 1 : a.targetPage));
                if (nextPage != currentPage && !sceneMotion.page(nextPage, motionTime())) {
                    motionRuntime.clear();
                    currentPage = nextPage;
                }
                return true;
            }
            if (shopEnabled() && a.type.equals("slot") && (a.buy || a.sell)) {
                if(quickTrade.busy())return true;
                minecraft.setScreen(new Trade(this,a));
                return true;
            }
            if (a.type.equals("slot"))
                return timelineFired;
            if (a.type.equals("button") && a.command.isBlank())
                return timelineFired;
            if (parent == null && a.type.equals("button") && !a.command.startsWith("trade:") && !a.command.isBlank() && minecraft.player != null) {
                String cmd = a.command.startsWith("/") ? a.command.substring(1) : a.command;
                minecraft.player.connection.sendCommand(cmd);
            }
            return true;
        }

        boolean previewClick(double x, double y,int button) {
            if(button==1 && scrollScene.isDragging())return true;
            VisibilityRuntime.refresh(l,variables.values());
            prepareResponsive();
            double lx = (x - bx()) / scale(), ly = (y - by()) / scale();
            var blocks = scrollScene.blocks(l, currentPage);
            var frameElements = l.elements.stream().filter(this::visible).toList();
            for (int i = blocks.size() - 1; i >= 0; i--) {
                var block = blocks.get(i);
                Element a = block.element;
                if (VisibilityRuntime.hidden(a))
                    continue;
                if (!block.scroll()) {
                    var shift=responsiveRuntime.shift(a);
                    if (previewAction(a, lx, ly, a.x+shift.x(), a.y+shift.y(), frameElements,button))
                        return true;
                    continue;
                }
                var r = scrollScene.region(block);
                if (!r.outer.contains(lx, ly))
                    continue;
                if (a.runtimeDisabled || (button==0 ? scrollScene.pressBar(r,lx,ly) : r.barAt(lx,ly)!=null))
                    return true;
                if (r.hitClip(lx, ly))
                    for (int j = block.children.size() - 1; j >= 0; j--) {
                        Element e = block.children.get(j);
                        if (r.draws(e) && previewAction(e, lx, ly, r.x(e), r.y(e), frameElements,button))
                            return true;
                    }
                return true;
                // blank viewport and scrollbar corner never click through to its base.
            }
            return false;
        }

        boolean runtimeControlsVisible() {
            return preview && runtimeView.config.enabled && runtimeView.config.controls;
        }

        int runtimeControlX() { return Math.max(2, width - 106); }
        int runtimeControlY() { return Math.max(2, height - 24); }

        boolean runtimeControlHit(double x, double y) {
            return runtimeControlsVisible() && x >= runtimeControlX() && x < runtimeControlX() + 100
                && y >= runtimeControlY() && y < runtimeControlY() + 18;
        }

        void runtimeZoom(double delta, double x, double y) {
            runtimeView.zoomAt(runtimeView.zoom * Math.pow(1.15, Math.max(-8, Math.min(8, delta))),
                x, y, baseScale(), width, height, cw(), ch());
        }

        void renderRuntimeControls(GuiGraphics g, int mx, int my) {
            if (!runtimeControlsVisible()) return;
            int x = runtimeControlX(), y = runtimeControlY();
            EditorTheme.rounded(g, x, y, 100, 18, 5, 0xdd202a35);
            if (runtimeControlHit(mx, my)) {
                int offset = mx - x;
                int start = offset < 23 ? 0 : offset >= 77 ? 77 : 23;
                int span = start == 23 ? 54 : 23;
                EditorTheme.rounded(g, x + start, y, span, 18, 4, 0x7752718d);
            }
            g.drawCenteredString(font, "−", x + 11, y + 5, runtimeView.config.zoom ? 0xffe4e8ef : 0xff78818d);
            g.drawCenteredString(font, Math.round(runtimeView.zoom * 100) + "%", x + 50, y + 5, 0xffe4e8ef);
            g.drawCenteredString(font, "+", x + 89, y + 5, runtimeView.config.zoom ? 0xffe4e8ef : 0xff78818d);
        }

        boolean runtimePress(double x, double y, int b) {
            if (runtimeView.dragButton != -1 || sliderDrag != null || scrollScene.isDragging()) return true;
            if (runtimeControlHit(x, y)) {
                if (b == 0) {
                    double offset = x - runtimeControlX();
                    if (offset < 23) runtimeZoom(-1, width / 2.0, height / 2.0);
                    else if (offset >= 77) runtimeZoom(1, width / 2.0, height / 2.0);
                    else runtimeView.reset();
                }
                return true;
            }
            if (b == 2 && runtimeView.begin(b)) return true;
            if (b != 0 && b != 1) return false;
            if (previewClick(x,y,b)) return true;
            return b==0 && runtimeView.config.blankDrag && runtimeView.begin(b);
        }

        public boolean clickUi(double x, double y, int b) {
            if(inlineInput!=null){if(inlineInput.mouse(x,y,b,uiFactor))return true;if(inlineInput.commit())inlineInput=null;return true;}
            if (preview && sceneMotion.busy()) return true;
            if (preview && runtimeView.config.enabled)
                return runtimePress(x, y, b);
            if (!preview && !cleanView && openMenu < 0 && layerMenuTarget == null && windows.click(x, y, b))
                return true;
            windows.blur();
            if (layerMenuTarget != null) {
                int i = (int) Math.floor((y - layerMenuY - 2) / 19);
                if (b == 0 && x >= layerMenuX && x < layerMenuX + LAYER_MENU_W && i >= 0 && i < layerMenuRows())
                    layerContextAction(i + layerMenuOffset);
                else
                    layerMenuTarget = null;
                return true;
            }
            if (directText != null && !directText.isMouseOver(x, y))
                finishDirect(false);
            if (!preview && !cleanView && (openMenu >= 0 || y < 18)) {
                menuCapture = true;
                return menuClick(x, y, b);
            }
            if (rulerClick(x, y, b))
                return true;
            if (!preview && !cleanView && wideDock() && !prefs.dockHidden && b == 0) {
                if (Math.abs(x - panelX()) <= 3 && y >= 18) {
                    apply();
                    dockResize = 1;
                    return true;
                }
                if (x >= panelX() && y >= 18 && y < 38) {
                    changeDock(() -> {
                        if (x >= width - 18)
                            prefs.dockHidden = true;
                        else
                            prefs.propsFold = !prefs.propsFold;
                    });
                    return true;
                }
                if (x >= panelX() && y >= splitY() && y < splitY() + 4 && !prefs.propsFold) {
                    apply();
                    dockResize = 2;
                    return true;
                }
                if (x >= panelX() && y >= splitY() + 4 && y < splitY() + 21) {
                    changeDock(() -> prefs.layersFold = !prefs.layersFold);
                    return true;
                }
            }
            if (!preview && !cleanView && layerDock && b == 0 && x >= width - 13 && y >= dockTop() && y < dockBottom()) {
                scrollDrag = true;
                scrollTo(y);
                return true;
            }
            if (zoomBar() && b == 0 && x >= zoomX() && x < zoomX() + 102 && y >= height - 25 && y < height - 5) {
                menuSound();
                if (x < zoomX() + 25)
                    zoomCenter(zoom / 1.2);
                else if (x >= zoomX() + 77)
                    zoomCenter(zoom * 1.2);
                else
                    zoomInput();
                return true;
            }
            if (!preview && inCanvas(x, y) && (b == 2 || b == 0 && org.lwjgl.glfw.GLFW.glfwGetKey(minecraft.getWindow().getWindow(),
                32) == 1)) {
                apply();
                setFocused(null);
                panning = true;
                panButton = b;
                return true;
            }
            if (!cleanView && super.clickUi(x, y, b))
                return true;
            if (!preview && !cleanView && layerDock && x >= panelX() + 4 && x < width - 16 && y >= dockTop() && y < dockTop() + dockCount() * layerRow()) {
                dockClamp();
                var rows = dockRows();
                int i = layerOffset + (int)(y - dockTop()) / layerRow();
                if (i < rows.size()) {
                    Element a = rows.get(i);
                    if (folderRow(a)) {
                        folderClick(a, x, y, b);
                        return true;
                    }
                    if (b == 1) {
                        layerContext(a, x, y);
                    } else if (b == 0) {
                        if (x < panelX() + 18) {
                            checkpoint();
                            a.editorHidden = !a.editorHidden;
                        } else if (x < panelX() + 32) {
                            checkpoint();
                            a.locked = !a.locked;
                        } else
                            layerClick(a, x, y);
                    }
                    return true;
                }
            }
            if (!preview && scrollQuickClick(x, y, b))
                return true;
            if (!preview && b == 0 && hitTransform(x, y))
                return true;
            if (b != 0 && b != 1)
                return false;
            if (preview)
                return (b==0||b==1) && previewClick(x,y,b);
            if (!preview && !cleanView && (x < (wideDock() ? toolSize() + 8 : 100) || x >= panelX() || y < 28 || (wideDock() && y >= height - 40)))
                return false;
            var hits = new ArrayList<>(l.elements);
            hits.sort(Comparator.comparingInt(a -> ScrollScene.isScroll(a) ? 0 : 1));
            for (int i = hits.size() - 1; i >= 0; i--) {
                Element a = hits.get(i);
                if (!visible(a))
                    continue;
                double[] local = ScrollScene.isScroll(a) ? new double[] {
                    (x - bx()) / scale(), (y - by()) / scale()
                } : localPoint(a, (x - bx()) / scale(), (y - by()) / scale(), a.x, a.y, a.w, a.h);
                double rx = local[0] - a.x, ry = local[1] - a.y;
                if (rx >= 0 && ry >= 0 && rx < a.w && ry < a.h) {
                    if (b == 1) {
                        if(hasShiftDown()&&!ScrollScene.isScroll(a)){
                            apply();select(a);minecraft.setScreen(new Properties(this,a));
                        }else layerContext(a,x,y);
                        return true;
                    }
                    if (a.locked)
                        continue;
                    apply();
                    long now = System.currentTimeMillis();
                    if (ScrollScene.isScroll(a) && !hasControlDown() && !hasShiftDown() && lastScrollClick == a && now - lastScrollTime < 350) {
                        lastScrollClick = null;
                        select(a);
                        openScrollAt(a);
                        return true;
                    }
                    if (ScrollScene.isScroll(a)) {
                        lastScrollClick = a;
                        lastScrollTime = now;
                    } else
                        lastScrollClick = null;
                    if (a.type.equals("text") && !hasControlDown() && !hasShiftDown() && lastTextClick == a && now - lastTextTime < 350 && !cleanView) {
                        lastTextClick = null;
                        Element binding = bindingTargetFor(a);
                        if (binding != null && BindingData.hasToken(a.value) && !l.bindingShowTokens) {
                            select(a);
                            openBindings(binding, this, a);
                            return true;
                        }
                        liveText = true;
                        liveEffects = false;
                        select(a);
                        rebuildWidgets();
                        int ex = Math.max(canvasLeft(), Math.min(canvasRight() - 30, (int) Math.round(bx() + a.x * scale()))), ey = Math.max(canvasTop(),
                            Math.min(canvasBottom() - 18, (int) Math.round(by() + a.y * scale())));
                        int ew = Math.max(30, Math.min(canvasRight() - ex, Math.max(60, (int) Math.round(a.w * scale()))));
                        EditBox f = new StudioField(font, ex, ey, ew, 18, Component.literal("내용"));
                        f.setMaxLength(512);
                        f.setValue(a.value);
                        checkpoint();
                        f.setResponder(v -> {
                            if (selected == a && !a.locked) {
                                a.value = v;
                                if (value != null)
                                    value.setValue(v);
                            }
                        });
                        directText = f;
                        directOriginal = a.value;
                        directElement = a;
                        addRenderableWidget(f);
                        setFocused(f);
                        f.setFocused(true);
                        return true;
                    }
                    lastTextClick = a;
                    lastTextTime = now;
                    var targets = canvasSelection(a);
                    if (hasControlDown()) {
                        if (group.containsAll(targets)) {
                            group.removeAll(targets);
                            refreshSelection(group.stream().reduce((u, v) -> v).orElse(null));
                        } else {
                            group.addAll(targets);
                            refreshSelection(a);
                        }
                        return true;
                    }
                    if ((prefs.selectGroupOnCanvas && hasAltDown()) || !group.containsAll(targets)) {
                        activeFolder = "";
                        group.clear();
                        group.addAll(targets);
                        refreshSelection(a);
                    } else
                        refreshSelection(a);
                    beginTransform(x, y, 0, 0);
                    return true;
                }
            }
            if (!preview && b == 0) {
                apply();
                setFocused(null);
                markMode = hasShiftDown() ? 2 : hasControlDown() ? 1 : 0;
                markX = endX = x;
                markY = endY = y;
                marquee = true;
                return true;
            }
            return false;
        }

        public boolean scrollUi(double x, double y, double delta) {
            if(inlineInput!=null)return true;
            if(preview) VisibilityRuntime.refresh(l,variables.values());
            if(preview)prepareResponsive();
            if (preview && sceneMotion.busy()) return true;
            if (preview && runtimeView.config.enabled) {
                if (runtimeView.dragButton != -1 || sliderDrag != null || scrollScene.isDragging()) return true;
                if (runtimeView.config.zoom && (hasControlDown() || runtimeControlHit(x, y))) {
                    runtimeZoom(delta, x, y);
                    return true;
                }
            }
            if (preview && (sliderDrag != null || scrollScene.wheel(l, currentPage, (x - bx()) / scale(), (y - by()) / scale(),
                delta, hasShiftDown())))
                return true;
            if (preview && runtimeView.config.enabled && runtimeView.config.zoom) {
                runtimeZoom(delta, x, y);
                return true;
            }
            if (layerMenuTarget != null) {
                layerMenuOffset = Math.max(0, Math.min(layerMenuLabels().length - layerMenuRows(), layerMenuOffset + (delta < 0 ? 1 : - 1)));
                return true;
            }
            if (openMenu >= 0){
                menuOffset=Math.max(0,Math.min(Math.max(0,menuEntries(openMenu).size()-menuRows()),menuOffset+(delta<0?1:-1)));
                return true;
            }
            if (!preview && !cleanView && windows.scroll(x, y, delta))
                return true;
            if (!preview && !cleanView && selected != null && !selected.locked && delta != 0) {
                for (var entry : numberBounds.entrySet()) {
                    EditBox f = entry.getKey();
                    if (f.isFocused() && f.isMouseOver(x, y)) {
                        try {
                            long n = Long.parseLong(f.getValue());
                            int[] bounds = entry.getValue();
                            f.setValue("" + Math.max(bounds[0], Math.min(bounds[1], n + (delta > 0 ? 1 : - 1) * (hasShiftDown() ? 10 : 1))));
                        } catch (NumberFormatException ignored) {}
                        return true;
                    }
                }
            }
            if (!preview && !cleanView && liveActive() && x >= panelX() && y >= 40 && y < splitY()) {
                propScroll = Math.max(0, Math.min(propMax, propScroll + (delta < 0 ? 24 : - 24)));
                rebuildWidgets();
                return true;
            }
            if (!preview && inCanvas(x, y) && hasControlDown()) {
                zoomAt(zoom * Math.pow(1.15, delta), x, y);
                return true;
            }
            if (!preview && !cleanView && layerDock && x >= panelX()) {
                scrollRemainder += delta;
                int steps = (int) scrollRemainder;
                if (steps != 0) {
                    layerOffset -= steps * 3;
                    scrollRemainder -= steps;
                    dockClamp();
                }
                return true;
            }
            return super.scrollUi(x, y, delta);
        }

        public boolean dragUi(double x, double y, int b, double dx, double dy) {
            if(preview){VisibilityRuntime.refresh(l,variables.values());prepareResponsive();}
            if (preview && sceneMotion.busy()) return true;
            if (preview && runtimeView.drag(b, dx, dy, baseScale()))
                return true;
            if (preview && b == 0 && scrollScene.drag(l, currentPage, (x - bx()) / scale(), (y - by()) / scale()))
                return true;
            if (windows.drag(x, y, b, dx, dy))
                return true;
            if (b == 0 && guideAxis >= 0) {
                guideValue = guideCoord(guideAxis, x, y);
                return true;
            }
            if (b == 0 && sliderDrag != null) {
                if(VisibilityRuntime.hidden(sliderDrag)){sliderDrag=null;return true;}
                var motion = motionRuntime.click(sliderDrag);
                if (motion == null) return true;
                double[] inverse=motion.inverse((x-bx())/scale(),(y-by())/scale(),sliderDragX+sliderDrag.w/2.0,sliderDragY+sliderDrag.h/2.0);
                double lx=inverse[0],ly=inverse[1];
                double[] p = localPoint(sliderDrag, lx, ly, sliderDragX, sliderDragY,
                    sliderDrag.w, sliderDrag.h);
                sliderSet(sliderDrag, l.elements.stream().filter(this::visible).toList(), p[0] - sliderDragX, p[1] - sliderDragY,
                    sliderDrag.w, sliderDrag.h);
                return true;
            }
            if (layerPressed != null && b == 0) {
                layerMouseX = x;
                layerMouseY = y;
                if (Math.hypot(x - layerStartX, y - layerStartY) >= 4) {
                    layerDragging = true;
                    lastLayerClick = null;
                }
                if (layerDragging)
                    updateLayerDrop();
                return true;
            }
            if (menuCapture || openMenu >= 0)
                return true;
            if (panning && b == panButton) {
                panX += dx;
                panY += dy;
                return true;
            }
            if (dockResize != 0 && b == 0) {
                if (dockResize == 1)
                    prefs.dockWidth = Math.max(150, Math.min(width - 330, (int)(width - x)));
                else
                    prefs.dockSplit = Math.max(180, Math.min(height - 130, (int) y));
                rebuildWidgets();
                return true;
            }
            if (scrollDrag && b == 0) {
                scrollTo(y);
                return true;
            }
            if (marquee && b == 0) {
                endX = Math.max(cleanView ? 0 : wideDock() ? toolSize() + 8 : 100, Math.min(cleanView ? width : panelX(),
                    x));
                endY = Math.max(cleanView ? 0 : 28, Math.min(height, y));
                return true;
            }
            if (b == 0 && drag) {
                moveTransform(x, y);
                return true;
            }
            return super.dragUi(x, y, b, dx, dy);
        }

        public boolean releaseUi(double x, double y, int b) {
            if (preview && sceneMotion.busy()) return true;
            if (preview && runtimeView.release(b))
                return true;
            if (preview && b == 0 && scrollScene.release())
                return true;
            if (windows.release(x, y, b))
                return true;
            if (b == 0 && guideAxis >= 0) {
                int a = guideAxis;
                var list = guideList(a);
                int v = guideCoord(a, x, y);
                boolean inside = inCanvas(x, y);
                if (guideIndex >= 0) {
                    if (!inside || list.get(guideIndex) != v) {
                        checkpoint();
                        if (inside)
                            list.set(guideIndex, v);
                        else
                            list.remove(guideIndex);
                    }
                } else if (inside && !list.contains(v)) {
                    checkpoint();
                    list.add(v);
                }
                guideAxis = guideIndex = - 1;
                return true;
            }
            if (b == 0 && sliderDrag != null) {
                sliderCommit(sliderDrag, l.elements.stream().filter(this::visible).toList());
                sliderDrag = null;
                return true;
            }
            if (b == 0 && layerPressed != null) {
                Element a = layerPressed;
                boolean rename = false;
                if (layerDragging) {
                    layerMouseX = x;
                    layerMouseY = y;
                    updateLayerDrop();
                    commitLayerDrop();
                } else if (layerTarget(x, y)) {
                    if (layerCollapseClick)
                        select(a);
                    long now = System.currentTimeMillis();
                    rename = !hasControlDown() && !hasShiftDown() && lastLayerClick == a && now - lastLayerTime < 350;
                    lastLayerClick = rename ? null : a;
                    lastLayerTime = now;
                }
                cancelLayerDrag();
                if (rename)
                    minecraft.setScreen(new LayerRename(this, a, folderRow(a)));
                return true;
            }
            if (panning && b == panButton) {
                panning = false;
                return true;
            }
            if (b == 0 && dockResize != 0) {
                dockResize = 0;
                savePrefs();
                return true;
            }
            if (menuCapture) {
                menuCapture = false;
                return true;
            }
            if (b == 0 && scrollDrag) {
                scrollDrag = false;
                return true;
            }
            if (b == 0 && marquee) {
                dragUi(x, y, b, 0, 0);
                marquee = false;
                double x1 = (Math.min(markX, endX) - bx()) / scale(), x2 = (Math.max(markX, endX) - bx()) / scale(), y1 = (Math.min(markY,
                    endY) - by()) / scale(), y2 = (Math.max(markY, endY) - by()) / scale();
                if (markMode == 0)
                    group.clear();
                if (Math.abs(endX - markX) >= 2 || Math.abs(endY - markY) >= 2) {
                    for (Element a : l.elements) {
                        if (!visible(a) || a.locked)
                            continue;
                        if (a.x < x2 && a.x + a.w > x1 && a.y < y2 && a.y + a.h > y1) {
                            if (markMode == 2)
                                group.remove(a);
                            else
                                group.add(a);
                        }
                    }
                }
                refreshSelection(group.stream().reduce((u, v) -> v).orElse(null));
                return true;
            }
            if (b == 0 && drag) {
                moveTransform(x, y);
                drag = false;
                transformStart.clear();
                snapTargets.clear();
                snapOrigin = null;
                snapMoving = null;
                startBounds = null;
                refreshSelection(selected);
                if (wideDock() && showProps())
                    rebuildWidgets();
                return true;
            }
            return super.releaseUi(x, y, b);
        }

        private void finishRuntimeClose() {
            minecraft.setScreen(parent);
        }

        private void requestRuntimeClose() {
            if (sceneMotion.close(motionTime())) {
                if (minecraft.screen != this) minecraft.setScreen(this);
            } else finishRuntimeClose();
        }

        public void onClose() {
            if (preview) {
                if (sceneMotion.busy()) return;
                if (l.confirmExit) minecraft.setScreen(new ExitConfirm(this, this::requestRuntimeClose));
                else requestRuntimeClose();
                return;
            }
            if (tradeRoot != null) {
                saveTemplate();
                if (!dirty)
                    minecraft.setScreen(tradeRoot);
                return;
            }
            if (parent != null) {
                minecraft.setScreen(parent);
                return;
            }
            if (!preview) {
                apply();
                if (dirty) {
                    minecraft.setScreen(new StudioConfirm(ok -> {
                        if (ok) {
                            minecraft.setScreen(this);
                            persist(()->minecraft.setScreen(null));
                        } else
                            minecraft.setScreen(this);
                    }, Component.literal("변경사항 저장"), Component.literal("현재 GUI를 저장하고 편집기를 닫습니다.\n취소하면 현재 작업을 유지한 채 편집기로 돌아갑니다."), "저장하고 닫기", "계속 편집"));
                    return;
                }
            }
            super.onClose();
        }

        void confirmDelete() {
            Folder f = folder(activeFolder);
            if (f != null) {
                var targets = groupMembers(folderRow(f));
                if (targets.stream().anyMatch(e -> e.locked)) {
                    status = "잠긴 요소를 먼저 해제하세요";
                    return;
                }
                minecraft.setScreen(new StudioConfirm(ok -> {
                    if (ok) {
                        checkpoint();
                        l.elements.removeAll(targets);
                        var ids = l.folders.stream().filter(a -> under(a.id, f.id)).map(a -> a.id).toList();
                        l.folders.removeIf(a -> ids.contains(a.id));
                        activeFolder = "";
                        select(null);
                    }
                    minecraft.setScreen(this);
                }, Component.literal("그룹 전체 삭제"), Component.literal("하위 폴더와 요소까지 삭제합니다.")));
                return;
            }
            apply();
            var targets = group.stream().filter(a -> !a.locked).toList();
            if (targets.isEmpty())
                return;
            minecraft.setScreen(new StudioConfirm(ok -> {
                if (ok) {
                    checkpoint();
                    l.elements.removeAll(targets);
                    select(null);
                }
                minecraft.setScreen(this);
            }, Component.literal("선택한 요소 삭제"), Component.literal(targets.size() + "개 요소를 삭제하시겠습니까? Ctrl+Z로 복구 가능")));
        }

        public boolean charTyped(char c, int mods) {
            if(inlineInput!=null){inlineInput.field.charTyped(c,mods);return true;}
            return !preview && !cleanView && windows.character(c, mods) || super.charTyped(c, mods);
        }

        public boolean keyPressed(int key, int scan, int mods) {
            if(inlineInput!=null){
                if(key==256){inlineInput=null;return true;}
                if(key==257||key==335){if(inlineInput.commit())inlineInput=null;return true;}
                inlineInput.field.keyPressed(key,scan,mods);return true;
            }
            if (preview && sceneMotion.busy()) return true;
            if(preview&&parent!=null&&key==84&&hasControlDown()&&hasShiftDown()){captureThumbnail=true;return true;}
            if (preview && runtimeView.config.enabled && key == org.lwjgl.glfw.GLFW.GLFW_KEY_HOME) {
                if (sliderDrag == null && !scrollScene.isDragging())
                    runtimeView.reset();
                return true;
            }
            if (drag)
                return true;
            if (preview && key == 295 && (parent == null || prefs.previewKey != 295) && DynamicLayout.hasConfigured(l)) {
                dynamicClient.request(true);
                return true;
            }
            if (!preview && !cleanView && openMenu < 0 && windows.key(key, scan, mods))
                return true;
            if (layerMenuTarget != null && key == 256) {
                layerMenuTarget = null;
                return true;
            }
            if (directText != null) {
                if (key == 256 || key == 257 || key == 335) {
                    finishDirect(key == 256);
                    return true;
                }
                return directText.keyPressed(key, scan, mods);
            }
            if (preview && videoTestKey(key, mods, l.elements.stream().filter(this::visible).toList()))
                return true;
            if (layerPressed != null) {
                if (key == 256)
                    cancelLayerDrag();
                return true;
            }
            if (openMenu >= 0) {
                if (key == 256)
                    openMenu = - 1;
                return true;
            }
            if (!preview && hasControlDown() && !(getFocused() instanceof EditBox)) {
                if (!hasShiftDown() && !marquee && !panning && guideAxis < 0) {
                    if (key == 82) {
                        prefs.rulers = !prefs.rulers;
                        savePrefs();
                        return true;
                    }
                    if (key == 59) {
                        prefs.customGuides = !prefs.customGuides;
                        savePrefs();
                        return true;
                    }
                }
                if (key == 71) {
                    if (hasShiftDown()) {
                        if (folder(activeFolder) != null)
                            removeFolder();
                        else if (selected != null)
                            ungroupLayer(selected);
                    } else
                        makeLayerGroup();
                    return true;
                }
                if (key == Shortcuts.COPY) {
                    copySelection();
                    return true;
                }
                if (key == Shortcuts.PASTE) {
                    pasteSelection();
                    return true;
                }
            }
            if (!preview && !(getFocused() instanceof EditBox) && !drag && !marquee && !panning) {
                if (key == Shortcuts.DELETE) {
                    confirmDelete();
                    return true;
                }
                if (key == Shortcuts.HOME) {
                    resetCanvas();
                    return true;
                }
                if (key == Shortcuts.FOCUS) {
                    focusCanvas();
                    return true;
                }
            }
            if (key == prefs.previewKey) {
                if (preview && parent != null) {
                    onClose();
                    return true;
                }
                if (!preview && !drag && !marquee && !panning) {
                    previewEditor();
                    return true;
                }
            }
            if (!preview && key == Shortcuts.CLEAN) {
                cleanView = !cleanView;
                return true;
            }
            if (!preview && hasControlDown() && (key == Shortcuts.UNDO || key == Shortcuts.REDO)) {
                restore(key == Shortcuts.UNDO ? undo : redo, key == Shortcuts.UNDO ? redo : undo);
                return true;
            }
            if (!preview && key == Shortcuts.SAVE && hasControlDown()) {
                persist();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
    }

    static class ExitConfirm extends StudioConfirm {
        ExitConfirm(Screen previous, Runnable close) {
            super(ok -> {
                if (ok)
                    close.run();
                else
                    Minecraft.getInstance().setScreen(previous);
            }, Component.literal("GUI를 종료하시겠습니까?"), Component.literal("종료하면 현재 재생이 중단됩니다."),
                "종료하기", "계속 이용");
        }
    }

    static class LayerRename extends ScaledScreen {
        final Editor owner;
        final Element element;
        final boolean groupName;
        EditBox field;

        LayerRename(Editor owner, Element element) {
            this(owner, element, false);
        }

        LayerRename(Editor owner, Element element, boolean groupName) {
            super(Component.literal(groupName ? "그룹 이름" : "레이어 이름"));
            this.owner = owner;
            this.element = element;
            this.groupName = groupName;
        }

        protected void init() {
            setupUi();
            field = new StudioField(font, width / 2 - 90, height / 2 - 12, 180, 20, Component.empty());
            field.setMaxLength(128);
            field.setValue(groupName ? element.layerGroupName : element.layerName);
            addRenderableWidget(field);
            setFocused(field);
            addRenderableWidget(new StudioButton("적용", width / 2 - 90, height / 2 + 16, 88, 20, this::commit));
            addRenderableWidget(new StudioButton("취소", width / 2 + 2, height / 2 + 16, 88, 20, this::onClose));
        }

        void commit() {
            if (groupName) {
                if (!field.getValue().isBlank() && !Objects.equals(element.layerGroupName, field.getValue())) {
                    owner.checkpoint();
                    Folder f = owner.folder(element.layerGroup);
                    if (f != null)
                        f.name = field.getValue();
                    for (Element e : owner.groupMembers(element))
                        if (e.layerGroup.equals(element.layerGroup))
                            e.layerGroupName = field.getValue();
                }
                onClose();
                return;
            }
            if (!Objects.equals(element.layerName, field.getValue())) {
                owner.checkpoint();
                element.layerName = field.getValue();
            }
            onClose();
        }

        public boolean keyPressed(int key, int scan, int mods) {
            if (key == 257 || key == 335) {
                commit();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            renderBackground(g);
            panel(g, width / 2 - 105, height / 2 - 48, 210, 96);
            g.drawCenteredString(font, groupName ? "그룹 이름 변경" : "레이어 이름 변경", width / 2, height / 2 - 32, 0xffe4e8ef);
            renderControls(g, x, y, d);
        }

        public void onClose() {
            minecraft.setScreen(owner);
        }
    }

    static class ZoomInput extends ScaledScreen {
        final Editor owner;
        EditBox field;

        ZoomInput(Editor e) {
            super(Component.literal("캔버스 배율"));
            owner = e;
        }

        protected void init() {
            setupUi();
            field = new StudioField(font, width / 2 - 65, height / 2 - 12, 130, 20, Component.literal("25~300%"));
            field.setValue("" + Math.round(owner.zoom * 100));
            addRenderableWidget(field);
            addRenderableWidget(new StudioButton("적용", width / 2 - 65, height / 2 + 16, 64, 20, () -> {
                try {
                    double n = Double.parseDouble(field.getValue());
                    if (Double.isFinite(n)) {
                        owner.zoomCenter(n / 100);
                        onClose();
                    }
                } catch (NumberFormatException ignored) {}
            }));
            addRenderableWidget(new StudioButton("취소", width / 2 + 1, height / 2 + 16, 64, 20, this::onClose));
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            renderBackground(g);
            panel(g, width / 2 - 85, height / 2 - 48, 170, 96);
            g.drawCenteredString(font, "캔버스 배율 (25~300%)", width / 2, height / 2 - 32, 0xffe4e8ef);
            renderControls(g, x, y, d);
        }

        public void onClose() {
            minecraft.setScreen(owner);
        }
    }

    static final List<String> MEDIA_ACTIONS = List.of("none", "play", "pause", "toggle", "stop", "restart", "mute", "unmute",
        "mute_toggle", "volume_up", "volume_down", "volume_set", "seek_forward", "seek_back", "seek_to");

    static String actionLabel(String a) {
        return switch (a) {
            case "play" -> "재생";
            case "pause" -> "일시정지";
            case "toggle" -> "재생 / 일시정지";
            case "stop" -> "정지";
            case "restart" -> "처음부터 재생";
            case "mute" -> "음소거";
            case "unmute" -> "음소거 해제";
            case "mute_toggle" -> "음소거 전환";
            case "volume_up" -> "볼륨 증가";
            case "volume_down" -> "볼륨 감소";
            case "volume_set" -> "볼륨 지정";
            case "seek_forward" -> "앞으로 이동";
            case "seek_back" -> "뒤로 이동";
            case "seek_to" -> "특정 시간 이동";
            default -> "일반 버튼";
        };
    }

    static boolean mediaButton(Element b) {
        return b.mediaAction != null && MEDIA_ACTIONS.contains(b.mediaAction) && !"none".equals(b.mediaAction);
    }

    static boolean videoElement(Element e) {
        return "image".equals(e.type) && e.value != null && e.value.endsWith(".mp4");
    }

    static String remapTargets(String value, Map<String, String> ids) {
        return Arrays.stream(value.split(",")).map(v -> ids.getOrDefault(v, v)).collect(java.util.stream.Collectors.joining(","));
    }

    static List<Element> mediaTargets(Element b, List<Element> elements) {
        return elements.stream().filter(Studio::videoElement).filter(e -> b.mediaTarget.isBlank() || Arrays.asList(b.mediaTarget.split(",")).contains(e.mediaId)).toList();
    }

    static boolean playing(Element e) {
        return VideoTexture.isPlaying(e, e.mediaAuto);
    }

    static boolean stateButton(Element b) {
        return "toggle".equals(b.mediaAction) || "mute_toggle".equals(b.mediaAction);
    }

    static boolean drawButtonImage(GuiGraphics g, Element b, List<Element> elements, boolean hover, boolean pressed, int x,
        int y, int w, int h) {
        boolean state = stateButton(b) && mediaTargets(b, elements).stream().anyMatch(e -> "mute_toggle".equals(b.mediaAction) ? !VideoTexture.muted(e) : playing(e));
        String base = stateButton(b) ? (state ? b.playingImage : b.pausedImage) : b.normalImage;
        String over = stateButton(b) ? (state ? b.playingHover : b.pausedHover) : b.hoverImage;
        for (String f : List.of(pressed ? b.pressedImage : "", hover ? over : "", base, b.normalImage, b.playingImage, b.pausedImage)) {
            if (MediaCache.draw(g, f, x, y, w, h))
                return true;
        }
        return false;
    }

    static int sliderKnobSize(Element a, int w, int h) {
        return Math.max(1, Math.min(24, Math.min(w, h)));
    }

    static void sliderSet(Element a, List<Element> elements, double rx, double ry, int w, int h) {
        int k = sliderKnobSize(a, w, h), length = a.sliderVertical ? h : w;
        double pos = a.sliderVertical ? ry : rx;
        double f = length > k ? (pos - k / 2.0) / (length - k) : pos / Math.max(1, length);
        boolean reverse = a.sliderVertical ? !a.sliderReverse : a.sliderReverse;
        if (reverse)
            f = 1 - f;
        f = Math.max(0, Math.min(1, f));
        int step = Math.max(1, Math.min(100, a.sliderStep));
        int v = f >= 1 ? 100 : (int) Math.round(f * 100 / step) * step;
        if ("progress".equals(a.sliderType))
            return;
        if ("seek".equals(a.sliderType)) {
            if (mediaTargets(a, elements).stream().noneMatch(e -> e.allowSeek))
                return;
            a.seekPreview = Math.min(100, v);
            return;
        }
        for (Element e : mediaTargets(a, elements))
            VideoTexture.adjust(e, "volume_set", Math.min(100, v));
    }

    static void sliderCommit(Element a, List<Element> elements) {
        if ("seek".equals(a.sliderType) && a.seekPreview != null) {
            for (Element e : mediaTargets(a, elements))
                VideoTexture.seek(e, VideoTexture.duration(e) * a.seekPreview / 100.0);
            a.seekPreview = null;
        }
    }

    static int progress(Element e) {
        double d = VideoTexture.duration(e);
        return d <= 0 ? 0 : (int) Math.max(0, Math.min(100, Math.round(100 * VideoTexture.position(e) / d)));
    }

    static String time(double seconds) {
        long n = (long) Math.max(0, seconds);
        return String.format(java.util.Locale.ROOT, "%02d:%02d", n / 60, n % 60);
    }

    static String mediaText(Element target, List<Element> elements) {
        String text = target.value;
        if (!text.contains("%media_"))
            return text;
        var videos = mediaTargets(target, elements);
        if (videos.isEmpty())
            return text;
        Element e = videos.get(0);
        double d = VideoTexture.duration(e), p = VideoTexture.position(e);
        return text.replace("%media_time%", time(p)).replace("%media_duration%", time(d)).replace("%media_remaining%", time(d - p)).replace("%media_progress%",
            progress(e) + "%").replace("%media_volume%", VideoTexture.volume(e) + "%").replace("%media_status%", playing(e) ? "재생 중" : "정지 / 일시정지").replace("%media_muted%",
            VideoTexture.muted(e) ? "음소거" : "일반").replace("%media_completed%", Boolean.toString(WatchEvents.completed(e))).replace("%media_watched%",
            WatchEvents.percent(e) + "%").replace("%media_watched_time%", time(WatchEvents.seconds(e))).replace("%media_required%",
            e.watchRequired + "%").replace("%media_completion_status%", WatchEvents.completed(e) ? "시청 완료" : "시청 미완료");
    }

    static void drawSlider(GuiGraphics g, Element a, List<Element> elements, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0)
            return;
        var targets = mediaTargets(a, elements);
        int v = targets.isEmpty() ? 0 : Math.max(0, Math.min(100, VideoTexture.volume(targets.get(0))));
        if (!"volume".equals(a.sliderType))
            v = a.seekPreview != null ? a.seekPreview : targets.isEmpty() ? 0 : progress(targets.get(0));
        double f = v / 100.0;
        boolean reverse = a.sliderVertical ? !a.sliderReverse : a.sliderReverse;
        int k = sliderKnobSize(a, w, h), length = a.sliderVertical ? h : w;
        int offset = (int) Math.round((length - k) * (reverse ? 1 - f : f));
        int center = offset + k / 2;
        int n = v == 0 ? 0 : v == 100 ? length : reverse ? length - center : center;
        if (!MediaCache.draw(g, a.normalImage, x, y, w, h))
            g.fill(x, y, x + w, y + h, 0xff343e4d);
        int fx = a.sliderVertical ? 0 : reverse ? w - n : 0, fy = a.sliderVertical && reverse ? h - n : 0, fw = a.sliderVertical ? w : n, fh = a.sliderVertical ? n : h;
        if (fw > 0 && fh > 0 && !MediaCache.drawRegion(g, a.sliderFill, x, y, w, h, fx, fy, fw, fh))
            g.fill(x + fx, y + fy, x + fx + fw, y + fy + fh, 0xff6ba8ef);
        int kx = a.sliderVertical ? x + (w - k) / 2 : x + offset, ky = a.sliderVertical ? y + offset : y + (h - k) / 2;
        if (!MediaCache.draw(g, a.sliderKnob, kx, ky, k, k))
            g.fill(kx, ky, kx + k, ky + k, 0xffeeeeee);
        if (a.sliderNumber)
            g.drawCenteredString(Minecraft.getInstance().font, v + "%", x + w / 2, y + (h - 8) / 2, 0xffffffff);
    }

    static void runMedia(Element b, List<Element> elements) {
        var targets = mediaTargets(b, elements);
        boolean pause = targets.stream().anyMatch(Studio::playing);
        for (Element e : targets) {
            if (b.mediaAction.startsWith("seek_")) {
                double p = VideoTexture.position(e);
                VideoTexture.seek(e, b.mediaAction.equals("seek_to") ? b.mediaAmount : p + (b.mediaAction.equals("seek_back") ? -b.mediaAmount : b.mediaAmount));
                continue;
            }
            if (b.mediaAction.startsWith("volume_") || b.mediaAction.startsWith("mute") || b.mediaAction.equals("unmute")) {
                VideoTexture.adjust(e, b.mediaAction, Math.max(0, Math.min(100, b.mediaAmount)));
                continue;
            }
            VideoTexture.Mode m = switch (b.mediaAction) {
                case "pause" -> VideoTexture.Mode.PAUSE;
                case "stop" -> VideoTexture.Mode.STOP;
                case "toggle" -> pause ? VideoTexture.Mode.PAUSE : VideoTexture.Mode.PLAY;
                default -> VideoTexture.Mode.PLAY;
            };
            VideoTexture.control(e, m, "restart".equals(b.mediaAction) || m == VideoTexture.Mode.PLAY && VideoTexture.finished(e));
        }
        if (b.mediaClickSound && !targets.isEmpty())
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(new ResourceLocation("customgui",
                "studio_click")), 1f, 0.35f));
    }

    static boolean videoTestKey(int key, int mods, List<Element> elements) {
        if (mods != 4 || key < 49 || key > 52)
            return false;
        boolean found = false;
        for (Element e : elements) {
            if (!"image".equals(e.type) || e.value == null || !e.value.endsWith(".mp4"))
                continue;
            found = true;
            VideoTexture.control(e, key == 50 ? VideoTexture.Mode.PAUSE : key == 51 ? VideoTexture.Mode.STOP : VideoTexture.Mode.PLAY,
                key == 52);
        }
        return found;
    }

    static class AlignmentPanel extends FloatingWorkspace.Panel {
        final Editor owner;
        boolean canvas = false;

        AlignmentPanel(Editor e) {
            super(e, "alignment", "정렬 및 균등 배치", 260, 176);
            owner = e;
        }

        @Override
        void build() {
            int x = left() + 10, y = top();
            btn(canvas ? "기준: GUI 캔버스" : "기준: 선택 영역", x, y + 30, 240, () -> {
                canvas = !canvas;
                rebuildWidgets();
            });
            String[] names = {
                "왼쪽", "가로 중앙", "오른쪽", "상단", "세로 중앙", "하단", "가로 균등 간격", "세로 균등 간격"
            };
            for (int i = 0; i < 8; i++) {
                int k = i;
                int xx = i < 6 ? x + (i % 3) * 81 : x + (i - 6) * 121;
                int yy = i < 6 ? y + 57 + (i / 3) * 23 : y + 108;
                btn(names[i], xx, yy, i < 6 ? 78 : 119, () -> {
                    owner.apply();
                    owner.alignSelection(k, canvas);
                    owner.refreshEditorWidgets();
                });
            }
            btn("닫기", x, y + 148, 240, this::onClose);
        }

        @Override
        void content(GuiGraphics g, int mx, int my, float d) {
            g.drawCenteredString(font, "편집 가능 " + owner.alignmentTargets().size() + "개 · 균등 배치 3개 이상", left() + 130, top() + 21,
                0xffaab8c8);
            g.drawCenteredString(font, font.plainSubstrByWidth(owner.status, 238), left() + 130, top() + 134, 0xffaab8c8);
        }
    }

    static class BackgroundPanel extends ScaledScreen {
        final Editor owner, root;
        int scope;
        BackgroundStyle draft;
        EditBox opacity, color;
        String message = "";

        BackgroundPanel(Editor owner) {
            super(Component.literal("GUI 배경 효과"));
            this.owner = owner;
            root = owner.tradeRoot == null ? owner : owner.tradeRoot;
            scope = owner.tradeRoot == null ? 0 : owner.templateId;
            read();
        }

        void read() {
            draft = G.fromJson(G.toJson(background(root.l, scope)), BackgroundStyle.class);
        }

        int px() {
            return (width - 300) / 2;
        }

        int py() {
            return (height - 242) / 2;
        }

        void btn(String label, int x, int y, int w, Runnable r) {
            addRenderableWidget(new StudioButton(label, px() + x, py() + y, w, 20, r));
        }

        void rebuild() {
            clearWidgets();
            init();
        }

        void changeScope(int k) {
            scope = k;
            read();
            message = "";
            rebuild();
        }

        protected void init() {
            setupUi();
            btn("GUI 전체", 8, 25, 88, () -> changeScope(0));
            btn("현재 페이지", 100, 25, 92, () -> changeScope(owner.tradeRoot == null ? owner.currentPage : owner.templateId));
            if (owner.shopEnabled())
                btn("기본 거래창", 196, 25, 96, () -> changeScope(- 100000));
            btn("기존 효과", 8, 52, 88, () -> {
                draft.mode = "vanilla";
            });
            btn("없음", 100, 52, 92, () -> {
                draft.mode = "none";
            });
            btn("색상 오버레이", 196, 52, 96, () -> {
                draft.mode = "dark";
            });
            opacity = new StudioField(font, px() + 104, py() + 82, 55, 20, Component.literal("불투명도"));
            opacity.setMaxLength(3);
            opacity.setValue("" + draft.opacity);
            addRenderableWidget(opacity);
            color = new StudioField(font, px() + 104, py() + 108, 100, 20, Component.literal("HEX"));
            color.setMaxLength(7);
            color.setValue(draft.color == null ? "000000" : draft.color);
            addRenderableWidget(color);
            btn("상속 / 초기화", 8, 190, 90, () -> {
                root.checkpoint();
                if (root.l.backgrounds != null)
                    root.l.backgrounds.remove(scope);
                onClose();
            });
            btn("적용", 104, 190, 90, this::commit);
            btn("취소", 200, 190, 92, this::onClose);
        }

        boolean collect() {
            try {
                int a = Integer.parseInt(opacity.getValue());
                String c = color.getValue().replace("#", "");
                if (a < 0 || a > 100 || !c.matches("[0-9a-fA-F]{6}"))
                    throw new IllegalArgumentException();
                draft.opacity = a;
                draft.color = c;
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        void commit() {
            if (!collect()) {
                message = "불투명도 0~100 / HEX 6자리 확인";
                return;
            }
            root.checkpoint();
            if (root.l.backgrounds == null)
                root.l.backgrounds = new LinkedHashMap<>();
            root.l.backgrounds.put(scope, draft);
            onClose();
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            collect();
            if (!customBackground(g, draft, width, height))
                renderBackground(g);
            panel(g, px(), py(), 300, 242);
            g.drawCenteredString(font, "GUI 배경 효과 · " + (scope == 0 ? "전체" : scope == - 100000 ? "기본 거래창" : "페이지 " + scope),
                width / 2, py() + 9, 0xffe4e8ef);
            g.drawString(font, "불투명도 %", px() + 10, py() + 88, 0xffe4e8ef);
            g.drawString(font, "색상 HEX", px() + 10, py() + 114, 0xffe4e8ef);
            g.drawString(font, "현재: " + ("none".equals(draft.mode) ? "없음" : "dark".equals(draft.mode) ? "색상 오버레이" : "기존 효과"),
                px() + 10, py() + 139, 0xff9dc9ed);
            g.drawString(font, "패널 바깥에서 월드 효과를 확인하세요.", px() + 10, py() + 158, 0xffb8c5d4);
            g.drawString(font, message, px() + 10, py() + 218, 0xffffb080);
            renderControls(g, x, y, d);
        }

        public void onClose() {
            minecraft.setScreen(owner);
        }
    }

    static class ShortcutHelp extends ScaledScreen {
        final Editor owner;
        EditBox search;
        String query = "";
        int offset;

        ShortcutHelp(Editor owner) {
            super(Component.literal("단축키"));
            this.owner = owner;
        }

        int left() {
            return Math.max(12, (width - 520) / 2);
        }

        int span() {
            return width - 2 * left();
        }

        int count() {
            return Math.max(1, (height - 100) / 19);
        }

        List<String[]> rows() {
            var result = new ArrayList<String[]>();
            String category = "";
            for (String[] r : Shortcuts.rows(prefs.previewKey)) {
                if (!(r[0] + " " + r[1] + " " + r[2]).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))
                    continue;
                if (!category.equals(r[0])) {
                    category = r[0];
                    result.add(new String[] {
                        category, "", ""
                    });
                }
                result.add(r);
            }
            return result;
        }

        protected void init() {
            setupUi();
            search = new StudioField(font, left(), 28, span(), 20, Component.literal("검색"));
            search.setValue(query);
            search.setResponder(v -> {
                query = v;
                offset = 0;
            });
            addRenderableWidget(search);
            addRenderableWidget(new StudioButton("닫기", width / 2 - 65, height - 26, 130, 20, this::onClose));
        }

        boolean scrollUi(double x, double y, double d) {
            offset = Math.max(0, Math.min(offset + (d < 0 ? 3 : - 3), Math.max(0, rows().size() - count())));
            return true;
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            g.fill(0, 0, width, height, 0xff242830);
            g.drawCenteredString(font, "편집기 단축키 / 마우스 조작", width / 2, 10, 0xffe4e8ef);
            var rows = rows();
            offset = Math.max(0, Math.min(offset, Math.max(0, rows.size() - count())));
            for (int i = 0; i < count() && i + offset < rows.size(); i++) {
                String[] r = rows.get(i + offset);
                int yy = 54 + i * 19;
                g.fill(left(), yy, left() + span(), yy + 18, r[1].isEmpty() ? 0xff34485b : 0xff191e25);
                if (r[1].isEmpty())
                    g.drawString(font, r[0], left() + 6, yy + 5, 0xff9dc9ed);
                else {
                    int k = span() / 2;
                    g.drawString(font, font.plainSubstrByWidth(r[1], k - 12), left() + 6, yy + 5, 0xffe4e8ef);
                    g.drawString(font, font.plainSubstrByWidth(r[2], span() - k - 12), left() + k, yy + 5, 0xffc2cbd6);
                }
            }
            g.drawString(font, "검색 / 휠 스크롤 · " + rows.size() + " 항목", left(), height - 42, 0xffaab8c8);
            renderControls(g, x, y, d);
        }

        public void onClose() {
            minecraft.setScreen(owner);
        }
    }

    static class Layers extends ScaledScreen {
        final Editor owner;
        int offset;
        Element target;
        EditBox label;

        Layers(Editor e) {
            super(Component.literal("레이어 관리"));
            owner = e;
            target = e.selected;
        }

        void btn(String t, int x, int y, int w, Runnable r) {
            addRenderableWidget(new StudioButton(t, x, y, w, 20, r));
        }

        List<Element> rows() {
            var a = new ArrayList<Element>();
            for (Element e : owner.l.elements)
                if (e.page == 0 || e.page == owner.currentPage)
                    a.add(e);
            Collections.reverse(a);
            return a;
        }

        void change(Runnable r) {
            owner.checkpoint();
            r.run();
            rebuildWidgets();
        }

        protected void init() {
            setupUi();
            int x = width / 2 - 150;
            var rows = rows();
            int count = Math.max(1, (height - 150) / 23);
            offset = Math.max(0, Math.min(offset, Math.max(0, rows.size() - count)));
            for (int i = 0; i < Math.min(count, rows.size() - offset); i++) {
                Element a = rows.get(i + offset);
                int y = 24 + i * 23;
                String n = a.layerName.isBlank() ? a.type + ": " + (a.type.equals("image") && !a.assetName.isBlank() ? a.assetName : a.value) : a.layerName;
                btn((target == a ? "> " : "") + font.plainSubstrByWidth(n, 174), x, y, 190, () -> {
                    target = a;
                    rebuildWidgets();
                });
                btn(a.editorHidden ? "표시" : "숨김", x + 192, y, 52, () -> change(() -> a.editorHidden = !a.editorHidden));
                btn(a.locked ? "해제" : "잠금", x + 246, y, 52, () -> change(() -> a.locked = !a.locked));
            }
            int y = height - 118;
            btn("이전", x, y, 60, () -> {
                offset -= count;
                rebuildWidgets();
            });
            btn("다음", x + 62, y, 60, () -> {
                offset += count;
                rebuildWidgets();
            });
            btn("위로", x + 124, y, 55, () -> move(1));
            btn("아래로", x + 181, y, 55, () -> move(- 1));
            btn("선택", x + 238, y, 60, () -> {
                if (target != null)
                    owner.select(target);
                onClose();
            });
            label = new StudioField(font, x, y + 23, 230, 20, Component.empty());
            label.setMaxLength(128);
            label.setValue(target == null ? "" : target.layerName);
            addRenderableWidget(label);
            btn("이름 적용", x + 232, y + 23, 66, () -> {
                if (target != null) {
                    String n = label.getValue();
                    change(() -> target.layerName = n);
                }
            });
            String[] names = {
                "왼쪽", "가로중앙", "오른쪽", "상단", "세로중앙", "하단", "가로간격", "세로간격"
            };
            for (int i = 0; i < 8; i++) {
                int k = i;
                btn(names[i], x + (i % 4) * 75, y + 46 + (i / 4) * 23, 73, () -> align(k));
            }
            btn("닫기", x, height - 24, 298, this::onClose);
        }

        void move(int d) {
            if (target == null)
                return;
            int i = owner.l.elements.indexOf(target), j = i + d;
            if (i >= 0 && j >= 0 && j < owner.l.elements.size())
                change(() -> Collections.swap(owner.l.elements, i, j));
        }

        void align(int k) {
            owner.alignSelection(k, false);
        }

        public void onClose() {
            minecraft.setScreen(owner);
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            renderBackground(g);
            g.drawCenteredString(font, title, width / 2, 8, 0xffffff);
            renderControls(g, x, y, d);
        }
    }

    static class Picker extends ScaledScreen {
        final Editor owner;
        List<String> files = new ArrayList<>();
        final Map<String, ResourceLocation> thumbs = new HashMap<>();
        final Map<String, String> errors = new HashMap<>();
        final Map<String, int[]> sizes = new HashMap<>();
        int scanGeneration = 0;
        int offset = 0, filter = 0;
        String chosen = "", status = "";
        EditBox search;
        String query = "";
        long lastClick;
        String lastName = "";
        GifTexture animation;
        final Screen returnScreen;
        final java.util.function.Consumer<String> callback;
        boolean allMedia = false;

        Picker(Editor e) {
            this(e, null, null);
        }

        Picker(Editor e, Screen parent, java.util.function.Consumer<String> callback) {
            super(Component.literal("이미지 라이브러리"));
            owner = e;
            returnScreen = parent;
            this.callback = callback;
            if (callback != null)
                filter = 1;
        }

        int cols() {
            return Math.max(1, (width - 20) / 100);
        }

        int rows() {
            return Math.max(1, (height - 100) / 78);
        }

        int cell() {
            return (width - 20) / cols();
        }

        List<String> shown() {
            return files.stream().filter(n -> n.toLowerCase(java.util.Locale.ROOT).contains(query.toLowerCase(java.util.Locale.ROOT))).filter(n -> (callback == null
                || allMedia || n.endsWith(".png")) && (filter == 0 || n.endsWith(filter == 1 ? ".png" : filter == 2 ? ".gif" : ".mp4"))).toList();
        }

        void scan() {
            clearThumbs();
            errors.clear();
            sizes.clear();
            int generation = ++ scanGeneration;
            status = "목록 준비 중";
            offset = 0;
            chosen = "";
            final Path workspace = ClientWorkspace.root();
            final Path folder = workspace.resolve("textures");
            java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try {
                    Files.createDirectories(folder);
                    try (var stream = Files.list(folder)) {
                        return AssetNames.visible(folder, stream.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".png")
                            || n.endsWith(".gif") || n.endsWith(".mp4")).sorted().toList());
                    }
                } catch (Exception e) {
                    throw new java.util.concurrent.CompletionException(e);
                }
            }, MediaCache.IO).whenComplete((result, error) -> Minecraft.getInstance().execute(() -> {
                if (generation != scanGeneration || !workspace.equals(ClientWorkspace.root()))
                    return;
                if (error != null) {
                    status = error.toString();
                    return;
                }
                files = result;
                status = "";
            }));
        }

        protected void init() {
            setupUi();
            if (files.isEmpty())
                scan();
            search = new StudioField(font, 10, 25, Math.max(60, width - 230), 20, Component.empty());
            search.setValue(query);
            search.setResponder(v -> {
                query = v;
                offset = 0;
            });
            addRenderableWidget(search);
            addRenderableWidget(new StudioButton("새로고침", width - 215, 25, 70, 20, () -> {
                MediaCache.refreshLocal();
                scan();
            }));
            addRenderableWidget(new StudioButton("폴더 열기", width - 140, 25, 70, 20, () -> {
                try {
                    dirs();
                    net.minecraft.Util.getPlatform().openFile(ClientWorkspace.root().resolve("textures").toFile());
                } catch (Exception e) {
                    status = e.toString();
                }
            }));
            addRenderableWidget(new StudioButton("닫기", width - 65, 25, 55, 20, this::onClose));
            for (int i = 0; i < (callback == null || allMedia ? 4 : 2); i++) {
                int k = i;
                addRenderableWidget(new StudioButton(new String[] {
                    "전체", "PNG", "GIF", "MP4"
                }
                [i], 10 + i * 62, 48, 60, 18, () -> {
                    filter = k;
                    offset = 0;
                }));
            }
            addRenderableWidget(new StudioButton(callback == null ? "추가" : "선택 완료", width - 85, height - 25, 75, 20, this::addChosen));
        }

        void clearThumbs() {
            if (animation != null) {
                animation.close();
                animation = null;
            }
            for (var r : thumbs.values())
                Minecraft.getInstance().getTextureManager().release(r);
            thumbs.clear();
        }

        ResourceLocation thumbnail(String n) {
            var e = MediaCache.get(n, true);
            if (e.error != null)
                errors.put(n, e.error);
            if (e.id != null)
                sizes.put(n, new int[] {
                    e.w, e.h
                });
            return e.id;
        }

        void addChosen() {
            if (chosen.isEmpty())
                return;
            if (thumbnail(chosen) == null) {
                status = errors.getOrDefault(chosen, "이미지 준비 중");
                return;
            }
            var full = MediaCache.get(chosen, false);
            if (full.error != null) {
                status = full.error;
                return;
            }
            if (full.id == null && full.gif == null) {
                status = "이미지 준비 중 / 잠시 후 추가";
                return;
            }
            if (callback != null) {
                callback.accept(chosen);
                minecraft.setScreen(returnScreen);
                return;
            }
            int[] sz = sizes.get(chosen);
            owner.apply();
            owner.checkpoint();
            Element a = new Element();
            a.page = owner.currentPage;
            a.type = "image";
            a.value = chosen;
            a.assetName = chosen;
            if (chosen.endsWith(".mp4"))
                a.mediaLoop = false;
            double k = Math.min(1, Math.min((double) owner.cw() / sz[0], (double) owner.ch() / sz[1]));
            a.w = Math.max(1, (int)(sz[0] * k));
            a.h = Math.max(1, (int)(sz[1] * k));
            a.x = (owner.cw() - a.w) / 2;
            a.y = (owner.ch() - a.h) / 2;
            owner.l.elements.add(a);
            owner.select(a);
            minecraft.setScreen(owner);
        }

        protected void renderUi(GuiGraphics g, int x, int y, float dt) {
            g.fill(0, 0, width, height, 0xff242830);
            g.drawCenteredString(font, title, width / 2, 8, 0xffffff);
            var list = shown();
            offset = Math.max(0, Math.min(offset, Math.max(0, (list.size() + cols() - 1) / cols() - rows())));
            int start = offset * cols(), end = Math.min(list.size(), start + cols() * rows());
            var keep = new HashSet<String>(list.subList(Math.min(start, list.size()), end));
            for (var it = thumbs.entrySet().iterator(); it.hasNext();) {
                var e = it.next();
                if (!keep.contains(e.getKey())) {
                    Minecraft.getInstance().getTextureManager().release(e.getValue());
                    it.remove();
                }
            }
            for (int i = start; i < end; i++) {
                String n = list.get(i);
                int xx = 10 + (i - start) % cols() * cell(), yy = 70 + (i - start) / cols() * 78;
                g.fill(xx, yy, xx + cell() - 4, yy + 74, 0xff191e25);
                g.renderOutline(xx, yy, cell() - 4, 74, n.equals(chosen) ? 0xff80bce9 : 0xff414955);
                var r = thumbnail(n);
                if (r != null) {
                    int[] sz = sizes.get(n);
                    double k = Math.min((cell() - 12) / (double) sz[0], 52.0 / sz[1]);
                    int w = Math.max(1, (int)(sz[0] * k)), h = Math.max(1, (int)(sz[1] * k));
                    int px = xx + (cell() - 4 - w) / 2, py = yy + 3 + (52 - h) / 2;
                    if (!n.equals(chosen) || !n.endsWith(".gif") || !MediaCache.draw(g, n, px, py, w, h))
                        g.blit(r, px, py, 0, 0, w, h, w, h);
                } else
                    g.drawCenteredString(font, errors.containsKey(n) ? "파일 오류" : "로딩 중", xx + cell() / 2, yy + 24, 0xffcccccc);
                g.drawCenteredString(font, font.plainSubstrByWidth(n, cell() - 10), xx + (cell() - 4) / 2, yy + 60, 0xffe4e8ef);
            }
            g.drawString(font, font.plainSubstrByWidth(list.size() + "개 / " + chosen + " " + status, Math.max(1, width - 100)),
                10, height - 20, 0xffe4e8ef);
            renderControls(g, x, y, dt);
        }

        boolean clickUi(double x, double y, int b) {
            if (b == 0 && x >= 10 && x < width - 10 && y >= 70 && y < 70 + rows() * 78) {
                var list = shown();
                int i = (offset + (int)(y - 70) / 78) * cols() + (int)(x - 10) / cell();
                if (i < list.size() && (int)(x - 10) / cell() < cols()) {
                    String n = list.get(i);
                    long now = System.currentTimeMillis();
                    boolean twice = n.equals(lastName) && now - lastClick < 350;
                    lastName = n;
                    lastClick = now;
                    if (!n.equals(chosen)) {
                        if (animation != null) {
                            animation.close();
                            animation = null;
                        }
                        chosen = n;
                        status = "";
                        if (thumbnail(n) == null)
                            status = errors.getOrDefault(n, "이미지 준비 중");
                        MediaCache.get(n, false);
                    }
                    if (twice)
                        addChosen();
                    return true;
                }
            }
            return super.clickUi(x, y, b);
        }

        boolean scrollUi(double x, double y, double d) {
            offset = Math.max(0, Math.min(offset + (d < 0 ? 1 : - 1), Math.max(0, (shown().size() + cols() - 1) / cols() - rows())));
            return true;
        }

        public void onClose() {
            minecraft.setScreen(returnScreen == null ? owner : returnScreen);
        }

        public void removed() {
            clearThumbs();
        }
    }

    static net.minecraft.world.item.ItemStack stack(Element a) throws Exception {
        return stack(a, a.value, false);
    }

    static net.minecraft.world.item.ItemStack stack(Element a, String value, boolean bound) throws Exception {
        var id = ResourceLocation.tryParse("%row_item%".equals(value) ? "minecraft:diamond" : value);
        if (id == null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)) {
            if (a.dynamicGenerated || bound)
                id = new ResourceLocation("minecraft:paper");
            else
                throw new IOException("아이템 없음");
        }
        var st = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id));
        if (!bound && a.nbt != null && !a.nbt.isBlank())
            st.setTag(net.minecraft.nbt.TagParser.parseTag(a.nbt));
        return st;
    }

    static class EventEditor extends ScaledScreen {
        final Screen parent;
        final Editor owner;
        final Element target;
        final boolean clickMode;
        final ArrayList<EventStep> steps;
        int selected = 0;
        EditBox value, delay;
        String status = "";
        static final List<String> kinds = List.of("player", "close", "open", "page", "show", "hide", "enable", "disable",
            "sound", "play", "pause", "stop", "chat", "title","set_var","add_var","if_var","skip");
        static final List<String> labels = List.of("플레이어 명령어", "GUI 닫기", "GUI 열기", "페이지 이동", "요소 표시", "요소 숨기기", "버튼 활성화",
            "버튼 비활성화", "사운드", "영상 재생", "영상 일시정지", "영상 정지", "채팅", "타이틀","변수 설정","변수 더하기","조건 분기","단계 건너뛰기");

        EventEditor(Properties p) {
            this(p,p.owner,p.draft,false);
        }
        EventEditor(Editor owner,Element e){this(owner,owner,e,true);}
        private EventEditor(Screen parent,Editor owner,Element target,boolean clickMode){
            super(Component.literal(clickMode?"클릭 이벤트":"고급 이벤트"));
            this.parent=parent;this.owner=owner;this.target=target;this.clickMode=clickMode;
            steps=new ArrayList<>();
            var list=clickMode?target.clickEvents:target.events;
            if(list!=null)for(var e:list)if(e!=null&&steps.size()<32)steps.add(G.fromJson(G.toJson(e),EventStep.class));
        }

        void btn(String t, int x, int y, int w, Runnable r) {
            addRenderableWidget(new StudioButton(t, x, y, w, 20, r));
        }

        boolean collect() {
            if (steps.isEmpty() || value == null)
                return true;
            try {
                int n = Integer.parseInt(delay.getValue());
                if (n < 0 || n > 3600)
                    throw new IllegalArgumentException();
                steps.get(selected).delay = n;
                steps.get(selected).value = value.getValue();
                status = "";
                return true;
            } catch (Exception e) {
                status = "대기 시간: 0~3600초";
                return false;
            }
        }

        int left, top, wide, tall, listW, right, rw, offset;
        boolean picking = false;
        static final String[] hints = {
            "플레이어 권한으로 명령어를 실행합니다.", "현재 GUI를 닫습니다. 입력할 내용이 없습니다.", "저장된 GUI 이름을 입력합니다.", "이동할 페이지 번호를 입력합니다 (1부터).",
                "표시할 요소의 레이어 이름 또는 ID를 입력합니다.", "숨길 요소의 레이어 이름 또는 ID를 입력합니다.", "활성화할 버튼의 레이어 이름 또는 ID를 입력합니다.", "비활성화할 버튼의 레이어 이름 또는 ID를 입력합니다.",
                "마인크래프트 사운드 ID를 입력합니다.", "재생할 MP4 요소의 이름 또는 ID를 입력합니다.", "일시정지할 MP4 요소의 이름 또는 ID를 입력합니다.", "정지할 MP4 요소의 이름 또는 ID를 입력합니다.",
                "플레이어에게 채팅 메시지를 표시합니다.", "화면 중앙에 타이틀을 표시합니다.", "변수=값 (기존 변수만 변경)", "변수=숫자 (기존 숫자에 더하기)", "변수|eq/ne/ge/le|비교값|실패시 건너뛸 단계 수", "다음 N개 단계 건너뛰기 (1~31)"
        };
        static final String[] examples = {
            "spawn", "", "tutorial_complete", "2", "완료이미지", "영상1", "다음버튼", "다음버튼", "minecraft:entity.player.levelup", "영상2", "영상2", "영상2",
                "시청을 완료했습니다!", "튜토리얼 완료!","count=1","count=1","ready|eq|true|1","1"
        };

        int rows() {
            return Math.max(1, (tall - 104) / 28);
        }

        void reveal() {
            offset = Math.max(0, Math.min(offset, Math.max(0, steps.size() - rows())));
            if (selected < offset)
                offset = selected;
            if (selected >= offset + rows())
                offset = selected - rows() + 1;
        }

        protected void init() {
            setupUi();
            uiFactor = Math.min(uiFactor, Math.min(minecraft.getWindow().getGuiScaledWidth() / 440f, minecraft.getWindow().getGuiScaledHeight() / 310f));
            width = (int) Math.ceil(minecraft.getWindow().getGuiScaledWidth() / uiFactor);
            height = (int) Math.ceil(minecraft.getWindow().getGuiScaledHeight() / uiFactor);
            wide = Math.min(540, width - 16);
            tall = Math.min(340, height - 12);
            left = (width - wide) / 2;
            top = (height - tall) / 2;
            listW = wide * 38 / 100;
            right = left + listW + 18;
            rw = left + wide - 10 - right;
            value = null;
            delay = null;
            reveal();
            btn("+ 추가", left + 8, top + 30, (listW - 12) / 2, () -> {
                if (collect() && steps.size() < 32) {
                    steps.add(new EventStep());
                    selected = steps.size() - 1;
                    picking = false;
                    rebuildWidgets();
                }
            });
            btn("삭제", left + 10 + (listW - 12) / 2, top + 30, (listW - 12) / 2, () -> {
                if (!steps.isEmpty() && collect()) {
                    steps.remove(selected);
                    selected = Math.max(0, Math.min(selected, steps.size() - 1));
                    picking = false;
                    rebuildWidgets();
                }
            });
            if (!steps.isEmpty()) {
                EventStep e = steps.get(selected);
                int k = Math.max(0, kinds.indexOf(e.kind));
                btn(labels.get(k) + " ▼", right, top + 30, rw, () -> {
                    if (collect()) {
                        picking = !picking;
                        rebuildWidgets();
                    }
                });
                if (picking) {
                    int cw = (rw - 4) / 2;
                    for (int i = 0; i < (clickMode?kinds.size():14); i++) {
                        final int n = i;
                        btn((i == k ? "• " : "") + labels.get(i), right + (i % 2) * (cw + 4), top + 56 + (i / 2) * 23, cw,
                            () -> {
                            e.kind = kinds.get(n);
                            picking = false;
                            rebuildWidgets();
                        });
                    }
                } else {
                    value = new StudioField(font, right, top + 72, rw, 18, Component.literal("실행 내용"));
                    value.setMaxLength(512);
                    value.setValue(e.value == null ? "" : e.value);
                    value.setEditable(k != 1);
                    addRenderableWidget(value);
                    delay = new StudioField(font, right, top + 158, rw, 18, Component.literal("대기 초"));
                    delay.setValue("" + e.delay);
                    addRenderableWidget(delay);
                    if(clickMode&&"if_var".equals(e.kind))btn("조건 분기 설정 ▾",right,top+208,rw,()->{if(collect())minecraft.setScreen(new BranchPanel(this,e));});
                    if (k >= 4 && k <= 7 || k >= 9 && k <= 11) {
                        btn("대상 목록에서 선택", right, top + 208, rw, () -> {
                            if (!collect())
                                return;
                            var targets = owner.l.elements.stream().filter(a -> k >= 9 ? videoElement(a) : k >= 6 ? "button".equals(a.type) : true).toList();
                            var names = targets.stream().map(a -> (a.layerName.isBlank() ? a.type : a.layerName) + " #" + (owner.l.elements.indexOf(a) + 1)).toList();
                            minecraft.setScreen(new ChoiceMenu(this, "이벤트 대상", names, - 1, i -> e.value = targets.get(i).mediaId));
                        });
                    }
                }
            }
            btn("↑ 위로", left + 8, top + tall - 50, (listW - 12) / 2, () -> {
                if (collect() && selected > 0) {
                    Collections.swap(steps, selected, selected - 1);
                    selected--;
                    rebuildWidgets();
                }
            });
            btn("↓ 아래로", left + 10 + (listW - 12) / 2, top + tall - 50, (listW - 12) / 2, () -> {
                if (collect() && selected + 1 < steps.size()) {
                    Collections.swap(steps, selected, selected + 1);
                    selected++;
                    rebuildWidgets();
                }
            });
            btn("취소", right, top + tall - 28, (rw - 4) / 2, () -> minecraft.setScreen(parent));
            btn("적용", right + (rw + 4) / 2, top + tall - 28, (rw - 4) / 2, () -> {
                if (collect()) {
                    if(clickMode){
                        if(!owner.l.elements.contains(target)||target.locked||!ClickSequences.supports(target))return;
                        if(steps.stream().anyMatch(e->!ClickSequences.valid(e,owner.l.pages)||!ClickSequences.linked(e,owner.l.variableDefaults))){status="이벤트 종류 / 실행 값 확인";return;}
                        owner.checkpoint();target.clickEvents=steps;owner.refreshSelection(target);
                    }else target.events=steps;
                    minecraft.setScreen(parent);
                }
            });
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            renderBackground(g);
            panel(g, left, top, wide, tall);
            g.drawString(font, clickMode?"클릭 이벤트 · 기존 클릭 동작 대체":"고급 이벤트 편집기", left + 10, top + 10, 0xffe4e8ef);
            g.drawString(font, steps.size() + " / 32", left + wide - 54, top + 10, 0xff9caec2);
            g.fill(left + listW + 9, top + 28, left + listW + 10, top + tall - 8, 0xff46505e);
            for (int j = 0; j < rows() && offset + j < steps.size(); j++) {
                int i = offset + j, yy = top + 56 + j * 28;
                EventStep e = steps.get(i);
                g.fill(left + 8, yy, left + listW + 4, yy + 25, i == selected ? 0xff365e85 : 0xff30353e);
                g.drawString(font, font.plainSubstrByWidth((i + 1) + ". " + labels.get(Math.max(0, kinds.indexOf(e.kind))),
                    listW - 12), left + 12, yy + 3, 0xffffffff);
                g.drawString(font, font.plainSubstrByWidth(e.delay + "초 | " + (e.value == null ? "" : e.value), listW - 12),
                    left + 12, yy + 14, 0xffaab8c8);
            }
            if (steps.isEmpty())
                g.drawString(font, "+ 추가로 시작하세요", right, top + 72, 0xffaab8c8);
            else if (!picking) {
                int k = Math.max(0, kinds.indexOf(steps.get(selected).kind));
                g.drawString(font, "실행 내용", right, top + 60, 0xffe4e8ef);
                g.fill(right, top + 96, right + rw, top + 142, 0xff1b2530);
                g.drawWordWrap(font, Component.literal(hints[k]), right + 4, top + 100, rw - 8, 0xffb8c8da);
                if (!examples[k].isEmpty())
                    g.drawString(font, font.plainSubstrByWidth("예시: " + examples[k], rw - 8), right + 4, top + 130, 0xffe4bb86);
                g.drawString(font, "실행 전 대기 (초)", right, top + 146, 0xffe4e8ef);
                g.drawWordWrap(font, Component.literal("이전 이벤트 실행 후 대기합니다. 0 = 즉시 실행"), right, top + 182, rw, 0xffaab8c8);
            }
            g.drawString(font, font.plainSubstrByWidth(status, rw), right, top + tall - 40, 0xffffaa77);
            renderControls(g, x, y, d);
        }

        boolean clickUi(double x, double y, int b) {
            if (b == 0 && x >= left + 8 && x < left + listW + 4 && y >= top + 56 && y < top + 56 + rows() * 28) {
                int i = offset + (int)(y - top - 56) / 28;
                if (i < steps.size() && collect()) {
                    selected = i;
                    picking = false;
                    rebuildWidgets();
                }
                return true;
            }
            return super.clickUi(x, y, b);
        }

        boolean scrollUi(double x, double y, double d) {
            if (x >= left && x < left + listW + 8) {
                offset = Math.max(0, Math.min(offset + (d < 0 ? 1 : - 1), Math.max(0, steps.size() - rows())));
                return true;
            }
            return super.scrollUi(x, y, d);
        }

        public void onClose() {
            minecraft.setScreen(parent);
        }
    }

    static class ColorPicker extends ScaledScreen implements FloatingWorkspace.Window {
        final FloatPosition floating = new FloatPosition("color");
        final Editor owner;
        final Element bound;
        final String label, original;
        final java.util.function.Supplier<String> get;
        final java.util.function.Consumer<String> set;
        boolean dragCheckpoint;
        float hue, sat, val;
        EditBox hex;
        final EditBox[] rgb = new EditBox[3];
        boolean updating, showFavorites;
        int dragMode;
        final List<String> recent = new ArrayList<>();
        final List<String> favorites = new ArrayList<>();

        ColorPicker(Editor owner, Element bound, String label, java.util.function.Supplier<String> get, java.util.function.Consumer<String> set) {
            super(Component.literal(label));
            this.owner = owner;
            this.bound = bound;
            this.label = label;
            this.get = get;
            this.set = set;
            this.original = get.get();
            setColor(textArgb(original, 255));
            try {
                for (String c : Files.readAllLines(ROOT.resolve("favorite-colors.txt")))
                    if (c.matches("[0-9A-F]{6}") && !favorites.contains(c) && favorites.size() < 8)
                        favorites.add(c);
            } catch (IOException ignored) {}
            try {
                for (String c : Files.readAllLines(ROOT.resolve("recent-colors.txt")))
                    if (c.matches("[0-9A-F]{6}") && !recent.contains(c) && recent.size() < 8)
                        recent.add(c);
            } catch (IOException ignored) {}
        }

        void saveFavorites() {
            try {
                Files.createDirectories(ROOT);
                Files.write(ROOT.resolve("favorite-colors.txt"), favorites);
            } catch (IOException ignored) {}
        }

        void setColor(int c) {
            float[] h = java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
            hue = h[0];
            sat = h[1];
            val = h[2];
        }

        int left() {
            return floating.x;
        }

        int top() {
            return floating.y;
        }

        int color() {
            return java.awt.Color.HSBtoRGB(hue, sat, val);
        }

        String code() {
            return String.format("%06X", color() & 0xffffff);
        }

        public FloatPosition position() {
            return floating;
        }

        public int windowWidth() {
            return 230;
        }

        public int windowHeight() {
            return 248;
        }

        public boolean valid() {
            return owner.l.elements.contains(bound) && !bound.locked;
        }

        boolean editable() {
            return valid() && !bound.locked;
        }

        void changeColor(String value) {
            if (!editable() || Objects.equals(value, get.get()))
                return;
            owner.apply();
            if (dragMode == 0 || !dragCheckpoint) {
                owner.checkpoint();
                dragCheckpoint = dragMode != 0;
            }
            set.accept(value);
            if (dragMode == 0)
                owner.refreshEditorWidgets();
        }

        void syncFields(EditBox skip) {
            int c = color();
            String hexCode = String.format("%06X", c & 0xffffff);
            updating = true;
            try {
                if (hex != skip && !hex.getValue().equals(hexCode))
                    hex.setValue(hexCode);
                for (int i = 0; i < 3; i++)
                    if (rgb[i] != skip) {
                        String channel = Integer.toString(c >> (16 - 8 * i) & 255);
                        if (!rgb[i].getValue().equals(channel))
                            rgb[i].setValue(channel);
                    }
            } finally {
                updating = false;
            }
            changeColor(hexCode);
        }

        protected void init() {
            setupUi();
            floating.clamp(width, height, 230, 248);
            if (floating.collapsed)
                return;
            int x = left(), y = top();
            hex = new StudioField(font, x + 12, y + 151, 96, 18, Component.literal("HEX"));
            hex.setMaxLength(7);
            hex.setValue(code());
            addRenderableWidget(hex);
            addRenderableWidget(new StudioButton(showFavorites ? "즐겨찾기" : "최근 색상", x + 114, y + 151, 74, 18, () -> {
                showFavorites = !showFavorites;
                rebuildWidgets();
            }));
            addRenderableWidget(new StudioButton("★", x + 192, y + 151, 26, 18, () -> {
                String c = code();
                if (!favorites.remove(c)) {
                    if (favorites.size() >= 8)
                        favorites.remove(7);
                    favorites.add(0, c);
                }
                saveFavorites();
                showFavorites = true;
                rebuildWidgets();
            }));
            for (int i = 0; i < 3; i++) {
                final int k = i;
                rgb[i] = new StudioField(font, x + 12 + i * 70, y + 181, 62, 18, Component.literal("RGB"));
                rgb[i].setMaxLength(3);
                rgb[i].setValue("" + (color() >> (16 - 8 * i) & 255));
                rgb[i].setResponder(v -> {
                    if (updating)
                        return;
                    try {
                        int n = Integer.parseInt(v);
                        if (n < 0 || n > 255)
                            return;
                        int shift = 16 - 8 * k;
                        setColor((color() & ~(255 << shift)) | (n << shift));
                        syncFields(rgb[k]);
                    } catch (NumberFormatException ignored) {}
                });
                addRenderableWidget(rgb[i]);
            }
            hex.setResponder(v -> {
                if (updating)
                    return;
                String t = v.replace("#", "");
                if (t.matches("[0-9a-fA-F]{6}")) {
                    setColor(Integer.parseInt(t, 16));
                    syncFields(hex);
                }
            });
            addRenderableWidget(new StudioButton("되돌리기", x + 12, y + 224, 100, 20, () -> {
                changeColor(original);
                onClose();
            }));
            addRenderableWidget(new StudioButton("완료", x + 118, y + 224, 100, 20, () -> {
                String c = code();
                recent.remove(c);
                recent.add(0, c);
                try {
                    Files.createDirectories(ROOT);
                    Files.write(ROOT.resolve("recent-colors.txt"), recent.subList(0, Math.min(8, recent.size())));
                } catch (IOException ignored) {}
                onClose();
            }));
        }

        protected void renderUi(GuiGraphics g, int mx, int my, float d) {
            g.pose().pushPose();
            try {
                int x = left(), y = top();
                panel(g, x, y, 230, floating.collapsed ? 20 : 248);
                floatingHeader(g, font, label + " · " + (bound.layerName.isBlank() ? bound.value : bound.layerName), floating,
                    230);
                if (floating.collapsed)
                    return;
                ColorPickerGradient.draw(g, x + 12, y + 24, hue);
                int cx = x + 12 + Math.round(sat * 143), cy = y + 24 + Math.round((1 - val) * 111);
                g.renderOutline(cx - 3, cy - 3, 7, 7, 0xffffffff);
                g.renderOutline(x + 160, y + 22 + Math.round(hue * 111), 18, 5, 0xffffffff);
                g.fill(x + 182, y + 24, x + 218, y + 55, color());
                g.fill(x + 182, y + 56, x + 218, y + 87, textArgb(original, 255));
                g.drawString(font, "HEX", x + 12, y + 140, 0xffb8c5d4);
                for (int i = 0; i < 3; i++)
                    g.drawString(font, "" + "RGB".charAt(i), x + 12 + i * 70, y + 170, 0xffb8c5d4);
                List<String> palette = showFavorites ? favorites : recent;
                for (int i = 0; i < Math.min(8, palette.size()); i++) {
                    int xx = x + 12 + i * 26;
                    g.fill(xx, y + 204, xx + 22, y + 219, textArgb(palette.get(i), 255));
                    g.renderOutline(xx, y + 204, 22, 15, 0xff66717e);
                }
                renderControls(g, mx, my, d);
                g.flush();
            } finally {
                g.pose().popPose();
            }
        }

        void pick(double x, double y) {
            if (dragMode == 1) {
                sat = (float) Math.max(0, Math.min(1, (x - left() - 12) / 143));
                val = 1 - (float) Math.max(0, Math.min(1, (y - top() - 24) / 111));
            } else if (dragMode == 2)
                hue = (float) Math.max(0, Math.min(1, (y - top() - 24) / 111));
            syncFields(null);
        }

        boolean clickUi(double x, double y, int b) {
            if (b == 0 && x >= left() && x < left() + 230 && y >= top() && y < top() + 20) {
                if (x >= left() + 210) {
                    onClose();
                } else if (x >= left() + 190) {
                    floating.collapsed = !floating.collapsed;
                    floating.save();
                    rebuildWidgets();
                } else if (x >= left() + 170) {
                    floating.pinned = !floating.pinned;
                    floating.save();
                } else
                    floating.start(x, y);
                return true;
            }
            if (floating.collapsed)
                return true;
            if (b == 0 && y >= top() + 204 && y < top() + 219) {
                int i = (int)(x - left() - 12) / 26;
                List<String> palette = showFavorites ? favorites : recent;
                if (x >= left() + 12 && i >= 0 && i < palette.size() && i < 8) {
                    setColor(Integer.parseInt(palette.get(i), 16));
                    syncFields(null);
                    return true;
                }
            }
            if (b == 0 && y >= top() + 24 && y < top() + 136) {
                if (x >= left() + 12 && x < left() + 156)
                    dragMode = 1;
                else if (x >= left() + 162 && x < left() + 176)
                    dragMode = 2;
                if (dragMode != 0) {
                    dragCheckpoint = false;
                    pick(x, y);
                    return true;
                }
            }
            return super.clickUi(x, y, b);
        }

        public boolean dragUi(double x, double y, int b, double dx, double dy) {
            if (b == 0 && floating.moving) {
                int ox = floating.x, oy = floating.y;
                floating.move(x, y, width, height, 230, 248);
                moveWidgets(floating.x - ox, floating.y - oy);
                return true;
            }
            if (b == 0 && dragMode != 0) {
                pick(x, y);
                return true;
            }
            return super.dragUi(x, y, b, dx, dy);
        }

        public boolean releaseUi(double x, double y, int b) {
            if (floating.moving) {
                floating.moving = false;
                floating.save();
                return true;
            }
            if (dragMode != 0) {
                dragMode = 0;
                dragCheckpoint = false;
                owner.refreshEditorWidgets();
                return true;
            }
            return super.releaseUi(x, y, b);
        }

        @Override
        public void tick() {
            if (!editable() || floating.collapsed || dragMode != 0 || getFocused() instanceof EditBox)
                return;
            if (!code().equalsIgnoreCase(get.get())) {
                setColor(textArgb(get.get(), 255));
                updating = true;
                try {
                    hex.setValue(code());
                    for (int i = 0; i < 3; i++)
                        rgb[i].setValue("" + (color() >> (16 - 8 * i) & 255));
                } finally {
                    updating = false;
                }
            }
        }

        public void onClose() {
            owner.windows.close(this);
            owner.refreshEditorWidgets();
        }
    }

    static class SurfaceDesign extends ScaledScreen {
        final Editor owner;
        final Screen parent;
        final Element target, draft;
        final Map<String, EditBox> fields = new LinkedHashMap<>();
        String status = "";
        boolean applyChildren = false;

        SurfaceDesign(Editor owner, Screen parent, Element target) {
            super(Component.literal("표면 디자인"));
            this.owner = owner;
            this.parent = parent;
            this.target = target;
            draft = G.fromJson(G.toJson(target), Element.class);
        }

        boolean scroll() {
            return ScrollScene.isScroll(target);
        }

        int pw() {
            return Math.min(390, width - 12);
        }

        int px() {
            return (width - pw()) / 2;
        }

        int py() {
            return Math.max(4, (height - 250) / 2);
        }

        void btn(String label, int x, int y, int w, Runnable r) {
            addRenderableWidget(new StudioButton(label, x, y, w, 20, r));
        }

        void field(String label, String v, int x, int y, int w, int length) {
            EditBox box = new StudioField(font, x, y, w, 18, Component.literal(label));
            box.setMaxLength(length);
            box.setValue(v == null ? "" : v);
            fields.put(label, box);
            addRenderableWidget(box);
        }

        String hex(String label) {
            String v = fields.get(label).getValue().trim();
            if (!v.isEmpty() && !v.matches("[0-9a-fA-F]{6}"))
                throw new IllegalArgumentException();
            return v.toUpperCase(Locale.ROOT);
        }

        int num(String label, int min, int max) {
            int v = Integer.parseInt(fields.get(label).getValue());
            if (v < min || v > max)
                throw new IllegalArgumentException();
            return v;
        }

        boolean readFields() {
            try {
                String color = hex("배경 HEX"), border = hex("테두리 HEX");
                int radius = num("모서리", 0, 16), opacity = num("불투명도", 0, 100);
                int br = draft.scrollBarRadius, tr = draft.scrollTrackOpacity, th = draft.scrollThumbOpacity;
                if (scroll()) {
                    br = num("바 모서리", 0, 10);
                    tr = num("트랙 불투명도", 0, 100);
                    th = num("손잡이 불투명도", 0, 100);
                }
                draft.surfaceColor = color;
                draft.surfaceBorderColor = border;
                draft.surfaceRadius = radius;
                draft.surfaceOpacity = opacity;
                draft.scrollBarRadius = br;
                draft.scrollTrackOpacity = tr;
                draft.scrollThumbOpacity = th;
                return true;
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }

        void change(Runnable r) {
            if (!readFields()) {
                status = "HEX 6자리, 모서리 0~16, 불투명도 0~100 확인";
                return;
            }
            r.run();
            rebuildWidgets();
        }

        void preset(int i) {
            change(() -> {
                draft.surfaceStyle = SurfaceStyle.MODES.get(i);
                draft.surfaceColor = draft.surfaceBorderColor = "";
                draft.surfaceRadius = i == 3 ? 0 : 5;
                draft.surfaceOpacity = i == 1 ? 75 : 100;
                if (scroll())
                    ScrollSkin.preset(draft, i);
            });
        }

        void commit() {
            if (!readFields()) {
                status = "입력값 범위를 확인하세요 (HEX는 빈칸 또는 6자리)";
                return;
            }
            if (target.locked || !owner.l.elements.contains(target)) {
                status = "잠긴 요소는 수정할 수 없습니다.";
                return;
            }
            owner.checkpoint();
            SurfaceStyle.copySurface(draft, target);
            target.transparent = draft.transparent;
            target.slotCentered = draft.slotCentered;
            if (scroll()) {
                ScrollSkin.copy(draft, target);
                owner.scrollGuides.clear();
            }
            int n = 0;
            if (scroll() && applyChildren)
                for (Element e : ScrollAuthoring.children(owner.l, target)) {
                    if (!e.locked && !e.transparent && List.of("button", "slot").contains(e.type) && !SurfaceStyle.hasArt(e)) {
                        SurfaceStyle.copySurface(draft, e);
                        n++;
                    }
                }
            owner.status = "표면 디자인 적용" + (applyChildren ? " · 내용 " + n + "개" : "");
            if (parent == owner)
                owner.refreshEditorWidgets();
            onClose();
        }

        protected void init() {
            setupUi();
            fields.clear();
            int x = px() + 9, y = py(), w = pw() - 18, h = (w - 6) / 2, q = (w - 9) / 4, third = (w - 6) / 3;
            for (int i = 0; i < 4; i++) {
                final int j = i;
                btn((SurfaceStyle.mode(draft).equals(SurfaceStyle.MODES.get(i)) ? "• " : "") + SurfaceStyle.LABELS.get(i),
                    x + i * (q + 3), y + 22, q, () -> preset(j));
            }
            field("배경 HEX", draft.surfaceColor, x, y + 100, h, 6);
            field("테두리 HEX", draft.surfaceBorderColor, x + h + 6, y + 100, h, 6);
            field("모서리", "" + draft.surfaceRadius, x, y + 132, h, 3);
            field("불투명도", "" + draft.surfaceOpacity, x + h + 6, y + 132, h, 3);
            btn("투명 배경: " + (draft.transparent ? "ON" : "OFF"), x, y + 154, h, () -> change(() -> draft.transparent = !draft.transparent));
            if (scroll()) {
                btn("부드러운 휠: " + (draft.scrollSmooth ? "ON" : "OFF"), x + h + 6, y + 154, h, () -> change(() -> draft.scrollSmooth = !draft.scrollSmooth));
                field("바 모서리", "" + draft.scrollBarRadius, x, y + 186, third, 2);
                field("트랙 불투명도", "" + draft.scrollTrackOpacity, x + third + 3, y + 186, third, 3);
                field("손잡이 불투명도", "" + draft.scrollThumbOpacity, x + 2 * (third + 3), y + 186, third, 3);
                btn(applyChildren ? "✓ 카드에도 적용" : "□ 카드에도 적용", x, y + 207, h, () -> change(() -> applyChildren = !applyChildren));
                btn("PNG / 바 색상 편집", x + h + 6, y + 207, h, () -> {
                    if (readFields())
                        minecraft.setScreen(new ScrollArtPanel(this));
                    else
                        status = "입력값 범위를 확인하세요";
                });
            } else if ("slot".equals(target.type))
                btn("아이템 중앙: " + (draft.slotCentered ? "ON" : "OFF"), x + h + 6, y + 154, h, () -> change(() -> draft.slotCentered = !draft.slotCentered));
            btn("취소", x, y + 228, h, this::onClose);
            btn("적용 / 저장", x + h + 6, y + 228, h, this::commit);
        }

        protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
            renderBackground(g);
            int x = px() + 9, y = py(), w = pw() - 18, h = (w - 6) / 2;
            panel(g, px(), y, pw(), 250);
            g.drawCenteredString(font, scroll() ? "스크롤 · 표면 / 바 디자인" : "기본 요소 · 표면 디자인", width / 2, y + 7, 0xffe4e8ef);
            readFields();
            int previewY = y + 47, previewH = 31;
            g.fill(x, previewY, x + w, previewY + previewH, 0xff171f2a);
            if (scroll()) {
                int left = x + 8, wide = w - 16;
                SurfaceRenderer.draw(g, draft, left, previewY + 3, wide, 25, false, false, false);
                Element sample = new Element();
                SurfaceStyle.copySurface(draft, sample);
                sample.type = "button";
                sample.transparent = false;
                sample.surfaceOpacity = 85;
                SurfaceRenderer.draw(g, sample, left + 5, previewY + 7, wide - 24, 17, true, false, false);
                g.drawString(font, "목록 카드", left + 11, previewY + 12, 0xffe5edf7, false);
                SurfaceRenderer.bar(g, draft, new ScrollScene.Bar(true, new ScrollScene.Box(left + wide - 10, previewY + 5,
                    6, 21), new ScrollScene.Box(left + wide - 10, previewY + 5, 6, 11), 40));
            } else {
                for (int i = 0; i < 2; i++) {
                    int xx = x + 6 + i * h;
                    SurfaceRenderer.draw(g, draft, xx, previewY + 4, h - 6, 23, i == 1, false, false);
                    if ("slot".equals(target.type)) {
                        try {
                            g.renderItem(stack(target), xx + Math.max(2, (h - 22) / 2), previewY + 7);
                        } catch (Exception ignored) {}
                    } else
                        g.drawCenteredString(font, i == 0 ? "기본 버튼" : "호버 버튼", xx + (h - 6) / 2, previewY + 12, 0xffe5edf7);
                }
            }
            for (var entry : fields.entrySet()) {
                EditBox f = entry.getValue();
                g.drawString(font, font.plainSubstrByWidth(entry.getKey(), f.getWidth() + 8), f.getX() - 4, f.getY() - 11,
                    0xffacbacb, false);
            }
            String msg = status.isBlank() ? "빈 HEX = 프리셋 색상 · PNG / 투명 설정 우선" : status;
            if (!scroll())
                g.drawString(font, font.plainSubstrByWidth(msg, w), x, y + 184, status.isBlank() ? 0xff9fb3c9 : 0xffffc17d,
                    false);
            else if (!status.isBlank())
                g.drawString(font, font.plainSubstrByWidth(status, w), x, y + 80, 0xffffc17d, false);
            renderControls(g, mx, my, dt);
        }

        public void onClose() {
            minecraft.setScreen(parent);
        }
    }

    static class ScrollArtPanel extends ScaledScreen {
        final SurfaceDesign parent;
        final Element draft;
        final Element sample = new Element();
        String[] files;
        String track, thumb, status = "";
        EditBox t, k;

        ScrollArtPanel(SurfaceDesign p) {
            super(Component.literal("스크롤 PNG / 바 디자인"));
            parent = p;
            draft = p.draft;
            files = new String[] {
                draft.scrollBackgroundImage, draft.scrollTrackImage, draft.scrollThumbImage
            };
            track = draft.scrollTrackColor;
            thumb = draft.scrollThumbColor;
        }

        int pw() {
            return Math.min(380, width - 12);
        }

        int px() {
            return (width - pw()) / 2;
        }

        int py() {
            return Math.max(3, (height - 248) / 2);
        }

        void btn(String label, int x, int y, int w, Runnable r) {
            addRenderableWidget(new StudioButton(label, x, y, w, 20, r));
        }

        void choose(int i) {
            Picker p = new Picker(parent.owner, this, v -> {
                if (ScrollSkin.png(v))
                    files[i] = v;
            });
            minecraft.setScreen(p);
        }

        protected void init() {
            setupUi();
            int x = px() + 9, y = py(), w = pw() - 18, half = (w - 4) / 2;
            for (int i = 0; i < 3; i++) {
                int j = i, yy = y + 72 + i * 34;
                btn("선택", x + w - 83, yy + 4, 52, () -> choose(j));
                btn("X", x + w - 26, yy + 4, 26, () -> {
                    files[j] = "";
                });
            }
            t = new StudioField(font, x, y + 187, half, 18, Component.literal("트랙 HEX"));
            t.setMaxLength(6);
            t.setValue(track);
            t.setResponder(v -> track = v);
            addRenderableWidget(t);
            k = new StudioField(font, x + half + 4, y + 187, half, 18, Component.literal("손잡이 HEX"));
            k.setMaxLength(6);
            k.setValue(thumb);
            k.setResponder(v -> thumb = v);
            addRenderableWidget(k);
            btn("취소", x, y + 223, half, this::onClose);
            btn("적용", x + half + 4, y + 223, half, this::commit);
        }

        boolean color(String s) {
            return s != null && (s.isBlank() || s.matches("[0-9a-fA-F]{6}"));
        }

        void commit() {
            if (!color(track) || !color(thumb)) {
                status = "HEX는 빈칸 또는 6자리입니다.";
                return;
            }
            draft.scrollBackgroundImage = files[0];
            draft.scrollTrackImage = files[1];
            draft.scrollThumbImage = files[2];
            draft.scrollTrackColor = track.toUpperCase(Locale.ROOT);
            draft.scrollThumbColor = thumb.toUpperCase(Locale.ROOT);
            if (!files[0].isBlank())
                draft.transparent = false;
            onClose();
        }

        protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
            renderBackground(g);
            int x = px() + 9, y = py(), w = pw() - 18, half = (w - 4) / 2;
            panel(g, px(), y, pw(), 248);
            g.drawCenteredString(font, "스크롤 PNG / 바 디자인", width / 2, y + 7, 0xffe4e8ef);
            sample.type = "scroll";
            SurfaceStyle.copySurface(draft, sample);
            ScrollSkin.copy(draft, sample);
            sample.transparent = false;
            sample.scrollBackgroundImage = files[0];
            sample.scrollTrackImage = files[1];
            sample.scrollThumbImage = files[2];
            sample.scrollTrackColor = track;
            sample.scrollThumbColor = thumb;
            g.fill(x, y + 22, x + w, y + 64, 0xff171f2a);
            SurfaceRenderer.draw(g, sample, x + 4, y + 25, w - 8, 36, false, false, false);
            int bar = Math.max(3, Math.min(20, draft.scrollThickness));
            int bx = x + w - 12 - bar;
            SurfaceRenderer.bar(g, sample, new ScrollScene.Bar(true, new ScrollScene.Box(bx, y + 27, bar, 32), new ScrollScene.Box(bx,
                y + 30, bar, 14), 40));
            SurfaceRenderer.bar(g, sample, new ScrollScene.Bar(false, new ScrollScene.Box(x + 9, y + 54, Math.max(1, bx - x - 15),
                5), new ScrollScene.Box(x + 15, y + 54, Math.max(1, (bx - x - 15) / 3), 5), 40));
            String[] labels = {
                "컨테이너 배경", "스크롤 트랙 (바탕)", "스크롤 손잡이 (움직이는 바)"
            };
            for (int i = 0; i < 3; i++) {
                int yy = y + 72 + i * 34;
                g.fill(x, yy, x + 28, yy + 28, 0xff161c24);
                if (ScrollSkin.png(files[i])) {
                    var m = MediaCache.get(files[i], true);
                    if (m.id != null && m.w > 0 && m.h > 0) {
                        double q = Math.min(24.0 / m.w, 24.0 / m.h);
                        int iw = Math.max(1, (int)(m.w * q)), ih = Math.max(1, (int)(m.h * q));
                        g.blit(m.id, x + (28 - iw) / 2, yy + (28 - ih) / 2, 0, 0, iw, ih, iw, ih);
                    }
                }
                g.drawString(font, font.plainSubstrByWidth(labels[i], w - 120), x + 33, yy + 3, 0xffe4e8ef, false);
                g.drawString(font, font.plainSubstrByWidth(files[i].isBlank() ? "기본 색상" : files[i], w - 120), x + 33, yy + 16,
                    0xff9eb0c2, false);
            }
            g.drawString(font, "트랙 HEX", x, y + 175, 0xffaab8cc, false);
            g.drawString(font, "손잡이 HEX", x + half + 4, y + 175, 0xffaab8cc, false);
            g.drawString(font, font.plainSubstrByWidth(status.isBlank() ? "PNG는 바 크기에 맞춰 늘어납니다. 기본 색상은 PNG 미지정 시 표시." : status,
                w), x, y + 210, 0xffbacbdf, false);
            renderControls(g, mx, my, dt);
        }

        public void onClose() {
            minecraft.setScreen(parent);
        }
    }

    static class DynamicPanel extends ScaledScreen {
        final Editor owner;
        final Screen parent;
        final Element view;
        String source, template, cols, gap, pad, limit, previewRows, autoSeconds, status = "";
        boolean clickable;

        DynamicPanel(Editor owner, Screen parent, Element view) {
            super(Component.literal("동적 리스트 / API"));
            this.owner = owner;
            this.parent = parent;
            this.view = view;
            source = view.dynamicSource;
            template = view.dynamicTemplate;
            cols = "" + view.dynamicColumns;
            gap = "" + view.dynamicGap;
            pad = "" + view.dynamicPadding;
            limit = "" + view.dynamicLimit;
            previewRows = "" + view.dynamicPreviewRows;
            autoSeconds = "" + view.dynamicRefreshSeconds;
            clickable = view.dynamicClickable;
        }

        int pw() {
            return Math.min(370, width - 12);
        }

        int px() {
            return (width - pw()) / 2;
        }

        int py() {
            return Math.max(3, (height - 248) / 2);
        }

        void btn(String label, int x, int y, int w, Runnable a) {
            addRenderableWidget(new StudioButton(label, x, y, w, 20, a));
        }

        void field(String label, String value, int x, int y, int w, int max, java.util.function.Consumer<String> change) {
            EditBox f = new StudioField(font, x, y, w, 18, Component.literal(label));
            f.setMaxLength(max);
            f.setValue(value);
            f.setResponder(change);
            addRenderableWidget(f);
        }

        int n(String value, int min, int max) {
            int v = Integer.parseInt(value);
            if (v < min || v > max)
                throw new IllegalArgumentException();
            return v;
        }

        boolean valid() {
            if (ScrollAuthoring.valid(owner.l, view))
                return true;
            status = "스크롤 영역을 잠금 해제하세요.";
            return false;
        }

        boolean apply(boolean sample) {
            if (!valid())
                return false;
            try {
                int c = n(cols, 1, 8), g = n(gap, 0, 64), p = n(pad, 0, 64), l = n(limit, 1, 100), r = n(previewRows, 1,
                    100), seconds = n(autoSeconds, 0, 60);
                if (seconds > 0 && seconds < 5) {
                    status = "자동 갱신은 0 또는 5~60초";
                    return false;
                }
                String key = source.trim();
                if (sample && key.isBlank())
                    key = ApiAuthoring.defaultSource(owner.l);
                if (!key.isBlank() && !dev.customgui.api.DynamicListApi.validKey(key)) {
                    status = "소스 ID 형식: addon:list";
                    return false;
                }
                if (sample) {
                    if (!DynamicLayout.template(owner.l, view, template).isEmpty() || owner.l.elements.size() > 496) {
                        status = "템플릿이 이미 있거나 요소 한도가 부족합니다.";
                        return false;
                    }
                } else if (!key.isBlank() && !DynamicLayout.usable(DynamicLayout.template(owner.l, view, template).stream().filter(e -> !e.editorHidden).toList())) {
                    status = "하위 카드 폴더를 선택하세요 (표시 요소 1~12개).";
                    return false;
                }
                owner.checkpoint();
                view.dynamicSource = key;
                view.dynamicTemplate = template;
                view.dynamicColumns = c;
                view.dynamicGap = g;
                view.dynamicPadding = p;
                view.dynamicLimit = l;
                view.dynamicPreviewRows = r;
                view.dynamicRefreshSeconds = seconds;
                view.dynamicClickable = clickable;
                if (sample) {
                    if (!DynamicLayout.createTemplate(owner.l, view)) {
                        status = "템플릿 생성 실패";
                        return false;
                    }
                    template = view.dynamicTemplate;
                    source = view.dynamicSource;
                } else
                    source = key;
                status = sample ? "템플릿 생성 완료 · 미리보기로 확인" : "설정 적용 완료";
                return true;
            } catch (IllegalArgumentException e) {
                status = "열 1~8 / 간격·여백 0~64 / 개수 1~100";
                return false;
            }
        }

        long sourceRequested;

        void requestSources() {
            long now = System.nanoTime();
            if (sourceRequested != 0 && now - sourceRequested < 1_000_000_000L)
                return;
            if (minecraft.player == null) {
                status = "서버에 접속해 주세요";
                return;
            }
            sourceRequested = now;
            status = "서버 API 목록 확인 중...";
            Sync.NET.sendToServer(new Sync.Packet(25, owner.name, 0, 0, new byte[0]));
        }

        void receiveSources(byte[] data) {
            if (sourceRequested == 0 || data.length > Sync.CHUNK)
                return;
            sourceRequested = 0;
            try {
                var arr = com.google.gson.JsonParser.parseString(new String(data, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonArray();
                List<String> ids = new ArrayList<>(), labels = new ArrayList<>();
                for (var value : arr) {
                    if (ids.size() >= 128)
                        break;
                    var o = value.getAsJsonObject();
                    String id = o.get("key").getAsString(), type = o.get("type").getAsString();
                    if (!dev.customgui.api.DynamicListApi.validKey(id))
                        continue;
                    ids.add(id);
                    labels.add(id + " · " + type);
                }
                if (ids.isEmpty()) {
                    status = "등록된 API 소스 없음";
                    return;
                }
                status = "API 소스 선택 후 적용";
                minecraft.setScreen(new ChoiceMenu(this, "서버 API 소스", labels, ids.indexOf(source), i -> {
                    source = ids.get(i);
                    status = "소스 선택됨 · 적용을 눌러 주세요.";
                }));
            } catch (Exception e) {
                status = "소스 목록 확인 실패";
            }
        }

        void chooseTemplate() {
            var list = DynamicLayout.templates(owner.l, view);
            if (list.isEmpty()) {
                status = "먼저 예제 카드 만들기를 눌러 주세요.";
                return;
            }
            minecraft.setScreen(new ChoiceMenu(this, "반복할 카드 폴더", list.stream().map(f -> f.name).toList(), - 1, i -> {
                template = list.get(i).id;
                status = "템플릿 선택됨 · 적용을 눌러 주세요.";
            }));
        }

        String templateName() {
            return DynamicLayout.templates(owner.l, view).stream().filter(f -> f.id.equals(template)).map(f -> f.name).findFirst().orElse("선택 안 됨");
        }

        protected void init() {
            setupUi();
            int x = px() + 8, y = py(), w = pw() - 16, half = (w - 4) / 2, third = (w - 8) / 3;
            field("API 소스 ID", source, x, y + 36, w, 120, v -> source = v);
            btn("템플릿: " + font.plainSubstrByWidth(templateName(), w - 70) + " ▾", x, y + 58, w, this::chooseTemplate);
            btn("예제 카드 만들기", x, y + 80, third, () -> {
                if (apply(true))
                    rebuildWidgets();
            });
            btn("소스 찾기", x + third + 4, y + 80, third, this::requestSources);
            btn("클릭: " + (clickable ? "ON" : "OFF"), x + 2 * (third + 4), y + 80, third, () -> {
                clickable = !clickable;
                rebuildWidgets();
            });
            field("열", cols, x, y + 114, third, 2, v -> cols = v);
            field("간격", gap, x + third + 4, y + 114, third, 2, v -> gap = v);
            field("여백", pad, x + 2 * (third + 4), y + 114, third, 2, v -> pad = v);
            field("최대 항목 수", limit, x, y + 146, third, 3, v -> limit = v);
            field("미리보기 개수", previewRows, x + third + 4, y + 146, third, 3, v -> previewRows = v);
            field("자동 갱신 (초)", autoSeconds, x + 2 * (third + 4), y + 146, third, 2, v -> autoSeconds = v);
            btn("연결 끄기", x, y + 184, third, () -> {
                source = "";
                if (apply(false))
                    rebuildWidgets();
            });
            btn("카드 / 필드 편집", x + third + 4, y + 184, third, () -> {
                if (apply(false)) {
                    owner.select(view);
                    owner.refreshEditorWidgets();
                    owner.openBindings(view, owner, null);
                }
            });
            btn("미리보기", x + 2 * (third + 4), y + 184, third, () -> {
                if (apply(false)) {
                    owner.select(view);
                    owner.refreshEditorWidgets();
                    owner.previewEditor();
                }
            });
            btn("뒤로", x, y + 222, half, this::onClose);
            btn("적용 / 저장", x + half + 4, y + 222, half, () -> {
                if (apply(false)) {
                    owner.select(view);
                    owner.refreshEditorWidgets();
                    onClose();
                }
            });
        }

        protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
            renderBackground(g);
            int x = px() + 8, y = py(), w = pw() - 16, third = (w - 8) / 3, half = (w - 4) / 2;
            panel(g, px(), y, pw(), 248);
            g.drawCenteredString(font, "동적 리스트 / API", width / 2, y + 8, 0xffe4edf5);
            g.drawString(font, "API 소스 ID  ·  비어 있으면 수동 모드", x, y + 24, 0xffb9cce0, false);
            g.drawString(font, "열", x, y + 104, 0xffb9cce0, false);
            g.drawString(font, "간격", x + third + 4, y + 104, 0xffb9cce0, false);
            g.drawString(font, "여백", x + 2 * (third + 4), y + 104, 0xffb9cce0, false);
            g.drawString(font, "최대 항목 수", x, y + 136, 0xffb9cce0, false);
            g.drawString(font, "미리보기 개수", x + third + 4, y + 136, 0xffb9cce0, false);
            g.drawString(font, "자동 갱신 (초)", x + 2 * (third + 4), y + 136, 0xffb9cce0, false);
            g.drawString(font, "F6 갱신 · 0=수동 / 5~60초 자동", x, y + 170, 0xffa1b8cb, false);
            g.drawString(font, font.plainSubstrByWidth(status, w), x, y + 207, 0xffb9d7f8, false);
            renderControls(g, mx, my, dt);
        }

        public void onClose() {
            minecraft.setScreen(parent);
        }
    }

    static class ScrollTools extends ScaledScreen {
        final Editor owner;
        Element view;
        final List<Element> selection;
        String status = "", gapText = "6", padText = "8", colsText = "3";
        boolean append = true;
        ScrollScene.Region metrics;

        ScrollTools(Editor e, Element v, List<Element> selected) {
            super(Component.literal("스크롤 관리 / 편집"));
            owner = e;
            view = v;
            selection = selected;
        }

        int pw() {
            return Math.min(386, width - 12);
        }

        int px() {
            return (width - pw()) / 2;
        }

        int py() {
            return Math.max(4, (height - 244) / 2);
        }

        void btn(String s, int x, int y, int w, Runnable action) {
            addRenderableWidget(new StudioButton(s, x, y, w, 20, action));
        }

        EditBox number(String key, String value, int x, int y, int w, java.util.function.Consumer<String> set) {
            EditBox f = new StudioField(font, x, y, w, 18, Component.literal(key));
            f.setMaxLength(3);
            f.setValue(value);
            f.setResponder(set);
            addRenderableWidget(f);
            return f;
        }

        int number(String s, int min, int max) {
            int n = Integer.parseInt(s);
            if (n < min || n > max)
                throw new IllegalArgumentException();
            return n;
        }

        boolean allowed() {
            if (ScrollAuthoring.valid(owner.l, view))
                return true;
            status = "스크롤 영역이 잠겼거나 삭제되었습니다.";
            return false;
        }

        String itemName(Element e) {
            String name = e.layerName.isBlank() ? e.type + ": " + e.value : e.layerName;
            return name + " #" + (owner.l.elements.indexOf(e) + 1);
        }

        void chooseView() {
            var list = owner.scrollTargets();
            if (list.isEmpty()) {
                status = "현재 페이지에 스크롤 영역이 없습니다.";
                return;
            }
            minecraft.setScreen(new ChoiceMenu(this, "스크롤 컨테이너 선택", list.stream().map(owner::scrollName).toList(), list.indexOf(view),
                i -> {
                view = list.get(i);
                status = "";
            }));
        }

        void attach(Collection<Element> items) {
            if (!allowed())
                return;
            try {
                int n = ScrollAuthoring.attach(owner.l, view, items, append, number(gapText, 0, 128), number(padText, 0,
                    128), owner::checkpoint);
                status = n > 0 ? n + "개 추가 완료" : "추가할 레이어 없음 / 배치 범위 초과";
                metrics = ScrollAuthoring.region(owner.l, view);
            } catch (IllegalArgumentException ex) {
                status = "간격/여백은 0~128로 입력하세요.";
            }
        }

        void chooseExisting() {
            if (!allowed())
                return;
            var list = ScrollAuthoring.candidates(owner.l, view, owner.l.elements);
            if (list.isEmpty()) {
                status = "먼저 일반 텍스트 / 이미지 / 슬롯 등을 추가하세요.";
                return;
            }
            minecraft.setScreen(new ChoiceMenu(this, "추가할 레이어 (현재 페이지)", list.stream().map(this::itemName).toList(), - 1,
                i -> attach(List.of(list.get(i)))));
        }

        void chooseRemove() {
            if (!allowed())
                return;
            var list = ScrollAuthoring.children(owner.l, view).stream().filter(e -> !e.locked).toList();
            if (list.isEmpty()) {
                status = "꺼낼 수 있는 레이어가 없습니다.";
                return;
            }
            minecraft.setScreen(new ChoiceMenu(this, "그룹에서 빼기 (삭제 아님)", list.stream().map(this::itemName).toList(), - 1,
                i -> {
                status = ScrollAuthoring.detach(owner.l, view, list.get(i), owner::checkpoint) ? "그룹 밖으로 이동 완료 (좌표 유지)" : "꺼내기 실패";
            }));
        }

        void arrange(String mode) {
            if (!allowed())
                return;
            try {
                int n = ScrollAuthoring.arrange(owner.l, view, mode, number(gapText, 0, 128), number(padText, 0, 128), number(colsText,
                    1, 12), owner::checkpoint);
                status = n > 0 ? n + "개 배치 단위 정렬 완료" : "내용 없음 / 잠긴 레이어 / 범위 초과";
                metrics = ScrollAuthoring.region(owner.l, view);
            } catch (IllegalArgumentException ex) {
                status = "간격/여백 0~128, 열 1~12로 입력하세요.";
            }
        }

        void sample() {
            if (!allowed())
                return;
            int n = ScrollAuthoring.sample(owner.l, view, owner::checkpoint);
            status = n > 0 ? "예제 " + n + "줄 생성 완료 · 미리보기로 테스트" : "빈 영역 필요 / 최소 W110 H35 / 요소 한도 확인";
            metrics = ScrollAuthoring.region(owner.l, view);
        }

        void resetExtent() {
            if (!allowed())
                return;
            owner.checkpoint();
            view.scrollContentW = view.scrollContentH = 0;
            status = "내용 크기 자동 계산으로 복원";
            metrics = ScrollAuthoring.region(owner.l, view);
        }

        void returnToEditor() {
            if (owner.l.elements.contains(view)) {
                owner.select(view);
                owner.layerOffset = 0;
            }
            owner.refreshEditorWidgets();
            owner.status = status;
        }

        protected void init() {
            setupUi();
            metrics = ScrollAuthoring.region(owner.l, view);
            int x = px() + 8, y = py(), w = pw() - 16, h = (w - 4) / 2, third = (w - 8) / 3;
            btn("대상: " + font.plainSubstrByWidth(owner.scrollName(view), Math.max(10, w - 216)) + " ▾", x, y + 20, w - 174,
                this::chooseView);
            btn("표면 디자인", x + w - 170, y + 20, 80, () -> owner.openSurface(view, this));
            btn("동적 리스트", x + w - 86, y + 20, 86, () -> owner.openDynamic(view, this));
            btn("기존 레이어 추가", x, y + 80, h, this::chooseExisting);
            btn("선택 레이어 넣기", x + h + 4, y + 80, h, () -> {
                attach(selection);
                rebuildWidgets();
            });
            btn("내용 꺼내기", x, y + 102, h, this::chooseRemove);
            btn(append ? "추가: 끝에 배치" : "추가: 위치 유지", x + h + 4, y + 102, h, () -> {
                append = !append;
                rebuildWidgets();
            });
            number("간격", gapText, x, y + 136, third, v -> gapText = v);
            number("여백", padText, x + third + 4, y + 136, third, v -> padText = v);
            number("그리드 열", colsText, x + 2 * (third + 4), y + 136, third, v -> colsText = v);
            btn("세로 정렬", x, y + 158, third, () -> arrange("vertical"));
            btn("가로 정렬", x + third + 4, y + 158, third, () -> arrange("horizontal"));
            btn("그리드 정렬", x + 2 * (third + 4), y + 158, third, () -> arrange("grid"));
            btn("예제 목록 만들기", x, y + 180, h, this::sample);
            btn("내용 크기 자동", x + h + 4, y + 180, h, this::resetExtent);
            btn("편집기로 돌아가기", x, y + 218, h, this::onClose);
            btn("미리보기 / 휠 테스트", x + h + 4, y + 218, h, () -> {
                returnToEditor();
                owner.previewEditor();
            });
        }

        protected void renderUi(GuiGraphics g, int mx, int my, float dt) {
            renderBackground(g);
            int x = px() + 8, y = py(), w = pw() - 16, third = (w - 8) / 3;
            panel(g, px(), y, pw(), 244);
            g.drawCenteredString(font, "스크롤 관리 / 자동 배치", width / 2, y + 7, 0xffe1e9f3);
            var r = metrics;
            int count = r.block.children.size();
            g.drawString(font, "표시 영역 " + view.w + " × " + view.h + "   ·   콘텐츠 " + count + "개", x, y + 44, 0xffb9d7f8,
                false);
            g.drawString(font, font.plainSubstrByWidth("내용 " + Math.max(r.clip.w(), Math.max(view.scrollContentW, r.block.autoWidth)) + " × " + Math.max(r.clip.h(),
                Math.max(view.scrollContentH, r.block.autoHeight)) + "   ·   이동 X " + r.maxX + " / Y " + r.maxY, w), x,
                y + 55, 0xffd8dfe8, false);
            boolean tooWide = !ScrollScene.xEnabled(view) && r.block.autoWidth > r.clip.w(), tooTall = !ScrollScene.yEnabled(view) && r.block.autoHeight > r.clip.h();
            String hint = count == 0 ? "비어 있음: 기존 레이어를 넣거나 예제를 생성하세요." : tooWide || tooTall ? "다른 방향으로 넘친 내용: 방향 또는 크기를 조절하세요." : r.maxX == 0 && r.maxY == 0 ? "내용이 영역 안에 들어갑니다. 자동 바는 숨겨집니다." : "이동 가능 · " + ScrollAuthoring.direction(view) + " / 바 " + ScrollAuthoring.bars(view) + " · 휠과 드래그";
            g.drawString(font, font.plainSubstrByWidth(hint, w), x, y + 66, count == 0 || tooWide || tooTall ? 0xffffd296 : 0xff8ee5be,
                false);
            g.drawString(font, "간격", x, y + 125, 0xffb4bdc9, false);
            g.drawString(font, "여백", x + third + 4, y + 125, 0xffb4bdc9, false);
            g.drawString(font, "그리드 열", x + 2 * (third + 4), y + 125, 0xffb4bdc9, false);
            String msg = status.isBlank() ? "배치는 모든 내용에 적용됩니다 (일반 하위 폴더는 한 묶음)." : status;
            g.drawString(font, font.plainSubstrByWidth(msg, w), x, y + 203, 0xff9fcce8, false);
            renderControls(g, mx, my, dt);
        }

        public void onClose() {
            returnToEditor();
            minecraft.setScreen(owner);
        }
    }

    static class Properties extends ScaledScreen {
        final Editor owner;
        final Element a;
        final Element draft;
        boolean shownShop;
        int tab;
        String status = "";
        final Map<String, EditBox> fields = new LinkedHashMap<>();

        Properties(Editor e, Element a) {
            super(Component.literal("요소 설정"));
            owner = e;
            this.a = a;
            draft = G.fromJson(G.toJson(a), Element.class);
            if (!stateButton(draft) && mediaButton(draft) && draft.normalImage.isBlank())
                draft.normalImage = draft.playingImage.isBlank() ? draft.pausedImage : draft.playingImage;
            if (draft.tradePage < - 1)
                draft.savedTradePage = draft.tradePage;
        }

        int pw() {
            return Math.min(310, width - 16);
        }

        int px() {
            return (width - pw()) / 2;
        }

        int py() {
            return Math.max(4, (height - 254) / 2);
        }

        int fw() {
            return pw() - 24;
        }

        void btn(String t, int x, int y, int w, Runnable r) {
            addRenderableWidget(new StudioButton(t, x, y, w, 20, r));
        }

        void field(String key, String v, int x, int y, int w) {
            EditBox f = new StudioField(font, x, y, w, 18, Component.literal(key));
            f.setMaxLength(512);
            f.setValue(v);
            fields.put(key, f);
            addRenderableWidget(f);
        }

        String val(String k) {
            return fields.get(k).getValue();
        }

        int num(String k, int lo, int hi) {
            int n = Integer.parseInt(val(k));
            if (n < lo || n > hi)
                throw new IllegalArgumentException(k);
            return n;
        }

        boolean collect() {
            try {
                if (tab == 0) {
                    draft.layerName = val("이름");
                    draft.page = ScrollScene.isScroll(a) ? a.page : num("페이지", 0, owner.l.pages);
                    draft.x = num("X", - 100000, 100000);
                    draft.y = num("Y", - 100000, 100000);
                    draft.w = num("W", 1, 4096);
                    draft.h = num("H", 1, 4096);
                    draft.rotation = ScrollScene.isScroll(a) ? 0 : num("각도", - 180, 180);
                } else if (tab == 20) {
                    if (a.type.equals("inventory")) {
                        draft.inventoryColumns = num("열 개수", 1, 9);
                        draft.inventoryGap = num("간격", 0, 12);
                        draft.inventoryIndex = num("슬롯 번호", 0, 40);
                    } else {
                        draft.modelScale = num("모델 크기 %", 25, 200);
                        draft.modelYaw = num("가로 시선", -180, 180);
                        draft.modelPitch = num("세로 시선", -90, 90);
                    }
                } else if (tab == 21) {
                    if ("player_model".equals(a.type)) {
                        draft.modelOffsetX = num("가로 위치 %", -100, 100);
                        draft.modelOffsetY = num("세로 위치 %", -100, 100);
                        draft.modelSensitivity = num("추적 감도 %", 0, 200);
                    }
                } else if (tab == 19) {
                    draft.itemSize = num("아이콘 크기", 1, 128);
                } else if (tab == 18) {
                    draft.scrollContentW = num("내용 W (0:자동)", 0, ScrollScene.LIMIT);
                    draft.scrollContentH = num("내용 H (0:자동)", 0, ScrollScene.LIMIT);
                    draft.scrollSpeed = num("휠 속도", 1, 512);
                    draft.scrollThickness = num("바 두께", 3, 20);
                } else if (tab == 1) {
                    draft.value = val("값");
                    if (a.type.equals("button")) {
                        for (String f : List.of(draft.normalImage, draft.hoverImage, draft.pressedImage))
                            if (!f.isBlank() && !f.endsWith(".png"))
                                throw new IllegalArgumentException("PNG");
                    }
                } else if (tab == 2 || tab == 17) {
                    if (fields.containsKey("명령어"))
                        draft.command = val("명령어");
                } else if (tab == 14) {
                    draft.textScale = num("크기 %", 10, 800);
                    draft.textScaleX = num("가로 %", 10, 400);
                    draft.textOpacity = num("불투명도 %", 0, 100);
                    draft.textColor = val("색상 HEX");
                    if (!draft.textColor.matches("[0-9a-fA-F]{6}"))
                        throw new IllegalArgumentException("색상 HEX");
                } else if (tab == 15) {
                    draft.textSpacing = num("자간", - 2, 16);
                    draft.textLineGap = num("행간", - 8, 32);
                    draft.textRotation = num("회전", - 180, 180);
                    draft.textPadding = num("여백", 0, 128);
                } else if (tab == 16) {
                    draft.textOutline = num("외곽선 두께", 0, 3);
                    draft.textOutlineColor = val("외곽선 HEX");
                    draft.textShadowColor = val("그림자 HEX");
                    if (!draft.textOutlineColor.matches("[0-9a-fA-F]{6}") || !draft.textShadowColor.matches("[0-9a-fA-F]{6}"))
                        throw new IllegalArgumentException("HEX");
                    draft.textFont = val("폰트 ID");
                    if (!draft.textFont.equals("default") && ResourceLocation.tryParse(draft.textFont) == null)
                        throw new IllegalArgumentException("폰트 ID");
                } else if (tab == 9) {
                    draft.sliderStep = num("조절 단위", 1, 100);
                } else if (tab == 8) {
                    if (fields.containsKey("이동 초"))
                        draft.mediaAmount = num("이동 초", 0, 86400);
                    if (fields.containsKey("볼륨 %"))
                        draft.mediaAmount = num("볼륨 %", 0, 100);
                    for (String f : List.of(draft.playingImage, draft.pausedImage))
                        if (!f.isBlank()) {
                            if (!f.endsWith(".png"))
                                throw new IllegalArgumentException("PNG");
                        }
                } else if (tab == 13) {
                    draft.watchRequired = num("필수 시청률", 1, 100);
                    draft.eventDelay = num("대기 초", 0, 3600);
                    draft.eventCommand = val("플레이어 명령어 (; 구분)");
                } else if (tab == 7 || tab == 12) {} else if (tab == 6) {
                    draft.mediaSpeed = num("재생 속도 %", 25, 200);
                    if (draft.value.endsWith(".mp4"))
                        draft.mediaVolume = num("음량 %", 0, 100);
                } else if (tab == 5) {
                    draft.stockX = num("재고 X", - 4096, 4096);
                    draft.stockY = num("재고 Y", - 4096, 4096);
                    draft.stockScale = num("글자 크기 %", 50, 200);
                    draft.stockColor = val("색상 HEX");
                    if (!draft.stockColor.matches("[0-9a-fA-F]{6}"))
                        throw new IllegalArgumentException("색상 HEX");
                    draft.stockUnlimited = val("무제한 문구");
                } else if (tab == 4) {} else if (tab == 3) {
                    draft.buyPrice = Long.parseLong(val("구매가"));
                    draft.sellPrice = Long.parseLong(val("판매가"));
                    if (draft.buyPrice < 0 || draft.sellPrice < 0 || draft.buyPrice > 1000000000L || draft.sellPrice > 1000000000L)
                        throw new IllegalArgumentException("가격");
                    draft.quantity = num("묶음", 1, 64);
                    draft.itemSize = num("크기", 1, 128);
                    draft.maxUnits = num("최대", 1, 4096);
                    draft.personalLimit = num("개인", 0, Integer.MAX_VALUE);
                    draft.globalLimit = num("서버", 0, Integer.MAX_VALUE);
                }
                status = "";
                return true;
            } catch (Exception ex) {
                status = "입력값 확인: " + ex.getMessage();
                return false;
            }
        }

        record ImageRow(String label, String file, int x, int y, int w) {}

        final List<ImageRow> imageRows = new ArrayList<>();

        int index(int[] values, int v) {
            for (int i = 0; i < values.length; i++)
                if (values[i] == v)
                    return i;
            return - 1;
        }

        void choice(String title, int x, int y, int w, List<String> labels, int selected, java.util.function.IntConsumer setter) {
            btn(title + " ▼", x, y, w, () -> {
                if (collect())
                    minecraft.setScreen(new ChoiceMenu(this, title, labels, selected, setter));
            });
        }

        void imageRow(String label, String file, int x, int y, int w, java.util.function.Consumer<String> setter) {
            imageRows.add(new ImageRow(label, file, x, y, w));
            btn("선택", x + w - 82, y + 5, 52, () -> {
                if (collect())
                    minecraft.setScreen(new Picker(owner, this, setter));
            });
            btn("X", x + w - 26, y + 5, 26, () -> toggle(() -> setter.accept("")));
        }

        void openItemPicker() {
            if (!collect() || !a.type.equals("slot"))
                return;
            minecraft.setScreen(new ItemPicker(this, "요소 아이템 선택", draft.value, ItemPicker::slotItem, () -> minecraft.player != null && minecraft.player.hasPermissions(2)
                && owner.l.elements.contains(a), true, v -> {
                draft.value = v.id();
                draft.nbt = v.nbt();
            }));
        }

        void switchTab(int n) {
            if (collect()) {
                tab = n;
                rebuildWidgets();
            }
        }

        void toggle(Runnable r) {
            if (collect()) {
                r.run();
                rebuildWidgets();
            }
        }

        @Override
        public void tick() {
            super.tick();
            if (shownShop != owner.shopEnabled()) {
                if (shownShop && (tab == 3 || tab == 4 || tab == 5 || tab == 23))
                    tab = 0;
                else
                    collect();
                rebuildWidgets();
            }
        }

        protected void init() {
            setupUi();
            shownShop = owner.shopEnabled();
            fields.clear();
            imageRows.clear();
            int x = px() + 12, y = py(), w = fw(), half = (w - 6) / 2;
            boolean txt = a.type.equals("text"), button = a.type.equals("button"), image = a.type.equals("image"), animated = image && (draft.value.endsWith(".mp4")
                || draft.value.endsWith(".gif"));
            int[] ids = PlayerElements.is(a) ? new int[] {0, 20, 21} : QuestSlots.is(a) ? new int[] {
                0, 19
            } : ScrollScene.isScroll(a) ? new int[] {
                0, 18
            } : txt ? new int[] {
                0, 1, 14, 2
            } : button ? new int[] {
                0, 1, 14, 2, 8
            } : image ? (animated ? new int[] {
                0, 1, 6
            } : new int[] {
                0, 1
            }) : a.type.equals("slider") ? new int[] {
                0, 9
            } : owner.shopEnabled() ? (owner.tradeRoot == null ? new int[] {
                0, 1, 3, 4, 5
            } : new int[] {
                0, 1, 4
            }) : new int[] {
                0, 1
            };
            String[] names = PlayerElements.is(a) ? new String[] {"기본", "플레이어", "동작"} : QuestSlots.is(a) ? new String[] {
                "기본", "퀘스트"
            } : ScrollScene.isScroll(a) ? new String[] {
                "기본", "스크롤"
            } : txt ? new String[] {
                "기본", "내용", "글자", "연동"
            } : button ? new String[] {
                "기본", "디자인", "글자", "동작", "미디어"
            } : image ? (animated ? new String[] {
                "기본", "이미지", "미디어"
            } : new String[] {
                "기본", "이미지"
            }) : a.type.equals("slider") ? new String[] {
                "기본", "슬라이더"
            } : owner.shopEnabled() ? (owner.tradeRoot == null ? new String[] {
                "기본", "디자인", "거래", "거래창", "재고"
            } : new String[] {
                "기본", "디자인", "아이콘"
            }) : new String[] {
                "기본", "디자인"
            };
            if (owner.tradeRoot == null && ElementMotion.supports(a.type)) {
                ids = java.util.Arrays.copyOf(ids, ids.length + 1);
                names = java.util.Arrays.copyOf(names, names.length + 1);
                ids[ids.length - 1] = 22;
                names[names.length - 1] = "연출";
            }
            if(button && owner.shopEnabled() && owner.tradeRoot==null){
                ids=java.util.Arrays.copyOf(ids,ids.length+1);names=java.util.Arrays.copyOf(names,names.length+1);
                ids[ids.length-1]=23;names[names.length-1]="거래";
            }
            if ((tab == 3 || tab == 4 || tab == 5 || tab == 23) && !owner.shopEnabled())
                tab = 0;
            for (int i = 0; i < ids.length; i++) {
                int k = ids[i];
                btn((tab == k ? "• " : "") + names[i], x + i * w / ids.length, y + 24, w / ids.length - 2, () -> switchTab(k));
            }
            int t = y + 60;
            if (tab == 0) {
                field("이름", draft.layerName, x, t, w);
                if (!ScrollScene.isScroll(a))
                    field("페이지", "" + draft.page, x, t + 32, w);
                else {
                    btn("스크롤 관리 / 편집", x, t + 24, half, () -> {
                        if (collect()) {
                            commit();
                            owner.openScrollAt(a);
                        }
                    });
                    btn("표면 디자인", x + half + 6, t + 24, half, () -> {
                        if (collect()) {
                            commit();
                            owner.openSurface(a, owner);
                        }
                    });
                }
                field("X", "" + draft.x, x, t + 64, half);
                field("Y", "" + draft.y, x + half + 6, t + 64, half);
                field("W", "" + draft.w, x, t + 96, half);
                field("H", "" + draft.h, x + half + 6, t + 96, half);
                if (!ScrollScene.isScroll(a))
                    field("각도", "" + draft.rotation, x, t + 128, half);
                btn("잠금: " + (draft.locked ? "ON" : "OFF"), x + half + 6, t + 138, half, () -> toggle(() -> draft.locked = !draft.locked));
            } else if (tab == 23) {
                if(shopTemplate(owner.l,a)){
                    btn("현재 스크롤 상품 자동 연결",x,t,w,()->{ status="API > 상점 상품 관리에서 상품별 거래 방식을 설정하세요."; });
                    btn("툴팁 문구",x,t+25,w,()->openQuickSettings(false));
                    status="반복 카드: 각 행의 API 상품 설정을 사용합니다.";
                }else{
                btn("상품 연결: " + buttonProductLabel(), x,t,w,this::chooseQuickProduct);
                choice("클릭: "+(draft.directTrade?QuickTrade.label(true,draft.quickMode):"일반 버튼"),x,t+25,w,
                    List.of("일반 버튼","좌클릭 즉시 구매","좌클릭 즉시 판매","좌클릭 구매 / 우클릭 판매"),
                    QuickTrade.index(draft.directTrade,draft.quickMode),this::setQuickMode);
                btn("상품 연결 해제",x,t+50,w,() -> toggle(() -> {draft.quickTarget="";draft.quickCatalogId="";draft.directTrade=false;}));
                btn("툴팁 문구 (Shift 수량은 상품 설정)",x,t+75,w,()->openQuickSettings(false));
                Element target=quickTarget(owner.l,draft);
                var product=ShopCatalog.find(owner.l.shopProducts,draft.quickCatalogId);
                status=product!=null?product.quantity()+"개 · "+QuickTrade.hint(product.buys(),product.sells(),draft.quickMode):
                    target==null?"API 상품 또는 슬롯을 연결하세요.":target.quantity+"개 · "+QuickTrade.hint(target.buy,target.sell,draft.quickMode);
                }
            } else if (tab == 20) {
                if (a.type.equals("inventory")) {
                    int mode = PlayerInventoryLayout.MODES.indexOf(PlayerInventoryLayout.mode(draft.inventoryMode));
                    choice("표시 범위: " + PlayerInventoryLayout.LABELS.get(mode), x, t, w,
                        PlayerInventoryLayout.LABELS, mode, i -> draft.inventoryMode = PlayerInventoryLayout.MODES.get(i));
                    field("열 개수", "" + draft.inventoryColumns, x, t + 34, half);
                    field("간격", "" + draft.inventoryGap, x + half + 6, t + 34, half);
                    field("슬롯 번호", "" + draft.inventoryIndex, x, t + 66, half);
                    btn("수량: " + (draft.inventoryCount ? "ON" : "OFF"), x + half + 6, t + 64, half,
                        () -> toggle(() -> draft.inventoryCount = !draft.inventoryCount));
                    btn("툴팁: " + (draft.inventoryTooltip ? "ON" : "OFF"), x, t + 92, half,
                        () -> toggle(() -> draft.inventoryTooltip = !draft.inventoryTooltip));
                    btn("투명: " + (draft.transparent ? "ON" : "OFF"), x + half + 6, t + 92, half,
                        () -> toggle(() -> draft.transparent = !draft.transparent));
                } else {
                    btn("마우스 시선 추적: " + (draft.modelFollowMouse ? "ON" : "OFF"), x, t, w,
                        () -> toggle(() -> draft.modelFollowMouse = !draft.modelFollowMouse));
                    field("모델 크기 %", "" + draft.modelScale, x, t + 34, w);
                    field("가로 시선", "" + draft.modelYaw, x, t + 66, half);
                    field("세로 시선", "" + draft.modelPitch, x + half + 6, t + 66, half);
                    btn("투명 배경: " + (draft.transparent ? "ON" : "OFF"), x, t + 92, w,
                        () -> toggle(() -> draft.transparent = !draft.transparent));
                }
                btn("표면 디자인", x, t + 121, w, () -> {
                    if (collect()) {
                        commit();
                        owner.openSurface(a, owner);
                    }
                });
            } else if (tab == 22) {
                btn("애니메이션 / 표시 조건 설정", x, t, w, () -> {
                    if (collect()) {
                        commit();
                        minecraft.setScreen(new MotionPanel(owner, a));
                    }
                });
            } else if (tab == 21) {
                if ("inventory".equals(a.type)) {
                    btn("핫바 클릭 선택: " + (draft.inventoryHotbarClick ? "ON" : "OFF"), x, t, w,
                        () -> toggle(() -> draft.inventoryHotbarClick = !draft.inventoryHotbarClick));
                    btn("선택 슬롯 강조: " + (draft.inventorySelectedOutline ? "ON" : "OFF"), x, t + 25, w,
                        () -> toggle(() -> draft.inventorySelectedOutline = !draft.inventorySelectedOutline));
                    btn("툴팁: " + (draft.inventoryCompactTip ? "스튜디오" : "기존 방식"), x, t + 50, w,
                        () -> toggle(() -> draft.inventoryCompactTip = !draft.inventoryCompactTip));
                } else {
                    btn("추적 범위: " + (draft.modelFollowInside ? "모델 내부" : "전체 GUI"), x, t, w,
                        () -> toggle(() -> draft.modelFollowInside = !draft.modelFollowInside));
                    field("가로 위치 %", "" + draft.modelOffsetX, x, t + 34, half);
                    field("세로 위치 %", "" + draft.modelOffsetY, x + half + 6, t + 34, half);
                    field("추적 감도 %", "" + draft.modelSensitivity, x, t + 68, w);
                    btn("위치 / 감도 초기화", x, t + 100, w, () -> toggle(() -> {
                        draft.modelOffsetX = 0;
                        draft.modelOffsetY = 0;
                        draft.modelSensitivity = 100;
                    }));
                }
            } else if (tab == 19) {
                if (AddonClient.state().contains(QuestCatalog.SOURCE))
                    btn("퀘스트 설정 / 연결", x, t, w, () -> {
                        if (collect()) {
                            commit();
                            AddonTools.editQuestSlot(owner, a);
                        }
                    });
                field("아이콘 크기", "" + draft.itemSize, x, t + 45, w);
                btn("표면 디자인", x, t + 76, w, () -> {
                    if (collect()) {
                        commit();
                        owner.openSurface(a, owner);
                    }
                });
                btn("투명 배경: " + (draft.transparent ? "ON" : "OFF"), x, t + 103, w, () -> toggle(() -> draft.transparent = !draft.transparent));
            } else if (tab == 18) {
                choice("방향: " + ScrollAuthoring.direction(draft), x, t, w, List.of("세로", "가로", "양방향"), List.of("vertical",
                    "horizontal", "both").indexOf(draft.scrollDirection), i -> draft.scrollDirection = List.of("vertical",
                    "horizontal", "both").get(i));
                field("내용 W (0:자동)", "" + draft.scrollContentW, x, t + 34, half);
                field("내용 H (0:자동)", "" + draft.scrollContentH, x + half + 6, t + 34, half);
                field("휠 속도", "" + draft.scrollSpeed, x, t + 66, half);
                field("바 두께", "" + draft.scrollThickness, x + half + 6, t + 66, half);
                choice("바 표시: " + ScrollAuthoring.bars(draft), x, t + 90, w, List.of("자동", "항상", "숨김"), List.of("auto",
                    "always", "hidden").indexOf(draft.scrollBars), i -> draft.scrollBars = List.of("auto", "always", "hidden").get(i));
                int third = (w - 8) / 3;
                btn("투명: " + (draft.transparent ? "ON" : "OFF"), x, t + 116, third, () -> toggle(() -> draft.transparent = !draft.transparent));
                btn("내용 자동", x + third + 4, t + 116, third, () -> {
                    fields.get("내용 W (0:자동)").setValue("0");
                    fields.get("내용 H (0:자동)").setValue("0");
                });
                btn("배경 호버: " + (draft.scrollBackgroundHover ? "ON" : "OFF"), x + 2 * (third + 4), t + 116, third,
                    () -> toggle(() -> draft.scrollBackgroundHover = !draft.scrollBackgroundHover));
            } else if (tab == 1) {
                field("값", draft.value, x, t, w);
                if (a.type.equals("slot"))
                    btn("아이템 선택", x, t + 30, w, this::openItemPicker);
                if (a.type.equals("button")) {
                    imageRow("기본 PNG", draft.normalImage, x, t + 28, w, v -> draft.normalImage = v);
                    imageRow("호버 PNG", draft.hoverImage, x, t + 58, w, v -> draft.hoverImage = v);
                    imageRow("클릭 PNG", draft.pressedImage, x, t + 88, w, v -> draft.pressedImage = v);
                }
                if (!txt) {
                    btn("투명 배경: " + (draft.transparent ? "ON" : "OFF"), x, t + 120, SurfaceStyle.eligible(a) ? half : w,
                        () -> toggle(() -> draft.transparent = !draft.transparent));
                    if (SurfaceStyle.eligible(a))
                        btn("표면 디자인", x + half + 6, t + 120, half, () -> {
                            if (collect()) {
                                commit();
                                owner.openSurface(a, owner);
                            }
                        });
                }
            } else if (tab == 2) {
                if (txt) {
                    btn("영상 정보 대상: " + targetLabel(), x, t, w, this::selectTargets);
                    if (!draft.command.isBlank() || draft.targetPage != 0)
                        btn("기존 동작 설정", x, t + 28, w, () -> switchTab(17));
                } else {
                    field("명령어", draft.command, x, t, w);
                    var pages = new ArrayList<String>(List.of("다음", "이전", "없음"));
                    for (int i = 1; i <= owner.l.pages; i++)
                        pages.add("페이지 " + i);
                    choice("이동: " + draft.targetPage, x, t + 32, w, pages, draft.targetPage + 2, i -> draft.targetPage = i - 2);
                }
            } else if (tab == 17) {
                field("명령어", draft.command, x, t, w);
                var pages = new ArrayList<String>(List.of("다음", "이전", "없음"));
                for (int i = 1; i <= owner.l.pages; i++)
                    pages.add("페이지 " + i);
                choice("이동: " + draft.targetPage, x, t + 32, w, pages, draft.targetPage + 2, i -> draft.targetPage = i - 2);
            } else if (tab == 14) {
                field("크기 %", "" + draft.textScale, x, t, half);
                field("가로 %", "" + draft.textScaleX, x + half + 6, t, half);
                field("색상 HEX", draft.textColor, x, t + 32, half);
                field("불투명도 %", "" + draft.textOpacity, x + half + 6, t + 32, half);
                btn("굵게 " + draft.textBold, x, t + 55, half, () -> toggle(() -> draft.textBold = !draft.textBold));
                btn("기울임 " + draft.textItalic, x + half + 6, t + 55, half, () -> toggle(() -> draft.textItalic = !draft.textItalic));
                btn("밑줄 " + draft.textUnderline, x, t + 78, half, () -> toggle(() -> draft.textUnderline = !draft.textUnderline));
                btn("취소선 " + draft.textStrike, x + half + 6, t + 78, half, () -> toggle(() -> draft.textStrike = !draft.textStrike));
                btn("정렬 / 간격", x, t + 104, half, () -> switchTab(15));
                btn("폰트 / 효과", x + half + 6, t + 104, half, () -> switchTab(16));
            } else if (tab == 15) {
                field("자간", "" + draft.textSpacing, x, t, half);
                field("행간", "" + draft.textLineGap, x + half + 6, t, half);
                field("회전", "" + draft.textRotation, x, t + 32, half);
                field("여백", "" + draft.textPadding, x + half + 6, t + 32, half);
                choice("가로: " + draft.textAlign, x, t + 54, half, List.of("기본", "왼쪽", "중앙", "오른쪽"), List.of("auto", "left",
                    "center", "right").indexOf(draft.textAlign), i -> draft.textAlign = List.of("auto", "left", "center",
                    "right").get(i));
                choice("세로: " + draft.textVertical, x + half + 6, t + 54, half, List.of("기본", "상단", "중앙", "하단"), List.of("auto",
                    "top", "center", "bottom").indexOf(draft.textVertical), i -> draft.textVertical = List.of("auto", "top",
                    "center", "bottom").get(i));
                btn("줄바꿈 " + draft.textWrap, x, t + 78, half, () -> toggle(() -> draft.textWrap = !draft.textWrap));
                if (txt)
                    btn("드래그 글자 확대 " + draft.textResize, x + half + 6, t + 78, half, () -> toggle(() -> draft.textResize = !draft.textResize));
                btn("글자 설정", x, t + 104, w, () -> switchTab(14));
            } else if (tab == 16) {
                field("폰트 ID", draft.textFont, x, t, w);
                field("외곽선 HEX", draft.textOutlineColor, x, t + 32, half);
                field("외곽선 두께", "" + draft.textOutline, x + half + 6, t + 32, half);
                field("그림자 HEX", draft.textShadowColor, x, t + 64, half);
                btn("그림자 " + draft.textShadow, x + half + 6, t + 64, half, () -> toggle(() -> draft.textShadow = !draft.textShadow));
                choice("효과: " + draft.textEffect, x, t + 88, w, List.of("없음", "그라데이션", "발광"), List.of("none", "gradient",
                    "glow").indexOf(draft.textEffect), i -> draft.textEffect = List.of("none", "gradient", "glow").get(i));
                btn("글자 설정", x, t + 112, w, () -> switchTab(14));
            } else if (tab == 8) {
                choice("기능: " + actionLabel(draft.mediaAction), x, t, w, MEDIA_ACTIONS.stream().map(Studio::actionLabel).toList(),
                    MEDIA_ACTIONS.indexOf(draft.mediaAction), i -> draft.mediaAction = MEDIA_ACTIONS.get(i));
                var videos = choices();
                var labels = new ArrayList<String>();
                labels.add("현재 페이지 전체");
                int selected = 0;
                for (Element e : videos) {
                    labels.add((e.layerName.isBlank() ? e.value : e.layerName) + " #" + (owner.l.elements.indexOf(e) + 1));
                    if (e.mediaId.equals(draft.mediaTarget))
                        selected = labels.size() - 1;
                }
                btn("대상: " + targetLabel() + " ▼", x, t + 23, w, this::selectTargets);
                if (stateButton(draft)) {
                    btn("상태별 호버", x, t + 110, half, () -> switchTab(11));
                    imageRow(draft.mediaAction.equals("toggle") ? "재생 중 PNG" : "일반 PNG", draft.playingImage, x, t + 47,
                        w, v -> draft.playingImage = v);
                    imageRow(draft.mediaAction.equals("toggle") ? "정지 중 PNG" : "음소거 PNG", draft.pausedImage, x, t + 80,
                        w, v -> draft.pausedImage = v);
                } else {
                    imageRow("기본 PNG", draft.normalImage, x, t + 47, w, v -> {
                        draft.normalImage = v;
                        draft.playingImage = "";
                        draft.pausedImage = "";
                    });
                    imageRow("호버 PNG", draft.hoverImage, x, t + 80, w, v -> draft.hoverImage = v);
                }
                if (draft.mediaAction.startsWith("seek_"))
                    field("이동 초", "" + draft.mediaAmount, x, t + 126, half);
                if (draft.mediaAction.startsWith("volume_"))
                    field("볼륨 %", "" + draft.mediaAmount, x, t + 126, half);
                btn("클릭 소리: " + (draft.mediaClickSound ? "ON" : "OFF"), x + half + 6, t + 118, half, () -> toggle(() -> draft.mediaClickSound = !draft.mediaClickSound));
            } else if (tab == 9) {
                var videos = choices();
                var labels = new ArrayList<String>();
                labels.add("현재 페이지 전체");
                int sel = 0;
                for (Element e : videos) {
                    labels.add(e.layerName.isBlank() ? e.value : e.layerName);
                    if (e.mediaId.equals(draft.mediaTarget))
                        sel = labels.size() - 1;
                }
                btn("대상: " + targetLabel() + " ▼", x, t, w, this::selectTargets);
                btn("방향: " + (draft.sliderVertical ? "세로" : "가로"), x, t + 24, half, () -> toggle(() -> draft.sliderVertical = !draft.sliderVertical));
                btn("반전: " + draft.sliderReverse, x + half + 6, t + 24, half, () -> toggle(() -> draft.sliderReverse = !draft.sliderReverse));
                field("조절 단위", "" + draft.sliderStep, x, t + 64, half);
                btn("숫자: " + draft.sliderNumber, x + half + 6, t + 64, half, () -> toggle(() -> draft.sliderNumber = !draft.sliderNumber));
                choice("유형: " + ("seek".equals(draft.sliderType) ? "영상 재생 위치" : "progress".equals(draft.sliderType) ? "영상 진행률" : "영상 볼륨"),
                    x, t + 87, w, List.of("영상 볼륨", "영상 재생 위치", "영상 진행률 (읽기 전용)"), List.of("volume", "seek", "progress").indexOf(draft.sliderType),
                    i -> draft.sliderType = List.of("volume", "seek", "progress").get(i));
                btn("이미지 설정", x, t + 110, w, () -> switchTab(10));
            } else if (tab == 11) {
                imageRow("재생 / 일반 호버", draft.playingHover, x, t, w, v -> draft.playingHover = v);
                imageRow("정지 / 음소거 호버", draft.pausedHover, x, t + 33, w, v -> draft.pausedHover = v);
                btn("미디어 설정", x, t + 70, w, () -> switchTab(8));
            } else if (tab == 10) {
                imageRow("배경 PNG", draft.normalImage, x, t, w, v -> draft.normalImage = v);
                imageRow("채움 PNG", draft.sliderFill, x, t + 33, w, v -> draft.sliderFill = v);
                imageRow("손잡이 PNG", draft.sliderKnob, x, t + 66, w, v -> draft.sliderKnob = v);
                btn("슬라이더 설정", x, t + 100, w, () -> switchTab(9));
            } else if (tab == 13) {
                choice("시청 조건: " + draft.watchMode, x, t, w, List.of("사용 안 함", "재생 종료", "실제 시청률"), List.of("off", "end",
                    "watch").indexOf(draft.watchMode), i -> draft.watchMode = List.of("off", "end", "watch").get(i));
                field("필수 시청률", "" + draft.watchRequired, x, t + 36, half);
                field("대기 초", "" + draft.eventDelay, x + half + 6, t + 36, half);
                choice("기록: " + draft.watchSave, x, t + 58, w, List.of("GUI당", "접속당", "영구"), List.of("default", "session",
                    "permanent").indexOf(draft.watchSave), i -> draft.watchSave = List.of("default", "session", "permanent").get(i));
                field("플레이어 명령어 (; 구분)", draft.eventCommand, x, t + 94, w);
                btn("자동 닫기: " + draft.eventClose, x, t + 116, half, () -> toggle(() -> draft.eventClose = !draft.eventClose));
                btn("고급 이벤트", x + half + 6, t + 116, half, () -> {
                    if (collect())
                        minecraft.setScreen(new EventEditor(this));
                });
            } else if (tab == 12) {
                choice("볼륨 저장: " + draft.volumeMode, x, t, w, List.of("기본값", "세션", "영구"), List.of("default", "session",
                    "permanent").indexOf(draft.volumeMode), i -> draft.volumeMode = List.of("default", "session", "permanent").get(i));
                btn("일시정지: " + draft.allowPause, x, t + 24, half, () -> toggle(() -> draft.allowPause = !draft.allowPause));
                btn("정지: " + draft.allowStop, x + half + 6, t + 24, half, () -> toggle(() -> draft.allowStop = !draft.allowStop));
                btn("다시 재생: " + draft.allowRestart, x, t + 48, half, () -> toggle(() -> draft.allowRestart = !draft.allowRestart));
                btn("구간 이동: " + draft.allowSeek, x + half + 6, t + 48, half, () -> toggle(() -> draft.allowSeek = !draft.allowSeek));
                btn("볼륨: " + draft.allowVolume, x, t + 72, half, () -> toggle(() -> draft.allowVolume = !draft.allowVolume));
                btn("음소거: " + draft.allowMute, x + half + 6, t + 72, half, () -> toggle(() -> draft.allowMute = !draft.allowMute));
                btn("이동 안내: " + draft.seekNotice, x, t + 96, w, () -> toggle(() -> draft.seekNotice = !draft.seekNotice));
                btn("뒤로", x, t + 120, w, () -> switchTab(6));
            } else if (tab == 7) {
                int[] q = {
                    360, 480, 720, 1080
                }, f = {
                    15, 24, 30, 60
                };
                choice("해상도: " + draft.mediaQuality + "p", x, t, w, List.of("360p", "480p", "720p", "1080p"), index(q, draft.mediaQuality),
                    i -> draft.mediaQuality = q[i]);
                choice("FPS: " + draft.mediaFps, x, t + 26, w, List.of("15", "24", "30", "60"), index(f, draft.mediaFps),
                    i -> draft.mediaFps = f[i]);
                btn("접속 사전 다운로드: " + (draft.mediaPreload ? "ON" : "OFF"), x, t + 52, w, () -> toggle(() -> draft.mediaPreload = !draft.mediaPreload));
                choice("우선순위: " + (draft.mediaPriority == 2 ? "높음" : draft.mediaPriority == 0 ? "낮음" : "보통"), x, t + 78,
                    w, List.of("낮음", "보통", "높음"), draft.mediaPriority, i -> draft.mediaPriority = i);
                btn("재생 / 음량 설정", x, t + 104, w, () -> switchTab(6));
                status = "고화질은 PC 성능에 따라 부하 증가";
            } else if (tab == 6) {
                field("재생 속도 %", "" + draft.mediaSpeed, x, t, w);
                btn("자동 재생: " + (draft.mediaAuto ? "ON" : "OFF"), x, t + 32, w, () -> toggle(() -> draft.mediaAuto = !draft.mediaAuto));
                btn("반복 재생: " + (draft.mediaLoop ? "ON" : "OFF"), x, t + 56, w, () -> toggle(() -> draft.mediaLoop = !draft.mediaLoop));
                if (draft.value.endsWith(".mp4")) {
                    field("음량 %", "" + draft.mediaVolume, x, t + 90, w);
                    btn("음소거: " + (draft.mediaMute ? "ON" : "OFF"), x, t + 110, half, () -> toggle(() -> draft.mediaMute = !draft.mediaMute));
                    btn("영상 품질", x + half + 6, t + 110, half, () -> switchTab(7));
                }
                if (draft.value.endsWith(".mp4"))
                    btn("저장 / 제어", x, t + 134, half, () -> switchTab(12));
                if (draft.value.endsWith(".mp4"))
                    btn("시청 / 이벤트", x + half + 6, t + 134, half, () -> switchTab(13));
            } else if (tab == 5) {
                field("재고 X", "" + draft.stockX, x, t, half);
                field("재고 Y", "" + draft.stockY, x + half + 6, t, half);
                field("글자 크기 %", "" + draft.stockScale, x, t + 32, half);
                field("색상 HEX", draft.stockColor, x + half + 6, t + 32, half);
                field("무제한 문구", draft.stockUnlimited, x, t + 64, w);
                btn("재고 표시: " + (draft.showStock ? "ON" : "OFF"), x, t + 88, w, () -> toggle(() -> draft.showStock = !draft.showStock));
                btn("기본 위치 복원", x, t + 112, w, () -> toggle(() -> {
                    draft.stockX = 2;
                    draft.stockY = - 10;
                    draft.stockScale = 100;
                    draft.stockColor = "FFFFFF";
                    draft.stockUnlimited = "무제한";
                }));
            } else if (tab == 4 && shopTemplate(owner.l,a)) {
                btn("툴팁 문구",x,t,w,()->openQuickSettings(false));
                status="반복 카드: API 상품 관리의 거래 방식과 Shift 묶음을 사용합니다.";
            } else if (tab == 4 && owner.tradeRoot != null) {
                btn("아이콘: " + (draft.tradeIconMode.equals("auto") ? "상품 자동 연동" : "고정 아이템"), x, t, w, () -> toggle(() -> draft.tradeIconMode = draft.tradeIconMode.equals("auto") ? "fixed" : "auto"));
                status = "PNG는 이미지 요소로 추가하세요";
            } else if (tab == 4) {
                btn("상점 공용 거래창 사용 / 편집", x, t, w, () -> {
                    draft.tradePage = - 1;
                    draft.builtinTrade = false;
                    draft.showStock = true;
                    commit();
                    owner.editTemplate(a, - 1);
                });
                btn("상품 전용 거래창 생성 / 편집", x, t + 24, w, () -> {
                    draft.tradePage = draft.savedTradePage < - 1 ? draft.savedTradePage : owner.nextTemplate();
                    draft.savedTradePage = draft.tradePage;
                    draft.builtinTrade = false;
                    draft.showStock = true;
                    commit();
                    owner.editTemplate(a, a.tradePage);
                });
                btn("기존 기본 거래창 사용", x, t + 48, w, () -> {
                    draft.tradePage = 0;
                    draft.builtinTrade = true;
                    commit();
                });
                btn("전용 디자인 삭제", x, t + 96, half, () -> removeTemplate(false));
                btn("전용 디자인 초기화", x+half+6, t + 96, half, () -> removeTemplate(true));
                choice("클릭: "+QuickTrade.label(draft.directTrade,draft.quickMode),x,t+120,w,
                    QuickTrade.LABELS,QuickTrade.index(draft.directTrade,draft.quickMode),this::setQuickMode);
                btn("재고 표시: " + (draft.showStock ? "ON" : "OFF"), x, t + 72, half, () -> toggle(() -> draft.showStock = !draft.showStock));
                btn("Shift / 툴팁",x+half+6,t+72,half,()->openQuickSettings(!shopTemplate(owner.l,a)));
            } else {
                field("구매가", "" + draft.buyPrice, x, t, half);
                field("판매가", "" + draft.sellPrice, x + half + 6, t, half);
                field("묶음", "" + draft.quantity, x, t + 32, half);
                field("크기", "" + draft.itemSize, x + half + 6, t + 32, half);
                field("최대", "" + draft.maxUnits, x, t + 64, half);
                field("개인", "" + draft.personalLimit, x + half + 6, t + 64, half);
                field("서버", "" + draft.globalLimit, x, t + 96, half);
                btn("구매 " + (draft.buy ? "ON" : "OFF"), x + half + 6, t + 94, half / 2 - 1, () -> toggle(() -> draft.buy = !draft.buy));
                btn("판매 " + (draft.sell ? "ON" : "OFF"), x + half + 6 + half / 2, t + 94, half / 2, () -> toggle(() -> draft.sell = !draft.sell));
                btn("아이템 선택", x, t + 120, w / 3 - 2, this::openItemPicker);
                btn("서버 초기화", x + w / 3, t + 120, w / 3 - 2, () -> resetStock(1));
                btn("개인 초기화", x + 2 * w / 3, t + 120, w / 3 - 2, () -> resetStock(2));
            }
            btn("취소", x, y + 228, half, this::onClose);
            btn("적용 / 저장", x + half + 6, y + 228, half, this::commit);
        }

        void openQuickSettings(boolean editShift){
            if(!collect())return;
            minecraft.setScreen(new QuickTradeSettingsScreen(this,draft.shiftBundles,draft.quickTip,editShift,
                (units,tip)->{draft.shiftBundles=units;draft.quickTip=tip;}));
        }

        void setQuickMode(int i){
            draft.directTrade=i!=0;
            draft.quickMode=QuickTrade.directMode(QuickTrade.MODES.get(i));
        }

        String buttonProductLabel(){
            var product=ShopCatalog.find(owner.l.shopProducts,draft.quickCatalogId);
            if(product!=null)return font.plainSubstrByWidth("API · "+product.title(),Math.max(30,fw()-80));
            Element slot=quickTarget(owner.l,draft);
            return slot==null?"미연결":font.plainSubstrByWidth(slot.layerName.isBlank()?slot.value:slot.layerName,Math.max(30,fw()-80));
        }

        void chooseQuickProduct(){
            if(!collect())return;
            var slots=new ArrayList<Element>();
            for(Element candidate:owner.l.elements){
                if(candidate==null || !"slot".equals(candidate.type) || candidate.page<0 || !(candidate.buy||candidate.sell)
                    || candidate.mediaId==null || candidate.mediaId.isBlank())continue;
                Element probe=new Element();probe.type="button";probe.quickTarget=candidate.mediaId;
                if(quickTarget(owner.l,probe)==candidate)slots.add(candidate);
            }
            var products=ShopCatalog.sanitize(owner.l.shopProducts);
            if(slots.isEmpty()&&products.isEmpty()){status="API 상품 관리 또는 상품 슬롯에서 상품을 등록하세요.";return;}
            var labels=new ArrayList<String>();
            for(var p:products)labels.add("API · "+p.title()+" ×"+p.quantity());
            for(var e:slots)labels.add("슬롯 · "+(e.layerName.isBlank()?e.value:e.layerName)+" · "+e.quantity+"개 · P"+e.page);
            var selected=ShopCatalog.find(owner.l.shopProducts,draft.quickCatalogId);
            int chosen=selected!=null?products.indexOf(selected):slots.indexOf(quickTarget(owner.l,draft));
            if(selected==null&&chosen>=0)chosen+=products.size();
            minecraft.setScreen(new ChoiceMenu(this,"연결할 상품 (API / 슬롯)",labels,chosen,i -> {
                boolean buys,sells;
                if(i<products.size()){
                    var p=products.get(i);draft.quickCatalogId=p.id();draft.quickTarget="";buys=p.buys();sells=p.sells();
                }else{
                    var e=slots.get(i-products.size());draft.quickTarget=e.mediaId;draft.quickCatalogId="";buys=e.buy;sells=e.sell;
                }
                if(!draft.directTrade||"거래 비활성".equals(QuickTrade.hint(buys,sells,draft.quickMode))){
                    draft.directTrade=true;draft.quickMode=buys?"buy":"sell";
                }
            }));
        }

        List<Element> choices() {
            return owner.l.elements.stream().filter(Studio::videoElement).filter(e -> e.page == draft.page || e.page == 0 || draft.page == 0).toList();
        }

        String targetLabel() {
            if (draft.mediaTarget.isBlank())
                return "현재 페이지 전체";
            if (draft.mediaTarget.contains(","))
                return draft.mediaTarget.split(",").length + "개 영상";
            for (Element e : choices())
                if (draft.mediaTarget.equals(e.mediaId))
                    return (e.layerName.isBlank() ? e.value : e.layerName) + " #" + (owner.l.elements.indexOf(e) + 1);
            return "대상 없음";
        }

        void selectTargets() {
            if (!collect())
                return;
            var videos = choices();
            var labels = new ArrayList<String>();
            labels.add("현재 페이지 전체");
            var chosen = new LinkedHashSet<String>(Arrays.asList(draft.mediaTarget.split(",")));
            chosen.remove("");
            for (Element e : videos)
                labels.add((chosen.contains(e.mediaId) ? "✓ " : "□ ") + (e.layerName.isBlank() ? e.value : e.layerName));
            minecraft.setScreen(new ChoiceMenu(this, "영상 대상 (반복 선택)", labels, - 1, i -> {
                if (i == 0)
                    chosen.clear();
                else {
                    String id = videos.get(i - 1).mediaId;
                    if (!chosen.add(id))
                        chosen.remove(id);
                }
                draft.mediaTarget = String.join(",", chosen);
            }));
        }

        void nextTarget() {
            var list = choices();
            int i = - 1;
            for (int j = 0; j < list.size(); j++)
                if (draft.mediaTarget.equals(list.get(j).mediaId))
                    i = j;
            draft.mediaTarget = i + 1 < list.size() ? list.get(i + 1).mediaId : "";
        }

        void removeTemplate(boolean reset) {
            if (draft.savedTradePage >= - 1) {
                status = "저장된 전용 디자인 없음";
                return;
            }
            int id = draft.savedTradePage;
            minecraft.setScreen(new StudioConfirm(ok -> {
                if (ok) {
                    owner.checkpoint();
                    owner.l.elements.removeIf(e -> e.page == id);
                    for (Element e : owner.l.elements) {
                        if (e.savedTradePage == id)
                            e.savedTradePage = 0;
                        if (e.tradePage == id)
                            e.tradePage = 0;
                    }
                    draft.savedTradePage = reset ? id : 0;
                    draft.tradePage = reset ? id : 0;
                    draft.builtinTrade = !reset;
                    commit();
                    if (reset)
                        owner.editTemplate(a, id);
                } else
                    minecraft.setScreen(this);
            }, Component.literal(reset ? "거래창 초기화" : "거래창 삭제"), Component.literal("저장된 디자인을 제거하시겠습니까?")));
        }

        void commit() {
            if ((tab == 3 || tab == 4 || tab == 5 || tab == 23) && !owner.shopEnabled()) {
                tab = 0;
                rebuildWidgets();
                return;
            }
            if (!collect())
                return;
            if((tab==23||tab==4)&&shopTemplate(owner.l,a)){
                draft.quickTarget="";draft.quickCatalogId="";draft.directTrade=false;
            }
            if(tab==23 && draft.directTrade){
                Element target=quickTarget(owner.l,draft);
                var product=ShopCatalog.find(owner.l.shopProducts,draft.quickCatalogId);
                if((target==null&&product==null)||QuickTrade.hint(product!=null?product.buys():target.buy,product!=null?product.sells():target.sell,draft.quickMode).equals("거래 비활성")){
                    status="상품 연결 및 구매 / 판매 설정을 확인하세요.";
                    return;
                }
            }
            owner.checkpoint();
            PlayerElements.copySettings(draft, a);
            a.textGradientEnd = draft.textGradientEnd;
            a.textGradientAngle = draft.textGradientAngle;
            a.textScale = draft.textScale;
            a.textScaleX = draft.textScaleX;
            a.textOpacity = draft.textOpacity;
            a.textSpacing = draft.textSpacing;
            a.textLineGap = draft.textLineGap;
            a.textRotation = draft.textRotation;
            a.textPadding = draft.textPadding;
            a.textColor = draft.textColor;
            a.textOutlineColor = draft.textOutlineColor;
            a.textShadowColor = draft.textShadowColor;
            a.textFont = draft.textFont;
            a.textAlign = draft.textAlign;
            a.textVertical = draft.textVertical;
            a.textEffect = draft.textEffect;
            a.textBold = draft.textBold;
            a.textItalic = draft.textItalic;
            a.textUnderline = draft.textUnderline;
            a.textStrike = draft.textStrike;
            a.textShadow = draft.textShadow;
            a.textWrap = draft.textWrap;
            a.textResize = draft.textResize;
            a.textOutline = draft.textOutline;
            a.layerName = draft.layerName;
            if (a.page != draft.page && ScrollScene.owner(owner.l, a) != null) {
                a.layerGroup = "";
                a.layerGroupName = "";
            }
            a.page = draft.page;
            a.scrollBackgroundHover = draft.scrollBackgroundHover;
            a.scrollDirection = draft.scrollDirection;
            a.scrollBars = draft.scrollBars;
            a.scrollContentW = draft.scrollContentW;
            a.scrollContentH = draft.scrollContentH;
            a.scrollSpeed = draft.scrollSpeed;
            a.scrollThickness = draft.scrollThickness;
            a.scrollTrackColor = draft.scrollTrackColor;
            a.scrollThumbColor = draft.scrollThumbColor;
            a.x = draft.x;
            a.y = draft.y;
            a.w = draft.w;
            a.h = draft.h;
            a.rotation = draft.rotation;
            a.locked = draft.locked;
            if (!Objects.equals(a.value, draft.value))
                a.assetName = "";
            a.value = draft.value;
            a.nbt = draft.nbt;
            a.normalImage = draft.normalImage;
            a.hoverImage = draft.hoverImage;
            a.pressedImage = draft.pressedImage;
            a.mediaAction = draft.mediaAction;
            a.mediaAmount = draft.mediaAmount;
            a.mediaTarget = draft.mediaTarget;
            a.volumeMode = draft.volumeMode;
            a.allowSeek = draft.allowSeek;
            a.allowPause = draft.allowPause;
            a.allowStop = draft.allowStop;
            a.allowRestart = draft.allowRestart;
            a.allowVolume = draft.allowVolume;
            a.allowMute = draft.allowMute;
            a.seekNotice = draft.seekNotice;
            a.watchMode = draft.watchMode;
            a.watchSave = draft.watchSave;
            a.watchRequired = draft.watchRequired;
            a.eventDelay = draft.eventDelay;
            a.eventCommand = draft.eventCommand;
            a.eventClose = draft.eventClose;
            a.events = draft.events;
            a.playingImage = draft.playingImage;
            a.pausedImage = draft.pausedImage;
            a.mediaClickSound = draft.mediaClickSound;
            a.playingHover = draft.playingHover;
            a.pausedHover = draft.pausedHover;
            a.sliderFill = draft.sliderFill;
            a.sliderKnob = draft.sliderKnob;
            a.sliderType = draft.sliderType;
            a.sliderStep = draft.sliderStep;
            a.sliderVertical = draft.sliderVertical;
            a.sliderReverse = draft.sliderReverse;
            a.sliderNumber = draft.sliderNumber;
            a.transparent = draft.transparent;
            a.command = draft.command;
            a.targetPage = draft.targetPage;
            a.buy = draft.buy;
            a.sell = draft.sell;
            a.buyPrice = draft.buyPrice;
            a.sellPrice = draft.sellPrice;
            a.quantity = draft.quantity;
            a.itemSize = draft.itemSize;
            a.maxUnits = draft.maxUnits;
            a.personalLimit = draft.personalLimit;
            a.globalLimit = draft.globalLimit;
            a.tradePage = draft.tradePage;
            a.savedTradePage = draft.savedTradePage;
            a.tradeIconMode = draft.tradeIconMode;
            a.builtinTrade = draft.builtinTrade;
            a.directTrade = draft.directTrade;
            a.quickMode = QuickTrade.directMode(draft.quickMode);
            a.quickTarget = java.util.Objects.toString(draft.quickTarget,"");
            a.quickCatalogId = java.util.Objects.toString(draft.quickCatalogId,"");
            a.quickTip=QuickTrade.cleanTip(draft.quickTip);
            a.shiftBundles=QuickTrade.shiftBundles(draft.shiftBundles);
            a.showStock = draft.showStock;
            a.stockX = draft.stockX;
            a.stockY = draft.stockY;
            a.stockScale = draft.stockScale;
            a.stockColor = draft.stockColor;
            a.stockUnlimited = draft.stockUnlimited;
            a.mediaAuto = draft.mediaAuto;
            a.mediaLoop = draft.mediaLoop;
            a.mediaSpeed = draft.mediaSpeed;
            a.mediaVolume = draft.mediaVolume;
            a.mediaMute = draft.mediaMute;
            a.mediaQuality = draft.mediaQuality;
            a.mediaFps = draft.mediaFps;
            a.mediaPreload = draft.mediaPreload;
            a.mediaPriority = draft.mediaPriority;
            a.playback = null;
            if (a.stockId.isBlank())
                a.stockId = UUID.randomUUID().toString();
            onClose();
        }

        void resetStock(int mode) {
            if (!collect())
                return;
            if (a.stockId.isBlank()) {
                status = "먼저 상품을 저장하세요";
                return;
            }
            minecraft.setScreen(new StudioConfirm(ok -> {
                if (ok)
                    ClientSync.resetStock(owner.name, a.stockId, mode);
                minecraft.setScreen(this);
            }, Component.literal("재고 초기화"), Component.literal("구매 기록을 초기화하시겠습니까?")));
        }

        protected void renderUi(GuiGraphics g, int x, int y, float d) {
            renderBackground(g);
            panel(g, px(), py(), pw(), 254);
            g.drawString(font, "요소 설정 / " + a.type, px() + 12, py() + 8, 0xffe4e8ef);
            for (var entry : fields.entrySet()) {
                var f = entry.getValue();
                String label = switch (entry.getKey()) {
                    case "페이지" -> "페이지 (0: 공통)";
                    case "이동" -> "이동 (0: 없음 / -1: 이전 / -2: 다음)";
                    case "최대" -> "최대 묶음 (4096)";
                    case "개인" -> "개인 제한 (0: 무제한)";
                    case "서버" -> "서버 제한 (0: 무제한)";
                    default -> entry.getKey();
                };
                g.drawString(font, label, f.getX() - 4, f.getY() - 11, 0xffb8c5d4);
            }
            for (ImageRow r : imageRows) {
                g.fill(r.x(), r.y(), r.x() + 28, r.y() + 28, 0xff151a21);
                if (!r.file().isBlank()) {
                    var m = MediaCache.get(r.file(), true);
                    if (m.id != null && m.w > 0 && m.h > 0) {
                        double k = Math.min(26.0 / m.w, 26.0 / m.h);
                        int iw = Math.max(1, (int)(m.w * k)), ih = Math.max(1, (int)(m.h * k));
                        g.blit(m.id, r.x() + (28 - iw) / 2, r.y() + (28 - ih) / 2, 0, 0, iw, ih, iw, ih);
                    }
                }
                g.drawString(font, r.label(), r.x() + 32, r.y() + 3, 0xffe4e8ef);
                g.drawString(font, font.plainSubstrByWidth(r.file().isBlank() ? "미지정" : r.file(), Math.max(1, r.w() - 120)),
                    r.x() + 32, r.y() + 15, 0xffaab4c0);
            }
            if (tab == 2 && a.type.equals("text"))
                g.drawWordWrap(font, Component.literal("영상 정보 변수의 대상 지정: %media_time% 등. 기존 동작은 유지됩니다."), px() + 12, py() + 120,
                    fw(), 0xffaab8c8);
            if (tab == 20 && a.type.equals("inventory"))
                g.drawString(font, "슬롯 번호는 한 칸 모드에서 사용", px() + 12, py() + 205, 0xffaab8c8);

            if (tab == 21 && a.type.equals("inventory")) {
                g.drawWordWrap(font, Component.literal("핫바만 선택 가능 · 아이템 이동 없음\n스튜디오 툴팁은 기본 아이템 정보 표시"), px() + 12, py() + 148, fw(), 0xffaab8c8);
            }
            if (tab == 16)
                g.drawString(font, "폰트 예: default / minecraft:uniform", px() + 12, py() + 198, 0xffaab8c8);
            if (tab == 6)
                g.drawString(font, "GIF 25~200% / MP4 25~100%", px() + 12, py() + 80, 0xffffba80);
            g.drawString(font, font.plainSubstrByWidth(status, fw()), px() + 12, py() + 216, 0xffffba80);
            renderControls(g, x, y, d);
        }

        public void onClose() {
            owner.refreshSelection(a);
            minecraft.setScreen(owner);
        }
    }

    static class Manager extends GuiManagerScreen {
        Manager(List<String> names) { super(names); }
    }

    static class Trade extends Screen {
        Element tradeTip;
        long tradeTipSince;
        Element sliderDrag;

        public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
            if (b == 0 && sliderDrag != null) {
                Element e = sliderDrag;
                double[] p = localPoint(e, x, y, tx(e), ty(e), tw(e), th(e));
                sliderSet(e, owner.l.elements.stream().filter(v -> v.page == template()).toList(), p[0] - tx(e), p[1] - ty(e),
                    tw(e), th(e));
                return true;
            }
            return super.mouseDragged(x, y, b, dx, dy);
        }

        public boolean mouseReleased(double x, double y, int b) {
            if (b == 0 && sliderDrag != null) {
                sliderCommit(sliderDrag, owner.l.elements.stream().filter(v -> v.page == template()).toList());
                sliderDrag = null;
                return true;
            }
            return super.mouseReleased(x, y, b);
        }

        final Editor owner;
        final Element a;
        ShopCatalog.Product catalogProduct;
        String catalogContainer = "", catalogBackend = "", catalogBalance = "—", catalogCurrency = "";
        boolean catalogAwaitRefresh;
        long catalogSentAt;
        String status = "수량을 선택하세요";
        EditBox quantity;
        Button buyButton, sellButton;
        boolean pending, pendingBuy;
        int pendingCount;
        int ticks;
        long personalRemaining = - 1, globalRemaining = - 1;

        Trade(Editor e, Element a) {
            super(Component.literal("상품 거래"));
            owner = e;
            this.a = a;
            if (e.parent != null) {
                personalRemaining = a.personalLimit;
                globalRemaining = a.globalLimit;
            }
        }

        Trade(Editor owner, ShopCatalog.Product product, String container) {
            this(owner, catalogElement(product));
            catalogProduct = product;
            catalogContainer = container;
            catalogSync();
            if (owner.parent == null && catalogBackend.isBlank()) status = "경제 연동 또는 잔액 조회 확인 필요";
        }

        static Element catalogElement(ShopCatalog.Product p) {
            Element e = new Element();
            e.type = "slot"; e.value = p.itemId(); e.quantity = p.quantity();
            e.buy = p.buys(); e.sell = p.sells(); e.buyPrice = p.buyPrice(); e.sellPrice = p.sellPrice();
            e.maxUnits = p.maxUnits(); e.personalLimit = p.personalLimit(); e.globalLimit = p.globalLimit();
            return e;
        }

        void catalogSync() {
            if (catalogProduct == null) return;
            if (owner.parent != null) {
                catalogCurrency = ShopCatalog.displayCurrency(catalogProduct, ShopCatalog.currencyLabel(catalogProduct.currency()));
                return;
            }
            var row = owner.dynamicClient.row(catalogContainer, catalogProduct.id());
            if (row == null) {
                catalogBackend = ""; catalogBalance = "조회 실패"; return;
            }
            catalogBackend = row.fields().getOrDefault("backend", "");
            catalogCurrency = row.fields().getOrDefault("currency", "");
            catalogBalance = row.fields().getOrDefault("balance", "—");
            personalRemaining = stockValue(row.fields().get("personal_stock"));
            globalRemaining = stockValue(row.fields().get("server_stock"));
        }

        static long stockValue(String v) {
            try { return Long.parseLong(v); } catch (Exception ignored) { return -1; }
        }

        String tradeBalance() {
            return catalogProduct == null ? owner.balanceText() : catalogBalance + " " + catalogCurrency;
        }

        boolean tradeReady() {
            return !pending && (catalogProduct == null || owner.parent != null || !catalogAwaitRefresh && !catalogBackend.isBlank());
        }

        int units() {
            try {
                return Math.max(1, Math.min(a.maxUnits, Integer.parseInt(quantity.getValue())));
            } catch (Exception e) {
                return 1;
            }
        }

        int top() {
            return Math.max(4, (height - 248) / 2);
        }

        void renderTradeNotice(GuiGraphics g) {
            if (owner.dynamicMessageUntil > System.nanoTime())
                NoticeRenderer.draw(g,font,owner.activeNoticeStyle,owner.dynamicMessage,width,height);
        }

        int template() {
            return a.builtinTrade ? 0 : a.tradePage < 0 ? a.tradePage : - 1;
        }

        boolean custom() {
            return template() < 0 && owner.l.elements.stream().anyMatch(e -> e.page == template());
        }

        protected void init() {
            int x = width / 2 - 124, y = top();
            quantity = new StudioField(font, x + 80, y + 120, 88, 20, Component.literal("거래 묶음 수"));
            quantity.setMaxLength(4);
            quantity.setFilter(v -> v.matches("[0-9]{0,4}"));
            quantity.setValue("1");
            if (custom()) {
                for (Element e : owner.l.elements)
                    if (e.page == template() && e.command.equals("trade:input")) {
                        quantity = new StudioField(font, tx(e), ty(e), Math.max(9, tw(e)), th(e), Component.literal("거래 묶음 수"));
                        quantity.setMaxLength(4);
                        quantity.setFilter(v -> v.matches("[0-9]{0,4}"));
                        quantity.setValue("1");
                        addRenderableWidget(quantity);
                        break;
                    }
                return;
            }
            addRenderableWidget(quantity);
            addRenderableWidget(studioButton(Component.literal("-"), b -> quantity.setValue("" + Math.max(1, units() - 1)),
                x + 52, y + 120, 24, 20));
            addRenderableWidget(studioButton(Component.literal("+"), b -> quantity.setValue("" + Math.min(a.maxUnits, units() + 1)),
                x + 172, y + 120, 24, 20));
            int i = 0;
            for (int n : new int[] {
                1, 16, 32, 64
            }) {
                addRenderableWidget(studioButton(Component.literal("+" + n), b -> quantity.setValue("" + Math.min(units() + n,
                    a.maxUnits)), x + 8 + i++ * 59, y + 146, 55, 20));
            }
            if (a.buy)
                buyButton = addRenderableWidget(studioButton(Component.literal("구매"), b -> trade(true), x + 8, y + 188,
                    114, 20));
            if (a.sell)
                sellButton = addRenderableWidget(studioButton(Component.literal("판매"), b -> trade(false), x + 126, y + 188,
                    114, 20));
            addRenderableWidget(studioButton(Component.literal("닫기"), b -> onClose(), x + 200, y + 8, 40, 20));
        }

        public void tick() {
            AddonClient.poll();
            if (!owner.shopEnabled()) {
                if (catalogProduct != null) minecraft.setScreen(owner);
                else onClose();
                return;
            }
            if (owner.parent == null && ++ ticks % 40 == 1) {
                if (catalogProduct != null) {
                    owner.dynamicClient.request(false);
                    owner.dynamicClient.tick();
                    catalogSync();
                } else {
                    ClientSync.balance(owner.name);
                    ClientSync.stock(owner.name, owner.l.elements.indexOf(a));
                }
            }
            if (pending && (catalogProduct != null ? System.nanoTime() - catalogSentAt >= 5_000_000_000L : ticks % 100 == 0)) {
                pending = false;
                if (catalogProduct != null) {
                    catalogAwaitRefresh = true;
                    owner.dynamicClient.request(false);
                }
                status = "서버 응답 확인 / 재시도 전 잔액 확인";
            }
        }

        void trade(boolean buy) {
            if (!owner.shopEnabled()) {
                onClose();
                return;
            }
            if (owner.parent != null) {
                status = "미리보기: 실제 거래 없음";
                return;
            }
            if (!tradeReady())
                return;
            if (catalogProduct != null) {
                if (owner.dynamicClient.trade(catalogContainer, catalogProduct.id(), buy, units(), catalogBackend)) {
                    pending = true;
                    catalogSentAt = System.nanoTime();
                    pendingBuy = buy;
                    pendingCount = a.quantity * units();
                    status = "서버 처리 중...";
                }
                return;
            }
            int index = owner.l.elements.indexOf(a);
            if (index < 0)
                return;
            pending = true;
            pendingBuy = buy; pendingCount = a.quantity * units();
            status = "서버 처리 중...";
            ClientSync.trade(owner.name, index, buy, units());
        }

        double ts() {
            return Math.min(1.0, Math.min((width - 8.0) / Math.max(1, owner.l.canvasW), (height - 8.0) / Math.max(1, owner.l.canvasH)));
        }

        int tx(Element e) {
            return (int)((width - owner.l.canvasW * ts()) / 2 + e.x * ts());
        }

        int ty(Element e) {
            return (int)((height - owner.l.canvasH * ts()) / 2 + e.y * ts());
        }

        int tw(Element e) {
            return Math.max(1, (int)(e.w * ts()));
        }

        int th(Element e) {
            return Math.max(1, (int)(e.h * ts()));
        }

        String rem(int limit, long value) {
            return limit <= 0 ? "무제한" : value < 0 ? "조회 중" : value + " / " + limit;
        }

        long available() {
            return Math.min(a.personalLimit > 0 ? personalRemaining : Long.MAX_VALUE, a.globalLimit > 0 ? globalRemaining : Long.MAX_VALUE);
        }

        String productName() {
            if (catalogProduct != null) return catalogProduct.title();
            try {
                return stack(a).getHoverName().getString();
            } catch (Exception ex) {
                return a.value;
            }
        }

        String text(String v) {
            return v.replace("%product_name%", productName()).replace("%quantity%", "" + units()).replace("%buy_price%",
                a.buy ? "" + a.buyPrice : "비활성").replace("%sell_price%", a.sell ? "" + a.sellPrice : "비활성").replace("%total_buy_price%",
                a.buy ? "" + (a.buyPrice * units()) : "비활성").replace("%total_sell_price%", a.sell ? "" + (a.sellPrice * units()) : "비활성").replace("%balance%",
                tradeBalance()).replace("%server_stock%", rem(a.globalLimit, globalRemaining)).replace("%personal_stock%",
                rem(a.personalLimit, personalRemaining)).replace("%stock%", available() == Long.MAX_VALUE ? "무제한" : available() < 0 ? "조회 중" : "" + available()).replace("%stock_status%",
                available() < 0 ? "조회 중" : available() == 0 ? "품절" : "구매 가능");
        }

        boolean enabled(Element e) {
            return switch (e.command) {
                case "trade:buy" -> a.buy && tradeReady() && available() >= (long) a.quantity * units();
                case "trade:sell" -> a.sell && tradeReady();
                default -> true;
            };
        }

        public boolean mouseClicked(double x, double y, int b) {
            if (custom() && b == 0) {
                if (super.mouseClicked(x, y, b))
                    return true;
                for (int i = owner.l.elements.size() - 1; i >= 0; i--) {
                    Element e = owner.l.elements.get(i);
                    if (e.page != template() || !List.of("button", "slider").contains(e.type) || !rotatedHit(e, x, y, tx(e),
                        ty(e), tw(e), th(e)))
                        continue;
                    if (e.type.equals("slider")) {
                        sliderDrag = e;
                        double[] p = localPoint(e, x, y, tx(e), ty(e), tw(e), th(e));
                        sliderSet(e, owner.l.elements.stream().filter(v -> v.page == template()).toList(), p[0] - tx(e),
                            p[1] - ty(e), tw(e), th(e));
                        return true;
                    }
                    if (mediaButton(e)) {
                        runMedia(e, owner.l.elements.stream().filter(v -> v.page == template()).toList());
                        return true;
                    }
                    if (!enabled(e)) {
                        status = "거래 비활성 또는 재고 부족 / 조회 중";
                        return true;
                    }
                    String c = e.command;
                    try {
                        if (c.equals("trade:buy"))
                            trade(true);
                        else if (c.equals("trade:sell"))
                            trade(false);
                        else if (c.equals("trade:close"))
                            onClose();
                        else if (c.startsWith("trade:add:"))
                            quantity.setValue("" + Math.max(1, Math.min(a.maxUnits, units() + Integer.parseInt(c.substring(10)))));
                        else if (c.startsWith("trade:set:"))
                            quantity.setValue("" + Math.max(1, Math.min(a.maxUnits, Integer.parseInt(c.substring(10)))));
                    } catch (Exception ignored) {}
                    return true;
                }
                return false;
            }
            return super.mouseClicked(x, y, b);
        }

        public void render(GuiGraphics g, int mx, int my, float d) {
            if (!customBackground(g, owner.l, template() == 0 ? - 100000 : template(), width, height))
                renderBackground(g);
            if (custom()) {
                Element hoverTip = null;
                for (Element e : owner.l.elements) {
                    if (e.page != template() || e.command.equals("trade:input"))
                        continue;
                    int x = tx(e), y = ty(e), w = tw(e), h = th(e);
                    if (e.tooltipDesign != null && rotatedHit(e, mx, my, x, y, w, h))
                        hoverTip = e;
                    g.pose().pushPose();
                    try {
                        rotatePose(g, x, y, w, h, e.rotation);
                        switch (e.type) {
                            case "image" -> owner.drawMedia(g, e, x, y, w, h);
                            case "slot" -> {
                                boolean hover = rotatedHit(e, mx, my, x, y, w, h);
                                boolean pressed = hover && org.lwjgl.glfw.GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(),
                                    0) == 1;
                                if (DesignData.active(e, hover, pressed, false) != null)
                                    SurfaceRenderer.draw(g, e, x, y, w, h, hover, pressed, false);
                                try {
                                    g.pose().pushPose();
                                    try {
                                        g.pose().translate(x + (e.slotCentered ? SurfaceStyle.iconOffset(w, e.itemSize,
                                            true) : 0), y + (e.slotCentered ? SurfaceStyle.iconOffset(h, e.itemSize, true) : 0),
                                            0);
                                        g.pose().scale(e.itemSize / 16f, e.itemSize / 16f, 1);
                                        g.renderItem(stack(e.tradeIconMode.equals("fixed") ? e : a), 0, 0);
                                    } finally {
                                        g.pose().popPose();
                                    }
                                } catch (Exception ignored) {}
                            }
                            case "slider" -> drawSlider(g, e, owner.l.elements.stream().filter(v -> v.page == template()).toList(),
                                x, y, w, h);
                            case "button" -> {
                                boolean hover = rotatedHit(e, mx, my, x, y, w, h);
                                boolean pressed = hover && org.lwjgl.glfw.GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(),
                                    0) == 1;
                                if (DesignData.active(e, hover, pressed, !enabled(e)) != null || !drawButtonImage(g, e,
                                    owner.l.elements.stream().filter(v -> v.page == template()).toList(), hover, pressed,
                                    x, y, w, h))
                                    SurfaceRenderer.draw(g, e, x, y, w, h, hover, pressed, !enabled(e));
                                styledText(g, font, e, text(e.value), x, y, w, h, true, true);
                            }
                            default -> {
                                if (e.value.equals("%stock_gauge%")) {
                                    double ratio = 1;
                                    if (a.globalLimit > 0)
                                        ratio = Math.min(ratio, Math.max(0, globalRemaining) / (double) a.globalLimit);
                                    if (a.personalLimit > 0)
                                        ratio = Math.min(ratio, Math.max(0, personalRemaining) / (double) a.personalLimit);
                                    g.fill(x, y, x + w, y + h, 0xff383e49);
                                    g.fill(x, y, x + (int)(w * ratio), y + h, ratio < .2 ? 0xffd16c60 : 0xff6a9cbd);
                                } else
                                    styledText(g, font, e, text(mediaText(e, owner.l.elements.stream().filter(v -> v.page == template()).toList())),
                                        x, y, w, h, false, true);
                            }
                        }
                    } finally {
                        g.pose().popPose();
                    }
                }
                g.drawCenteredString(font, status, width / 2, height - 10, 0xffffffff);
                super.render(g, mx, my, d);
                if (hoverTip != tradeTip) {
                    tradeTip = hoverTip;
                    tradeTipSince = System.nanoTime();
                }
                if (tradeTip != null) {
                    var t = tradeTip.tooltipDesign;
                    if (t.enabled && System.nanoTime() - tradeTipSince >= SurfaceStyle.limit(t.delay, 0, 3000) * 1_000_000L) {
                        int ux = "fixed".equals(t.position) ? 0 : "element".equals(t.position) ? tx(tradeTip) : mx, uy = "fixed".equals(t.position) ? 0 : "element".equals(t.position) ? ty(tradeTip) + th(tradeTip) : my;
                        TooltipRenderer.paint(g, font, t, text(TooltipRenderer.content(owner, tradeTip, t)), ux + SurfaceStyle.limit(t.offsetX,
                            - 4096, 4096), uy + SurfaceStyle.limit(t.offsetY, - 4096, 4096), width, height);
                    }
                }
                renderTradeNotice(g);
                return;
            }
            int x = width / 2 - 124, y = top();
            g.fill(x, y, x + 248, y + 248, 0xff202630);
            g.renderOutline(x, y, 248, 248, 0xff465466);
            g.fill(x, y, x + 248, y + 3, 0xff70c9e8);
            g.drawString(font, title, x + 10, y + 13, 0xffe5edf5);
            g.drawString(font, "잔액: " + tradeBalance(), x + 10, y + 34, 0xffefcd80);
            try {
                var item = stack(a);
                g.renderItem(item, x + 12, y + 55);
                g.drawString(font, font.plainSubstrByWidth(productName(), 204), x + 34, y + 59, 0xffffffff);
            } catch (Exception ignored) {}
            g.drawString(font, "묶음당 " + a.quantity + "개 / 총 " + (a.quantity * units()) + "개", x + 12, y + 78, 0xffaebdce);
            if (a.buy)
                g.drawString(font, "구매 " + String.format("%,d", a.buyPrice * units()), x + 8, y + 174, 0xff85d6a5);
            if (a.sell)
                g.drawString(font, "판매 " + String.format("%,d", a.sellPrice * units()), x + 126, y + 174, 0xff8bc5ef);
            if (a.personalLimit > 0)
                g.drawString(font, "인당 남은 수량: " + (personalRemaining < 0 ? "조회 중" : personalRemaining + " / " + a.personalLimit),
                    x + 12, y + 91, 0xffefcd80);
            if (a.globalLimit > 0)
                g.drawString(font, "서버 남은 재고: " + (globalRemaining < 0 ? "조회 중" : globalRemaining + " / " + a.globalLimit),
                    x + 12, y + 104, 0xffefcd80);
            if (buyButton != null)
                buyButton.active = tradeReady() && (a.personalLimit <= 0 || personalRemaining >= ((long) a.quantity * units())) && (a.globalLimit <= 0
                    || globalRemaining >= ((long) a.quantity * units()));
            if (sellButton != null)
                sellButton.active = tradeReady();
            g.drawCenteredString(font, font.plainSubstrByWidth(status, 232), width / 2, y + 227, 0xffdbe5ef);
            super.render(g, mx, my, d);
            renderTradeNotice(g);
        }

        public boolean keyPressed(int key, int scan, int mods) {
            if (custom() && videoTestKey(key, mods, owner.l.elements.stream().filter(e -> e.page == template()).toList()))
                return true;
            if (key == prefs.previewKey && owner.parent != null) {
                minecraft.setScreen(owner.parent);
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }

        public void removed() {
            owner.releaseTextures();
        }

        public void onClose() {
            if (catalogProduct != null && pending) { status = "거래 응답을 기다려 주세요."; return; }
            Runnable close = () -> minecraft.setScreen(owner.parent != null && owner.parent.tradeRoot != null ? owner.parent : owner);
            if (owner.l.confirmExit)
                minecraft.setScreen(new ExitConfirm(this, close));
            else
                close.run();
        }

        public boolean isPauseScreen() {
            return false;
        }
    }
}
