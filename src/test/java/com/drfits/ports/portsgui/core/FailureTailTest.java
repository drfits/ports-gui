package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FailureTailTest {

    @Test
    void keepsOnlyTheLastThreeNonBlankLines() {
        String tail = FailureTail.from(List.of(
                "line one", "line two", "line three", "  ", "line four", "line five"));

        assertEquals("line three line four line five", tail);
    }

    @Test
    void collapsesWhitespaceAndSkipsNulls() {
        assertEquals("Error: build failed quickly",
                FailureTail.from(java.util.Arrays.asList(
                        "  Error:   build ", null, " failed\tquickly ", " ")));
    }

    @Test
    void capsTheResultLength() {
        List<String> lines = List.of("a".repeat(400), "b".repeat(400));
        String tail = FailureTail.from(lines);

        assertEquals(FailureTail.MAX_CHARS, tail.length());
        assertTrue(tail.endsWith("\u2026"));
    }

    @Test
    void ignoresTheDistantPast() {
        List<String> lines = new ArrayList<>();
        lines.add("ancient failure");
        for (int i = 0; i < FailureTail.LOOKBACK + 5; i++) {
            lines.add("");
        }
        lines.set(lines.size() - 1, "latest failure");

        assertEquals("latest failure", FailureTail.from(lines));
    }

    @Test
    void nullAndBlankInputStayEmpty() {
        assertEquals("", FailureTail.from(null));
        assertEquals("", FailureTail.from(List.of()));
        assertEquals("", FailureTail.from(List.of(" ", "\t")));
    }
}
