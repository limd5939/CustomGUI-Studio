package dev.customgui;

import dev.customgui.api.DynamicListApi;
import java.util.*;
import static dev.customgui.Studio.*;

/** Bulk operation touches only valid repeat-card containers, not manual scrolls or locked layers. */
final class ApiAuthoring {
    static boolean eligible(Layout l, Element e) {
        return ScrollAuthoring.valid(l, e) && DynamicLayout.usable(DynamicLayout.template(l, e, e.dynamicTemplate).stream().filter(a -> !a.editorHidden).toList());
    }

    static List<Element> targets(Layout l, int scope, int page, Element selected) {
        return l.elements.stream().filter(e -> ScrollScene.isScroll(e) && (scope == 2 || scope == 1 && e.page == page || scope == 0 && e == selected)
            && eligible(l, e)).toList();
    }

    static int apply(Layout l, List<Element> candidates, String source) {
        if (!DynamicListApi.validKey(source))
            return 0;
        int n = 0;
        for (Element e : candidates)
            if (eligible(l, e) && !source.equals(e.dynamicSource)) {
                e.dynamicSource = source;
                n++;
            }
        return n;
    }

    static String defaultSource(Layout l) {
        return DynamicListApi.validKey(l.apiDefaultSource) ? l.apiDefaultSource : DynamicListApi.DEMO;
    }
}
