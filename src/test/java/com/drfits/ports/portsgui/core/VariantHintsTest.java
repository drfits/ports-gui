package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantHintsTest {

    @Test
    void portSpecificHintWinsOverSharedHint() {
        Properties properties = new Properties();
        properties.setProperty("*.nonfree", "Shared non-free hint");
        properties.setProperty("ffmpeg.nonfree", "Proprietary codecs");
        VariantHints hints = VariantHints.of(properties);

        assertEquals(Optional.of("Proprietary codecs"), hints.hint("ffmpeg", "nonfree"));
        assertEquals(Optional.of("Shared non-free hint"), hints.hint("zlib", "nonfree"));
    }

    @Test
    void unknownHintIsEmpty() {
        Properties properties = new Properties();
        properties.setProperty("*.gpl3", "GPL-3");
        VariantHints hints = VariantHints.of(properties);

        assertEquals(Optional.empty(), hints.hint("zlib", "unknown"));
        assertEquals(Optional.empty(), hints.hint(null, null));
        assertEquals(Optional.of("GPL-3"), hints.hint(null, "gpl3"));
    }

    @Test
    void nullPropertiesYieldEmptyLookup() {
        VariantHints hints = VariantHints.of(null);

        assertEquals(Optional.empty(), hints.hint("zlib", "universal"));
    }

    @Test
    void bundledHintsLoadFromUtf8ForTheDefaultLocale() {
        VariantHints hints = VariantHints.load(java.util.Locale.ENGLISH);

        assertTrue(hints.hint("ffmpeg", "nonfree").isPresent());
        assertTrue(hints.hint("zlib", "universal").isPresent());
        assertFalse(hints.isEmpty());
    }

    @Test
    void localizedLookupFallsBackInFourSteps() {
        Properties localized = new Properties();
        localized.setProperty("ffmpeg.nonfree", "lokal ffmpeg");
        localized.setProperty("*.gpl3", "lokal gpl3");
        Properties base = new Properties();
        base.setProperty("ffmpeg.nonfree", "base ffmpeg");
        base.setProperty("zlib.nonfree", "base zlib");
        base.setProperty("*.gpl3", "base gpl3");
        base.setProperty("*.universal", "base universal");
        VariantHints hints = VariantHints.of(localized, base);

        assertEquals(Optional.of("lokal ffmpeg"), hints.hint("ffmpeg", "nonfree"));
        assertEquals(Optional.of("base zlib"), hints.hint("zlib", "nonfree"));
        assertEquals(Optional.of("lokal gpl3"), hints.hint("aom", "gpl3"));
        assertEquals(Optional.of("base universal"), hints.hint("aom", "universal"));
        assertEquals(Optional.empty(), hints.hint("aom", "unknown"));
    }

    @Test
    void loadingAnotherLocaleChangesResolution() {
        VariantHints english = VariantHints.load(java.util.Locale.ENGLISH);
        VariantHints german = VariantHints.load(java.util.Locale.GERMAN);

        assertTrue(english.hint("zlib", "universal").isPresent());
        assertTrue(german.hint("zlib", "universal").isPresent());
        assertNotEquals(english.hint("zlib", "universal"),
                german.hint("zlib", "universal"));
        assertTrue(german.hint("zlib", "universal").orElseThrow().contains("Universal"));
    }
}
