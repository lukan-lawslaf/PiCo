package dev.pico.assistant;

import java.util.ArrayList;
import java.util.IllformedLocaleException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class SpeechLocales {
    private SpeechLocales() {}

    static Locale parse(String tag) {
        if (tag == null || tag.trim().isEmpty()) return null;
        try {
            Locale locale = new Locale.Builder().setLanguageTag(tag.trim().replace('_', '-'))
                    .build().stripExtensions();
            return locale.getLanguage().isEmpty() ? null : locale;
        } catch (IllformedLocaleException invalid) {
            return null;
        }
    }

    static List<String> installed(Locale requested, List<String> tags) {
        Set<String> matches = new LinkedHashSet<>();
        for (String tag : tags) {
            Locale pack = parse(tag);
            if (pack != null && matches(requested, pack)) matches.add(pack.toLanguageTag());
        }
        List<String> order = new ArrayList<>(matches);
        String exact = requested.toLanguageTag();
        if (order.remove(exact)) order.add(0, exact);
        return order;
    }

    static boolean matches(Locale requested, Locale available) {
        return requested.getLanguage().equals(available.getLanguage())
                && compatible(requested.getScript(), available.getScript())
                && compatible(requested.getCountry(), available.getCountry())
                && compatible(requested.getVariant(), available.getVariant());
    }

    private static boolean compatible(String requested, String available) {
        return requested.isEmpty() || available.isEmpty() || requested.equals(available);
    }
}
