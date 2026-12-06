package com.drfits.ports.portsgui.ui.ports;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pure classification of a dependency chip; no toolkit and no filesystem access. */
class DependencyChipStateTest {

    @Test
    void nameInTheInstalledIndexIsInstalled() {
        assertEquals(DependencyChipState.State.INSTALLED,
                DependencyChipState.of("libpng", Set.of("libpng", "zlib")));
    }

    @Test
    void nameOutsideTheIndexIsMissing() {
        assertEquals(DependencyChipState.State.MISSING,
                DependencyChipState.of("libpng", Set.of("zlib")));
    }

    @Test
    void unavailableIndexAndNullNameStayMissing() {
        assertEquals(DependencyChipState.State.MISSING,
                DependencyChipState.of("libpng", null));
        assertEquals(DependencyChipState.State.MISSING,
                DependencyChipState.of(null, Set.of("zlib")));
    }
}
