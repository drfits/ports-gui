package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantTokensTest {

    @Test
    void checkboxDeltaIsSanitizedAndRoundTrips() {
        VariantTokens tokens = VariantTokens.of(
                List.of("universal", "bad/name", "+universal"),
                List.of("x11", "universal"));

        assertEquals(List.of("universal"), tokens.added());
        assertEquals(List.of("x11"), tokens.removed());
        assertEquals("+universal -x11", tokens.text());
    }

    @Test
    void selectionStripsSignsDropsUnsafeNamesAndDeduplicates() {
        List<String> selection = VariantTokens.selection(
                java.util.Arrays.asList("+universal", "bad/name", "x11", "universal", " ", null));

        assertEquals(List.of("universal", "x11"), selection);
    }

    @Test
    void selectionIsBoundedByTheTokenCap() {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < VariantTokens.MAX_TOKENS + 5; i++) {
            names.add("v" + i);
        }

        assertEquals(VariantTokens.MAX_TOKENS, VariantTokens.selection(names).size());
    }

    @Test
    void ofHandlesNullLists() {
        assertTrue(VariantTokens.of(null, null).isEmpty());
    }
}
