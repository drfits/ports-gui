package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RefreshStampTest {

    private final Locale defaultLocale = Locale.getDefault();

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(defaultLocale);
    }

    @Test
    void nullInstantRendersEmpty() {
        assertEquals("", RefreshStamp.format(null, ZoneId.of("UTC")));
    }

    @Test
    void formatsWallClockTimeInTheGivenZone() {
        Instant instant = Instant.parse("2026-11-27T23:32:43Z");

        assertEquals("23:32:43", RefreshStamp.format(instant, ZoneId.of("UTC")));
        assertEquals("08:32:43", RefreshStamp.format(instant, ZoneId.of("Asia/Tokyo")));
        assertEquals("15:32:43", RefreshStamp.format(instant, ZoneId.of("America/Los_Angeles")));
    }

    @Test
    void nullZoneFallsBackToTheSystemZone() {
        Instant instant = Instant.parse("2026-11-27T23:32:43Z");

        assertEquals(RefreshStamp.format(instant, ZoneId.systemDefault()),
                RefreshStamp.format(instant, null));
    }

    @Test
    void outputDoesNotDependOnTheDefaultLocale() {
        Instant instant = Instant.parse("2026-11-27T23:32:43Z");
        ZoneId zone = ZoneId.of("UTC");

        Locale.setDefault(Locale.GERMANY);
        String german = RefreshStamp.format(instant, zone);
        Locale.setDefault(Locale.JAPAN);
        String japanese = RefreshStamp.format(instant, zone);

        assertEquals("23:32:43", german);
        assertEquals(german, japanese);
    }
}
