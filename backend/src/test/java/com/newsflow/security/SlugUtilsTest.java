package com.newsflow.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlugUtilsTest {

    @Test
    void slugifyRemovesAccentsAndNormalizesSpaces() {
        assertEquals("economie-marocaine-a-la-une", SlugUtils.slugify("Économie Marocaine à la Une !"));
        assertEquals("intelligence-artificielle-2026", SlugUtils.slugify("  Intelligence   Artificielle -- 2026  "));
    }

    @Test
    void slugifyHandlesEmptyOrNullInputs() {
        assertEquals("item", SlugUtils.slugify(null));
        assertEquals("item", SlugUtils.slugify("   "));
        assertEquals("item", SlugUtils.slugify("!!!"));
    }
}
