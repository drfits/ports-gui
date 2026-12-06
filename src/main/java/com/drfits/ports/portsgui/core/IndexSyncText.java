package com.drfits.ports.portsgui.core;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Objects;

/**
 * Pure presentation model for the footer index indicator: compact relative label, exact
 * localized tooltip and the stale flag that turns the label into a Check for Updates link.
 */
public record IndexSyncText(String label, String tooltip, boolean outdated) {

    public static final Duration OUTDATED_AFTER = Duration.ofDays(3);

    public static IndexSyncText render(Instant stamp, Instant now, Messages messages, Locale locale) {
        Objects.requireNonNull(messages, "messages");
        Locale active = locale == null ? Locale.ENGLISH : locale;
        if (stamp == null) {
            return new IndexSyncText(messages.t("shell.indexUnknown"),
                    messages.t("shell.indexUnknownTooltip"), false);
        }
        Instant current = now == null ? Instant.now() : now;
        long seconds = Math.max(0, Duration.between(stamp, current).getSeconds());
        boolean outdated = isOutdated(stamp, current);
        String relative = relative(seconds, messages);
        String label = outdated
                ? messages.t("shell.indexOutdated", seconds / 86_400)
                : messages.t("shell.indexSynced", relative);
        return new IndexSyncText(label, messages.t("shell.indexTooltip",
                exactStamp(stamp, active)), outdated);
    }

    /**
     * Shared three-day stale rule: the footer marker, the Port index fact and the Guard summary all
     * use this so a two-day-old index never reads current in one place and stale in another.
     */
    public static boolean isOutdated(Instant stamp, Instant now) {
        if (stamp == null || now == null) {
            return false;
        }
        return Duration.between(stamp, now).getSeconds() > OUTDATED_AFTER.getSeconds();
    }

    /**
     * The single locale-formatted timestamp shape used by the footer tooltip and by other exact
     * time surfaces such as the sync consent dialog; never a raw ISO string.
     */
    public static String exactStamp(Instant stamp, Locale locale) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale == null ? Locale.ENGLISH : locale)
                .withZone(ZoneId.systemDefault())
                .format(stamp);
    }

    private static String relative(long seconds, Messages messages) {
        if (seconds < 60) {
            return messages.t("shell.indexRelativeJustNow");
        }
        if (seconds < 3_600) {
            return messages.t("shell.indexRelativeMinutes", seconds / 60);
        }
        if (seconds < 86_400) {
            return messages.t("shell.indexRelativeHours", seconds / 3_600);
        }
        return messages.t("shell.indexRelativeDays", seconds / 86_400);
    }
}
