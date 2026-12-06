package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Failing-check aggregation shared by the Guard summary and sidebar badge (#126). */
class GuardWarningsTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    @Test
    void cleanStateHasNoWarnings() {
        GuardWarnings warnings = GuardWarnings.of(false, 0, NOW.minus(Duration.ofHours(1)), NOW, 0);

        assertFalse(warnings.migrationRequired());
        assertFalse(warnings.staleIndex());
        assertEquals(0, warnings.total());
    }

    @Test
    void everyContributorCountsExactlyOne() {
        assertEquals(1, GuardWarnings.of(true, 0, null, NOW, 0).total());
        assertEquals(1, GuardWarnings.of(false, 1, null, NOW, 0).total());
        assertEquals(1, GuardWarnings.of(false, 0, NOW.minus(Duration.ofDays(4)), NOW, 0).total());
        assertEquals(1, GuardWarnings.of(false, 0, null, NOW, 1).total());
    }

    @Test
    void itemCountsNeverInflateTheCheckCount() {
        GuardWarnings all = GuardWarnings.of(true, 26, NOW.minus(Duration.ofDays(7)), NOW, 6);

        assertEquals(4, all.total());
        assertEquals(4, GuardWarnings.of(true, 9_999, NOW.minus(Duration.ofDays(7)), NOW,
                9_999).total());
    }

    @Test
    void indexIsStaleOnlyAfterThreeDays() {
        assertFalse(GuardWarnings.of(false, 0, NOW.minus(Duration.ofDays(3)), NOW, 0).staleIndex());
        assertTrue(GuardWarnings.of(false, 0, NOW.minus(Duration.ofDays(3)).minusSeconds(1),
                NOW, 0).staleIndex());
        assertFalse(GuardWarnings.of(false, 0, null, NOW, 0).staleIndex());
    }

    @Test
    void negativeInputsAreClamped() {
        GuardWarnings warnings = new GuardWarnings(false, -4, false, -9);

        assertEquals(0, warnings.shadowedBinaries());
        assertEquals(0, warnings.brokenLinks());
        assertEquals(0, warnings.total());
    }
}
