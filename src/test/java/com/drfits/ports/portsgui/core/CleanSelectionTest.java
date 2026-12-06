package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CleanSelectionTest {

    private static final long BUILDS = 1_288_490_189L;
    private static final long DISTFILES = 2_362_232_013L;
    private static final long LEAVES = 734_003_200L;

    @Test
    void everyNonEmptyCombinationKeepsItsTotalAndCommandCoherent() {
        assertEquals(BUILDS, new CleanSelection(true, false, false)
                .totalBytes(BUILDS, DISTFILES, LEAVES));
        assertEquals(DISTFILES, new CleanSelection(false, true, false)
                .totalBytes(BUILDS, DISTFILES, LEAVES));
        assertEquals(LEAVES, new CleanSelection(false, false, true)
                .totalBytes(BUILDS, DISTFILES, LEAVES));
        assertEquals(BUILDS + DISTFILES, new CleanSelection(true, true, false)
                .totalBytes(BUILDS, DISTFILES, LEAVES));
        assertEquals(BUILDS + LEAVES, new CleanSelection(true, false, true)
                .totalBytes(BUILDS, DISTFILES, LEAVES));
        assertEquals(DISTFILES + LEAVES, new CleanSelection(false, true, true)
                .totalBytes(BUILDS, DISTFILES, LEAVES));
        assertEquals(BUILDS + DISTFILES + LEAVES, new CleanSelection(true, true, true)
                .totalBytes(BUILDS, DISTFILES, LEAVES));
    }

    @Test
    void eitherReclaimCardRequestsOneAtomicReclaim() {
        assertTrue(new CleanSelection(true, false, false).reclaim());
        assertTrue(new CleanSelection(false, true, false).reclaim());
        assertTrue(new CleanSelection(true, true, false).reclaim());
        assertFalse(new CleanSelection(false, false, true).reclaim());
        assertFalse(new CleanSelection(false, false, false).reclaim());
    }

    @Test
    void leavesAloneStillCountAsASelection() {
        CleanSelection leaves = new CleanSelection(false, false, true);
        assertTrue(leaves.anySelected());
        assertFalse(leaves.reclaim());
    }

    @Test
    void nothingSelectedMeansZeroBytesAndNoAction() {
        CleanSelection none = new CleanSelection(false, false, false);
        assertFalse(none.anySelected());
        assertFalse(none.reclaim());
        assertEquals(0, none.totalBytes(BUILDS, DISTFILES, LEAVES));
    }
}
