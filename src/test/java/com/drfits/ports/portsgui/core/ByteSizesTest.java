package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ByteSizesTest {

    private static final long KB = 1024;
    private static final long MB = KB * 1024;
    private static final long GB = MB * 1024;
    private static final long TB = GB * 1024;

    @Test
    void nonPositiveSizesAreZeroBytes() {
        assertEquals("0 B", ByteSizes.format(0, 1));
        assertEquals("0 B", ByteSizes.format(-5, 1));
    }

    @Test
    void usesBinaryUnits() {
        assertEquals("1023 B", ByteSizes.format(KB - 1, 0));
        assertEquals("1.0 KB", ByteSizes.format(KB, 1));
        assertEquals("1.0 MB", ByteSizes.format(MB, 1));
        assertEquals("1.0 GB", ByteSizes.format(GB, 1));
        assertEquals("1.0 TB", ByteSizes.format(TB, 1));
    }

    @Test
    void formatsFooterAndCleanPrecision() {
        assertEquals("4.5 GB", ByteSizes.format(4_831_838_208L, 1));
        assertEquals("1.20 GB", ByteSizes.format(1_288_490_189L, 2));
        assertEquals("2.20 GB", ByteSizes.format(2_362_232_013L, 2));
        assertEquals("812 MB", ByteSizes.format(812 * MB, 0));
    }

    @Test
    void compactScaleUsesOnePrecisionRulePerUnit() {
        assertEquals("0 B", ByteSizes.formatCompact(0));
        assertEquals("1023 B", ByteSizes.formatCompact(KB - 1));
        assertEquals("1 KB", ByteSizes.formatCompact(KB));
        assertEquals("1.5 MB", ByteSizes.formatCompact(MB + MB / 2));
        assertEquals("1.20 GB", ByteSizes.formatCompact(1_288_490_189L));
        assertEquals("709.6 MB", ByteSizes.formatCompact(744_069_120L));
    }

    @Test
    void clampsDecimalCount() {
        assertEquals("1.500 KB", ByteSizes.format(1536, 3));
        assertEquals("1.500 KB", ByteSizes.format(1536, 9));
        assertEquals("2 KB", ByteSizes.format(1536, -1));
    }

    @Test
    void usesRootLocaleDecimalPoint() {
        assertEquals("1.5 GB", ByteSizes.format(GB + GB / 2, 1));
    }
}
