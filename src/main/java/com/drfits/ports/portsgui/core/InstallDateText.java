package com.drfits.ports.portsgui.core;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Objects;

/**
 * Pure presentation for installation dates: the localized medium date shown on screen and the
 * full localized date and time shown in tooltips. No JavaFX, no static formatter cache: a
 * formatter is cheap and the caller's locale must win on every render.
 */
public final class InstallDateText {

    private InstallDateText() {
    }

    /** Localized medium date, or the localized explicit unknown value for a null timestamp. */
    public static String date(Instant installedAt, Messages messages, Locale locale) {
        Objects.requireNonNull(messages, "messages");
        if (installedAt == null) {
            return messages.t("date.unknown");
        }
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(active(locale))
                .withZone(ZoneId.systemDefault())
                .format(installedAt);
    }

    /** Full localized date and time for a tooltip; {@code null} when the timestamp is unknown. */
    public static String tooltip(Instant installedAt, Locale locale) {
        if (installedAt == null) {
            return null;
        }
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.SHORT)
                .withLocale(active(locale))
                .withZone(ZoneId.systemDefault())
                .format(installedAt);
    }

    private static Locale active(Locale locale) {
        return locale == null ? Locale.ENGLISH : locale;
    }
}
