package com.drfits.ports.portsgui.core;

import java.time.Instant;

/**
 * Pure Guard warning aggregation (#74, #126): the number of failing checks, one per check, for the
 * sidebar badge and the page summary. Derived from the in-memory migration flag, the Homebrew
 * shadowed-binary count, PortIndex staleness and the broken links of the last stored diagnostic
 * run. No JavaFX dependency and no process or filesystem access.
 */
public record GuardWarnings(boolean migrationRequired, long shadowedBinaries,
                            boolean staleIndex, int brokenLinks) {

    /** Hard cap so a corrupt or hostile input can never overflow the badge or the sum. */
    public static final int MAX_CONTRIBUTOR = 9_999;
    /** Number of Guard checks; the failing-check count can never exceed this. */
    public static final int MAX_CHECKS = 4;

    public GuardWarnings {
        shadowedBinaries = clamp(shadowedBinaries);
        brokenLinks = clamp(brokenLinks);
    }

    /**
     * Builds the aggregate from raw inputs. A missing timestamp (unknown or unavailable PortIndex)
     * is never stale, so the Guard view cannot invent a warning.
     */
    public static GuardWarnings of(boolean migrationRequired, long shadowedBinaries,
                                   Instant indexStamp, Instant now, int brokenLinks) {
        return new GuardWarnings(migrationRequired, shadowedBinaries,
                IndexSyncText.isOutdated(indexStamp, now), brokenLinks);
    }

    /**
     * Failing-check count in {@code 0..MAX_CHECKS}: migration required, at least one shadowed
     * binary, a stale index and at least one broken link each contribute exactly one. This is the
     * only source for the Guard summary and the sidebar badge.
     */
    public int total() {
        int checks = (migrationRequired ? 1 : 0)
                + (shadowedBinaries > 0 ? 1 : 0)
                + (staleIndex ? 1 : 0)
                + (brokenLinks > 0 ? 1 : 0);
        return Math.min(MAX_CHECKS, checks);
    }

    private static long clamp(long value) {
        return Math.max(0, Math.min(MAX_CONTRIBUTOR, value));
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(MAX_CONTRIBUTOR, value));
    }
}
