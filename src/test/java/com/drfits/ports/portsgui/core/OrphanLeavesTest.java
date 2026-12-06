package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrphanLeavesTest {

    @Test
    void requestedLeafIsExcludedAndUninstalledLeafIsIgnored() {
        OrphanLeaves.Preview preview = OrphanLeaves.select(
                Set.of("libpng", "zlib", "missing"),
                Set.of("libpng", "zlib"),
                Set.of("zlib"));

        assertEquals(java.util.List.of("libpng"), preview.names());
        assertEquals(1, preview.total());
    }

    @Test
    void namesAreSortedAndBlankEntriesDropped() {
        OrphanLeaves.Preview preview = OrphanLeaves.select(
                new LinkedHashSet<>(java.util.Arrays.asList("zlib", " ", null, "aom")),
                Set.of("zlib", "aom"),
                Set.of());

        assertEquals(java.util.List.of("aom", "zlib"), preview.names());
        assertEquals(2, preview.total());
    }

    @Test
    void capKeepsTheFullTotalForTheMoreLine() {
        Set<String> leaves = new LinkedHashSet<>();
        for (int i = 0; i <= OrphanLeaves.MAX_ORPHANS; i++) {
            leaves.add(String.format("p%03d", i));
        }

        OrphanLeaves.Preview preview = OrphanLeaves.select(leaves, leaves, Set.of());

        assertEquals(OrphanLeaves.MAX_ORPHANS, preview.names().size());
        assertEquals(OrphanLeaves.MAX_ORPHANS + 1, preview.total());
        assertEquals("p000", preview.names().get(0));
        assertEquals("p199", preview.names().get(OrphanLeaves.MAX_ORPHANS - 1));
    }

    @Test
    void sizeSumsKnownLeavesAndFlagsUnknownOnes() {
        OrphanLeaves.Preview preview = new OrphanLeaves.Preview(List.of("aom", "libpng"), 2);

        OrphanLeaves.Size partial = OrphanLeaves.size(preview, Map.of("aom", 10L));
        assertEquals(10, partial.knownBytes());
        assertEquals(1, partial.unknownCount());
        assertEquals(2, partial.total());
        assertTrue(!partial.complete());

        OrphanLeaves.Size full = OrphanLeaves.size(preview, Map.of("aom", 10L, "libpng", 20L));
        assertEquals(30, full.knownBytes());
        assertEquals(0, full.unknownCount());
        assertTrue(full.complete());
    }

    @Test
    void unretainedLeavesCountAsUnknownSize() {
        OrphanLeaves.Size size = OrphanLeaves.size(new OrphanLeaves.Preview(List.of("aom"), 3),
                Map.of("aom", 10L));

        assertEquals(10, size.knownBytes());
        assertEquals(2, size.unknownCount());
        assertEquals(3, size.total());
        assertTrue(!size.complete());
        assertEquals(0, OrphanLeaves.size(null, null).total());
    }

    @Test
    void emptyAndNullInputsYieldNoSection() {
        OrphanLeaves.Preview preview = OrphanLeaves.select(null, null, null);

        assertTrue(preview.names().isEmpty());
        assertEquals(0, preview.total());
    }
}
