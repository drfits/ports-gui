package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortDependentsParserTest {

    @Test
    void returnsSortedDistinctNames() {
        List<String> dependents = PortDependentsParser.parse(List.of(
                "cairo",
                "cargo",
                "cairo",
                "  zlib1  "));

        assertEquals(List.of("cairo", "cargo", "zlib1"), dependents);
    }

    @Test
    void skipsWarningsErrorsAndProse() {
        List<String> dependents = PortDependentsParser.parse(List.of(
                "Warning: port tree is old",
                "Error: Port nope not found",
                "Depends on: cairo",
                "",
                "libpng"));

        assertEquals(List.of("libpng"), dependents);
    }

    @Test
    void emptyInputYieldsEmptyList() {
        assertTrue(PortDependentsParser.parse(List.of()).isEmpty());
        assertTrue(PortDependentsParser.parse(null).isEmpty());
    }
}
