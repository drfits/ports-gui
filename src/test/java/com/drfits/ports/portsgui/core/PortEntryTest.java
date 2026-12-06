package com.drfits.ports.portsgui.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PortEntryTest {

    @Test
    void splitsBaseVersionFromVariants() {
        PortEntry entry = new PortEntry("python314", "3.14.0_1+universal", true);

        assertEquals("3.14.0_1", entry.baseVersion());
        assertEquals("+universal", entry.variants());
    }

    @Test
    void entryWithoutVariantsHasEmptySuffix() {
        PortEntry entry = new PortEntry("zlib", "1.3.1_0", true);

        assertEquals("1.3.1_0", entry.baseVersion());
        assertEquals("", entry.variants());
    }

    @Test
    void multipleVariantsAreKeptVerbatim() {
        PortEntry entry = new PortEntry("gcc14", "14.2.0_0+nonfree+gpl3", false);

        assertEquals("14.2.0_0", entry.baseVersion());
        assertEquals("+nonfree+gpl3", entry.variants());
    }

    @Test
    void blankNameOrVersionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PortEntry(" ", "1.0_0", true));
        assertThrows(IllegalArgumentException.class, () -> new PortEntry("zlib", "", true));
    }
}
