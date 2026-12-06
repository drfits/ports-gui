package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CleanPreviewTextTest {

    private static final Messages ENGLISH = Messages.english();

    @Test
    void buildRowJoinsPortVersionAndSizeInTwoParts() {
        InactiveBuild build = new InactiveBuild("ffmpeg", "7.1_0", 412L * 1024 * 1024);

        assertEquals("ffmpeg @7.1_0", CleanPreviewText.buildRowName(build, ENGLISH));
        assertEquals("412.0 MB", CleanPreviewText.buildRowSize(build));
    }

    @Test
    void filesArePluralizedForOneAndMany() {
        assertEquals("1 file", CleanPreviewText.files(1, ENGLISH));
        assertEquals("3 files", CleanPreviewText.files(3, ENGLISH));
    }

    @Test
    void distfilesPathKeepsThePhraseAndTheShippedDirectory() {
        assertEquals("1 file in /opt/local/var/macports/distfiles",
                CleanPreviewText.distfilesPath(1, ENGLISH));
        assertEquals("42 files in /opt/local/var/macports/distfiles",
                CleanPreviewText.distfilesPath(42, ENGLISH));
    }
}
