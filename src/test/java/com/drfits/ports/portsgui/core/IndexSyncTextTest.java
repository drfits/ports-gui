package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndexSyncTextTest {

    private static final Instant STAMP = Instant.parse("2026-11-26T10:00:00Z");
    private static final Messages MESSAGES = Messages.english();

    @Test
    void freshIndexUsesCompactRelativeLabelAndExactTooltip() {
        IndexSyncText view = render(STAMP.plus(Duration.ofSeconds(30)));

        assertEquals("Index synced: just now", view.label());
        assertFalse(view.outdated());
        assertEquals("PortIndex last updated: " + exact(), view.tooltip());
    }

    @Test
    void relativeBucketsUseMinutesHoursAndDays() {
        assertEquals("Index synced: 5 min ago",
                render(STAMP.plus(Duration.ofMinutes(5))).label());
        assertEquals("Index synced: 2 h ago",
                render(STAMP.plus(Duration.ofHours(2))).label());
        assertEquals("Index synced: 2 d ago",
                render(STAMP.plus(Duration.ofDays(2))).label());
    }

    @Test
    void exactlyThreeDaysIsStillFreshButOneSecondMoreIsOutdated() {
        IndexSyncText boundary = render(STAMP.plus(Duration.ofDays(3)));
        assertFalse(boundary.outdated());

        IndexSyncText stale = render(STAMP.plus(Duration.ofDays(3)).plusSeconds(1));
        assertTrue(stale.outdated());
        assertEquals("Index outdated (3d ago) • Check for updates", stale.label());
    }

    @Test
    void unknownStampNeverFakesADate() {
        IndexSyncText view = IndexSyncText.render(null, STAMP, MESSAGES, Locale.ENGLISH);

        assertEquals("Index synced: unknown", view.label());
        assertEquals("PortIndex timestamp is unavailable.", view.tooltip());
        assertFalse(view.outdated());
    }

    @Test
    void futureTimestampClampsToJustNow() {
        IndexSyncText view = render(STAMP.minus(Duration.ofHours(1)));

        assertEquals("Index synced: just now", view.label());
        assertFalse(view.outdated());
    }

    private static IndexSyncText render(Instant now) {
        return IndexSyncText.render(STAMP, now, MESSAGES, Locale.ENGLISH);
    }

    private static String exact() {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(Locale.ENGLISH)
                .withZone(ZoneId.systemDefault())
                .format(STAMP);
    }
}
