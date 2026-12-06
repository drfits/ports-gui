package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortDescriptionsTest {

    @Test
    void expressionAnchorsDeduplicatesAndEscapesTclRegex() {
        assertEquals(Optional.of("^(zlib|libc\\+\\+)$"), PortDescriptions.expression(
                List.of("zlib", "libc++", "zlib")));
        assertEquals(Optional.of("^(aom)$"), PortDescriptions.expression(List.of(" aom ")));
    }

    @Test
    void expressionIsEmptyForBlankInput() {
        assertTrue(PortDescriptions.expression(null).isEmpty());
        assertTrue(PortDescriptions.expression(List.of()).isEmpty());
        assertTrue(PortDescriptions.expression(List.of(" ", "")).isEmpty());
    }

    @Test
    void expressionStopsAtTheNameCap() {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < PortDescriptions.MAX_NAMES + 40; i++) {
            names.add("port" + i);
        }
        String expression = PortDescriptions.expression(names).orElseThrow();
        assertEquals(PortDescriptions.MAX_NAMES,
                expression.split("\\|", -1).length, "one alternation per accepted name");
        assertTrue(expression.startsWith("^(port0|port1"));
        assertTrue(expression.endsWith(")$"));
    }

    @Test
    void collectKeepsOnlyRequestedNamesWithDescriptions() {
        Set<String> names = new LinkedHashSet<>(List.of("zlib", "aom", "libpng"));
        List<PortSearchHit> hits = List.of(
                new PortSearchHit("zlib", "1.3.1", List.of("archivers"), "compression library"),
                new PortSearchHit("aom", "3.15.3", List.of("multimedia"), ""),
                new PortSearchHit("curl", "8.7", List.of("net"), "transfer tool"),
                new PortSearchHit("zlib", "1.3.1", List.of("archivers"), "duplicate"));

        Map<String, String> descriptions = PortDescriptions.collect(hits, names);
        assertEquals(Map.of("zlib", "compression library"), descriptions);
    }

    @Test
    void collectIsEmptyWithoutMatchingInput() {
        assertTrue(PortDescriptions.collect(List.of(), Set.of("zlib")).isEmpty());
        assertTrue(PortDescriptions.collect(List.of(
                new PortSearchHit("curl", "8.7", List.of(), "tool")), Set.of("zlib")).isEmpty());
        assertFalse(PortDescriptions.collect(List.of(
                new PortSearchHit("zlib", "1.3.1", List.of(), "library")),
                Set.of("zlib")).isEmpty());
    }
}
