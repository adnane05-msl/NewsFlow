package com.newsflow.security;

import java.util.regex.Pattern;

/**
 * Nettoie les entrées texte publiques (commentaires) contre les balises HTML/scripts (XSS)
 * et les caractères de contrôle.
 */
public final class InputSanitizer {

    private static final Pattern HTML_TAGS = Pattern.compile("<[^>]*>");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\r\n\t]]");

    private InputSanitizer() {
    }

    public static String sanitizePlainText(String input) {
        if (input == null) {
            return null;
        }
        String withoutTags = HTML_TAGS.matcher(input).replaceAll("");
        String withoutAngles = withoutTags.replace("<", "&lt;").replace(">", "&gt;");
        return CONTROL_CHARS.matcher(withoutAngles).replaceAll("").trim();
    }
}
