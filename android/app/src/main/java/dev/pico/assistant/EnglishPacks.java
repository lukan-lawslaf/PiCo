package dev.pico.assistant;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Prefer installed offline English voices. Services can omit their inventory. */
final class EnglishPacks {
    static List<String> order(Locale preferred, List<String> installed) {
        Set<String> available = new LinkedHashSet<>();
        for (String tag : installed) {
            Locale pack = Locale.forLanguageTag(tag.replace('_', '-'));
            if ("en".equals(pack.getLanguage())) available.add(pack.toLanguageTag());
        }
        Set<String> order = new LinkedHashSet<>();
        if ("en".equals(preferred.getLanguage())) order.add(preferred.stripExtensions().toLanguageTag());
        order.add("en-IN");
        order.add("en-GB");
        order.add("en-US");
        if (!available.isEmpty()) {
            order.retainAll(available);
            order.addAll(available);
        }
        return new ArrayList<>(order);
    }
}
