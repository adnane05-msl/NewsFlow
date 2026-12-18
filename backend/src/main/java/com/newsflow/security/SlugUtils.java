package com.newsflow.security;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class SlugUtils {

    private static final Pattern NON_LATIN = Pattern.compile("[^\\w-]");
    private static final Pattern WHITESPACE = Pattern.compile("[\\s_]+");
    private static final Pattern MULTIPLE_DASHES = Pattern.compile("-{2,}");

    private SlugUtils() {
    }

    public static String slugify(String input) {
        if (input == null || input.isBlank()) {
            return "item";
        }
        String normalized = Normalizer.normalize(input.trim(), Normalizer.Form.NFKD);
        String noAccents = normalized.replaceAll("\\p{M}", "");
        String withDashes = WHITESPACE.matcher(noAccents).replaceAll("-");
        String clean = NON_LATIN.matcher(withDashes).replaceAll("");
        String collapsed = MULTIPLE_DASHES.matcher(clean).replaceAll("-");
        String result = collapsed.replaceAll("^-|-$", "").toLowerCase(Locale.ROOT);
        return result.isEmpty() ? "item" : result;
    }
}
