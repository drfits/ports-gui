package com.drfits.ports.portsgui.core;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Wall-clock label for the last successful installed-ports refresh. Fixed 24-hour shape in the
 * user's zone; the localized prefix comes from {@code shell.lastRefreshed}, never from the
 * formatter, so every locale shows the same time text.
 */
public final class RefreshStamp {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);

    private RefreshStamp() {
    }

    /** {@code HH:mm:ss} in {@code zone}; null instant renders an empty string. */
    public static String format(Instant instant, ZoneId zone) {
        if (instant == null) {
            return "";
        }
        ZoneId active = zone == null ? ZoneId.systemDefault() : zone;
        return TIME.withZone(active).format(instant);
    }
}
