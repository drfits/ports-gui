package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallDateTextTest {

    private static final Instant STAMP = Instant.parse("2024-05-06T12:30:00Z");
    private static final Messages ENGLISH = Messages.english();
    private static final Messages GERMAN = new Messages(Locale.GERMAN);

    @Test
    void dateUsesTheLocaleMediumStyle() {
        String expected = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(Locale.ENGLISH)
                .withZone(ZoneId.systemDefault())
                .format(STAMP);

        assertEquals(expected, InstallDateText.date(STAMP, ENGLISH, Locale.ENGLISH));
        assertTrue(expected.contains("2024"));
    }

    @Test
    void dateChangesWithTheLocale() {
        String english = InstallDateText.date(STAMP, ENGLISH, Locale.ENGLISH);
        String german = InstallDateText.date(STAMP, GERMAN, Locale.GERMAN);

        assertNotEquals(english, german);
        assertTrue(german.contains("2024"));
    }

    @Test
    void unknownDateIsLocalizedNeverFabricated() {
        assertEquals("Unknown", InstallDateText.date(null, ENGLISH, Locale.ENGLISH));
        assertEquals("Unbekannt", InstallDateText.date(null, GERMAN, Locale.GERMAN));
    }

    @Test
    void tooltipCarriesTheFullLocalizedDateTime() {
        String expected = DateTimeFormatter
                .ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.SHORT)
                .withLocale(Locale.GERMAN)
                .withZone(ZoneId.systemDefault())
                .format(STAMP);

        assertEquals(expected, InstallDateText.tooltip(STAMP, Locale.GERMAN));
        assertFalse(expected.isBlank());
        assertNull(InstallDateText.tooltip(null, Locale.GERMAN));
    }
}
