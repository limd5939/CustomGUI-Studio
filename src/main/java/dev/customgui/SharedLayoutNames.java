package dev.customgui;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.function.Predicate;

/** Choose a new local name, also avoiding the last server-manager list. */
final class SharedLayoutNames {
    static String available(String wanted, Collection<String> reserved, Predicate<String> localExists) {
        var used = new HashSet<String>();
        for (String name : reserved) if (name != null) used.add(name.toLowerCase(Locale.ROOT));
        String candidate = wanted;
        for (int i = 1; used.contains(candidate.toLowerCase(Locale.ROOT)) || localExists.test(candidate); i++) {
            if (i > 10000) throw new IllegalArgumentException("사용 가능한 GUI 이름 없음");
            candidate = wanted.substring(0, Math.min(wanted.length(), 54)) + "_" + i;
        }
        return candidate;
    }
}
