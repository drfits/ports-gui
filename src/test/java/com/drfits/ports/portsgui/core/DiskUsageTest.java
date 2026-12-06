package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiskUsageTest {

    @Test
    void nullBuildListBecomesEmptyAndIsDefensivelyCopied() {
        List<InactiveBuild> mutable = new ArrayList<>();
        mutable.add(new InactiveBuild("aom", "3.15.1_0", 10));

        DiskUsage usage = new DiskUsage(100, 10, 20, 1, 3, mutable, true);
        mutable.clear();

        assertEquals(1, usage.inactiveBuilds().size());
        assertThrows(UnsupportedOperationException.class,
                () -> usage.inactiveBuilds().add(new InactiveBuild("zlib", "1.3.1_0", 1)));
        assertEquals(List.of(), new DiskUsage(100, 10, 20, 1, 3, null, true).inactiveBuilds());
    }

    @Test
    void negativeCountsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(-1, 0, 0, 0, 0, List.of(), true));
        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(0, -1, 0, 0, 0, List.of(), true));
        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(0, 0, -1, 0, 0, List.of(), true));
        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(0, 0, 0, -1, 0, List.of(), true));
        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(0, 0, 0, 0, -1, List.of(), true));
    }

    @Test
    void moreThanTheRetainedRowCapIsRejected() {
        List<InactiveBuild> rows = new ArrayList<>();
        for (int i = 0; i <= DiskUsage.MAX_INACTIVE_BUILDS; i++) {
            rows.add(new InactiveBuild("p" + i, "1.0_0", 1));
        }

        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(0, 0, 0, rows.size(), 0, rows, true));
    }

    @Test
    void softwareSizesAreDefensivelyCopiedAndLookupIsOptional() {
        Map<String, Long> sizes = new HashMap<>();
        sizes.put("zlib", 40L);
        DiskUsage usage = new DiskUsage(100, 0, 0, 0, 0, List.of(), sizes, true);
        sizes.put("aom", 1L);

        assertEquals(40, usage.softwareBytes("zlib").orElseThrow());
        assertEquals(Map.of("zlib", 40L), usage.softwareBytesByPort());
        assertTrue(usage.softwareBytes("aom").isEmpty());
        assertTrue(usage.softwareBytes(null).isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> usage.softwareBytesByPort().put("aom", 1L));
    }

    @Test
    void softwareSizeMapIsBoundedAndRejectsBadEntries() {
        Map<String, Long> tooMany = new HashMap<>();
        for (int i = 0; i <= DiskUsage.MAX_SOFTWARE_PORT_SIZES; i++) {
            tooMany.put("p" + i, 1L);
        }
        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(0, 0, 0, 0, 0, List.of(), tooMany, true));
        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(0, 0, 0, 0, 0, List.of(), Map.of("p", -1L), true));
        assertThrows(IllegalArgumentException.class,
                () -> new DiskUsage(0, 0, 0, 0, 0, List.of(), Map.of(" ", 1L), true));
    }

    @Test
    void reclaimableBytesAddsInactiveArchivesAndDistfiles() {
        DiskUsage usage = new DiskUsage(100, 40, 60, 1, 2, List.of(), true);

        assertEquals(100, usage.reclaimableBytes());
        assertTrue(usage.hasReclaimable());
        assertFalse(new DiskUsage(0, 0, 0, 0, 0, List.of(), true).hasReclaimable());
    }
}
