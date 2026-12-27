package dev.customgui;

import java.util.*;
import static dev.customgui.Studio.Element;
import static dev.customgui.Studio.Folder;
import static dev.customgui.Studio.Layout;

/** Editing operations share the exact runtime geometry. No rendering dependencies. */
final class ScrollAuthoring {
    static List<Element> children(Layout l, Element view) {
        var markers = ScrollScene.markers(l);
        var folders = ScrollScene.folders(l);
        return l.elements.stream().filter(e -> ScrollScene.owner(e, markers, folders) == view).toList();
    }

    static ScrollScene.Region region(Layout l, Element view) {
        return new ScrollScene().region(new ScrollScene.Block(view, children(l, view)));
    }

    static String direction(Element e) {
        return "horizontal".equals(e.scrollDirection) ? "가로" : "both".equals(e.scrollDirection) ? "양방향" : "세로";
    }

    static String bars(Element e) {
        return "always".equals(e.scrollBars) ? "항상" : "hidden".equals(e.scrollBars) ? "숨김" : "자동";
    }

    static boolean valid(Layout l, Element v) {
        return ScrollScene.isScroll(v) && !v.locked && l.elements.contains(v) && !ScrollScene.group(v.layerGroup).isBlank() && ScrollScene.marker(l,
            v.page, v.layerGroup) == v && ScrollScene.folders(l).containsKey(v.layerGroup);
    }

    static List<Element> candidates(Layout l, Element v, Collection<Element> selection) {
        var markers = ScrollScene.markers(l);
        var folders = ScrollScene.folders(l);
        return l.elements.stream().filter(e -> selection.contains(e) && e.page == v.page && !e.locked && !ScrollScene.isScroll(e) && ScrollScene.owner(e,
            markers, folders) == null).toList();
    }

    static final class Unit {
        final List<Element> items = new ArrayList<>();
        int x, y, right, bottom;

        void add(Element e) {
            var b = ScrollScene.bounds(e, e.x, e.y, false);
            if (items.isEmpty()) {
                x = b.x();
                y = b.y();
                right = b.right();
                bottom = b.bottom();
            } else {
                x = Math.min(x, b.x());
                y = Math.min(y, b.y());
                right = Math.max(right, b.right());
                bottom = Math.max(bottom, b.bottom());
            }
            items.add(e);
        }

        int w() {
            return right - x;
        }

        int h() {
            return bottom - y;
        }

        boolean locked() {
            return items.stream().anyMatch(e -> e.locked);
        }
    }

    // A normal immediate child folder acts as one card, keeping icon/text offsets intact.
    static List<Unit> units(Layout l, Element v) {
        var folders = ScrollScene.folders(l);
        Map<String, Unit> byFolder = new LinkedHashMap<>();
        List<Unit> list = new ArrayList<>();
        for (Element e : children(l, v)) {
            String id = e.layerGroup, top = "";
            Set<String> seen = new HashSet<>();
            while (!id.equals(v.layerGroup) && !id.isBlank() && seen.add(id)) {
                Folder f = folders.get(id);
                if (f == null)
                    break;
                top = id;
                id = ScrollScene.group(f.parent);
            }
            Unit u;
            if (top.isBlank()) {
                u = new Unit();
                list.add(u);
            } else {
                u = byFolder.get(top);
                if (u == null) {
                    u = new Unit();
                    byFolder.put(top, u);
                    list.add(u);
                }
            }
            u.add(e);
        }
        return list;
    }

    record Move(Unit unit, int x, int y) {}

    static boolean fits(Element v, Move m) {
        long r = (long) m.x - v.x + m.unit.w(), b = (long) m.y - v.y + m.unit.h();
        if (r > ScrollScene.LIMIT || b > ScrollScene.LIMIT || m.x < v.x || m.y < v.y)
            return false;
        for (Element e : m.unit.items) {
            long nx = (long) e.x + m.x - m.unit.x, ny = (long) e.y + m.y - m.unit.y;
            if (nx < - 100000 || nx > 100000 || ny < - 100000 || ny > 100000)
                return false;
        }
        return true;
    }

    static void move(Move m) {
        for (Element e : m.unit.items) {
            e.x += m.x - m.unit.x;
            e.y += m.y - m.unit.y;
        }
    }

    /** Attach individual layers (not whole folders); append without shifting existing children. */
    static int attach(Layout l, Element v, Collection<Element> selection, boolean append, int gap, int pad, Runnable checkpoint) {
        if (!valid(l, v))
            return 0;
        var items = candidates(l, v, selection);
        if (items.isEmpty())
            return 0;
        gap = ScrollScene.clamp(gap, 0, 128);
        pad = ScrollScene.clamp(pad, 0, 128);
        boolean horizontal = "horizontal".equals(v.scrollDirection);
        int x = v.x + pad, y = v.y + pad;
        if (append)
            for (Element e : children(l, v)) {
                var b = ScrollScene.bounds(e, e.x, e.y, false);
                if (horizontal)
                    x = Math.max(x, b.right() + gap);
                else
                    y = Math.max(y, b.bottom() + gap);
            }
        List<Move> moves = new ArrayList<>();
        if (append)
            for (Element e : items) {
                Unit u = new Unit();
                u.add(e);
                Move m = new Move(u, x, y);
                if (!fits(v, m))
                    return 0;
                moves.add(m);
                if (horizontal)
                    x += u.w() + gap;
                else
                    y += u.h() + gap;
            }
        checkpoint.run();
        Folder f = ScrollScene.folders(l).get(v.layerGroup);
        f.folded = false;
        for (Element e : items) {
            e.layerGroup = v.layerGroup;
            e.layerGroupName = f.name;
        }
        moves.forEach(ScrollAuthoring::move);
        return items.size();
    }

