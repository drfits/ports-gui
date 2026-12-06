package com.drfits.ports.portsgui.core;

import java.util.Locale;

/**
 * Binary byte-size formatting for the footer and the Clean button. Fixed locale, fixed units,
 * no {@code NumberFormat} so output never depends on the machine language.
 */
public final class ByteSizes {

    private static final String[] UNITS = {"B", "KB", "MB", "GB", "TB"};
    private static final int STEP = 1024;

    private ByteSizes() {
    }

    /**
     * One precision rule for the Clean sheet: whole B and KB, one decimal for MB, two for GB and TB.
     * Unit selection is identical to {@link #format(long, int)}; non-positive → {@code 0 B}.
     */
    public static String formatCompact(long bytes) {
        if (bytes <= 0) {
            return "0 B";
        }
        double value = bytes;
        int unit = 0;
        while (value >= STEP && unit < UNITS.length - 1) {
            value /= STEP;
            unit++;
        }
        int places = unit <= 1 ? 0 : unit == 2 ? 1 : 2;
        return String.format(Locale.ROOT, "%." + places + "f %s", value, UNITS[unit]);
    }

    /** Formats {@code bytes} with a clamped decimal count ({@code 0..3}); non-positive → {@code 0 B}. */
    public static String format(long bytes, int decimals) {
        if (bytes <= 0) {
            return "0 B";
        }
        int places = Math.max(0, Math.min(3, decimals));
        double value = bytes;
        int unit = 0;
        while (value >= STEP && unit < UNITS.length - 1) {
            value /= STEP;
            unit++;
        }
        return String.format(Locale.ROOT, "%." + places + "f %s", value, UNITS[unit]);
    }
}
