package com.drfits.ports.portsgui.ui.operation;

import java.util.Locale;

/**
 * Pure elapsed formatting for the operation sheet: {@code m:ss} while the run ticks and the
 * shipped one-decimal seconds once it finishes. Both are locale-independent so a locale switch
 * never rewrites a live clock. No JavaFX types, so it is unit-tested without a display.
 */
public final class OperationSheetFormat {

    private OperationSheetFormat() {
    }

    /** Ticking form: {@code 0 → 0:00}, {@code 12 s → 0:12}, {@code 50:12 → 50:12}. */
    public static String running(long nanos) {
        long total = Math.max(0L, nanos) / 1_000_000_000L;
        return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60);
    }

    /** Frozen form after completion: one decimal, {@code 18.4s}. */
    public static String finished(long nanos) {
        return String.format(Locale.ROOT, "%.1fs", Math.max(0L, nanos) / 1_000_000_000.0);
    }
}