    static boolean detach(Layout l, Element v, Element child, Runnable checkpoint) {
        if (!valid(l, v) || child == null || child.locked || !children(l, v).contains(child))
            return false;
        checkpoint.run();
        child.layerGroup = "";
        child.layerGroupName = "";
        return true;
    }

    /** Returns number of layout units or zero: locks and out-of-range plans are all-or-nothing. */
    static int arrange(Layout l, Element v, String mode, int gap, int pad, int cols, Runnable checkpoint) {
        if (!valid(l, v))
            return 0;
        var list = units(l, v);
        if (list.isEmpty() || list.stream().anyMatch(Unit::locked))
            return 0;
        gap = ScrollScene.clamp(gap, 0, 128);
        pad = ScrollScene.clamp(pad, 0, 128);
        cols = ScrollScene.clamp(cols, 1, 12);
        int cellW = list.stream().mapToInt(Unit::w).max().orElse(1), cellH = list.stream().mapToInt(Unit::h).max().orElse(1);
        int x = v.x + pad, y = v.y + pad;
        List<Move> plan = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Unit u = list.get(i);
            Move m = "grid".equals(mode) ? new Move(u, v.x + pad + (i % cols) * (cellW + gap), v.y + pad + (i / cols) * (cellH + gap)) : new Move(u,
                x, y);
            if (!fits(v, m))
                return 0;
            plan.add(m);
            if ("horizontal".equals(mode))
                x += u.w() + gap;
            else
                y += u.h() + gap;
        }
        checkpoint.run();
        plan.forEach(ScrollAuthoring::move);
        int gridWidth = plan.stream().mapToInt(m -> m.x - v.x + m.unit.w()).max().orElse(1);
        int available = v.w - ("hidden".equals(v.scrollBars) ? 0 : ScrollScene.clamp(v.scrollThickness, 3, 20));
        v.scrollDirection = "horizontal".equals(mode) ? "horizontal" : "grid".equals(mode) && gridWidth > available ? "both" : "vertical";
        v.scrollContentW = 0;
        v.scrollContentH = 0;
        return plan.size();
    }

    /** A preview exercise: display-only vanilla items with named row cards, no commands or purchases. */
    static int sample(Layout l, Element v, Runnable checkpoint) {
        if (!valid(l, v) || !children(l, v).isEmpty() || l.elements.size() + 24 > 500 || v.w < 110 || v.h < 35)
            return 0;
        int gap = 6, pad = 8, rows = 12;
        int rowHeight = Math.max(24, Math.min(384, v.h / 4));
        int rowWidth = Math.max(1, v.w - pad * 2 - ScrollScene.clamp(v.scrollThickness, 3, 20));
        if ((long) v.y + pad + rows * (rowHeight + gap) > 100000 || v.x + v.w > 100000 || v.x < - 100000 || v.y < - 100000)
            return 0;
        String[] ids = {
            "diamond", "emerald", "iron_ingot", "gold_ingot", "amethyst_shard", "copper_ingot", "lapis_lazuli", "redstone", "quartz", "coal",
                "oak_log", "apple"
        };
        String[] names = {
            "다이아몬드", "에메랄드", "철 주괴", "금 주괴", "자수정 조각", "구리 주괴", "청금석", "레드스톤", "석영", "석탄", "참나무 원목", "사과"
        };
        checkpoint.run();
        Folder root = ScrollScene.folders(l).get(v.layerGroup);
        root.folded = false;
        for (int i = 0; i < rows; i++) {
            Folder f = new Folder();
            f.id = UUID.randomUUID().toString();
            f.name = "예제 " + (i + 1) + " · " + names[i];
            f.page = v.page;
            f.parent = root.id;
            f.folded = true;
            l.folders.add(f);
            int x = v.x + pad, y = v.y + pad + i * (rowHeight + gap);
            Element label = new Element();
            label.type = "button";
            label.value = names[i];
            label.layerName = "항목 이름";
            label.x = x;
            label.y = y;
            label.w = rowWidth;
            label.h = rowHeight;
            label.textAlign = "left";
            label.textVertical = "center";
            label.textPadding = 28;
            label.textWrap = true;
            label.textShadow = false;
            label.textColor = "E4ECF4";
            Element icon = new Element();
            icon.type = "slot";
            icon.value = "minecraft:" + ids[i];
            icon.layerName = "아이템 표시";
            icon.x = x + 4;
            icon.y = y + (rowHeight - 18) / 2;
            icon.w = 18;
            icon.h = 18;
            icon.transparent = true;
            icon.builtinTrade = true;
            for (Element e : List.of(label, icon)) {
                e.page = v.page;
                e.layerGroup = f.id;
                e.layerGroupName = f.name;
                l.elements.add(e);
            }
        }
        v.scrollDirection = "vertical";
        v.scrollContentW = v.scrollContentH = 0;
        v.scrollBars = "auto";
        v.transparent = false;
        return rows;
    }
}
