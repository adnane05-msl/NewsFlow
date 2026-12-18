package com.newsflow.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class InputSanitizerTest {

    @Test
    void sanitizePlainTextRemovesHtmlAndScripts() {
        String raw = "  Bonjour <script>alert('xss')</script> <b>monde</b> !  ";
        String sanitized = InputSanitizer.sanitizePlainText(raw);
        assertFalse(sanitized.contains("<script>"));
        assertFalse(sanitized.contains("<b>"));
        assertEquals("Bonjour alert('xss') monde !", sanitized);
    }

    @Test
    void sanitizePlainTextEscapesDanglingAnglesAndStripsControlChars() {
        String raw = "Test > angle <\u0000fin";
        assertEquals("Test &gt; angle &lt;fin", InputSanitizer.sanitizePlainText(raw));
    }

    @Test
    void sanitizePlainTextHandlesNull() {
        assertNull(InputSanitizer.sanitizePlainText(null));
    }
}
