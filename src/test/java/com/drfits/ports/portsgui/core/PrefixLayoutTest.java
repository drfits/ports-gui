package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrefixLayoutTest {

    @Test
    void derivesAllDirectoriesFromTheDefaultPrefix() {
        PrefixLayout layout = PrefixLayout.fromExecutable(Path.of("/opt/local/bin/port")).orElseThrow();

        assertEquals(Path.of("/opt/local"), layout.prefix());
        assertEquals(Path.of("/opt/local/var/macports"), layout.macPortsRoot());
        assertEquals(Path.of("/opt/local/var/macports/software"), layout.softwareDir());
        assertEquals(Path.of("/opt/local/var/macports/distfiles"), layout.distfilesDir());
    }

    @Test
    void derivesPrefixFromAnyBinPortPath() {
        PrefixLayout layout = PrefixLayout.fromExecutable(Path.of("/usr/local/bin/port")).orElseThrow();

        assertEquals(Path.of("/usr/local"), layout.prefix());
        assertEquals(Path.of("/usr/local/var/macports"), layout.macPortsRoot());
    }

    @Test
    void rejectsRelativePaths() {
        assertTrue(PrefixLayout.fromExecutable(Path.of("bin/port")).isEmpty());
    }

    @Test
    void rejectsAFileNameOtherThanPort() {
        assertTrue(PrefixLayout.fromExecutable(Path.of("/opt/local/bin/macports")).isEmpty());
    }

    @Test
    void rejectsAParentOtherThanBin() {
        assertTrue(PrefixLayout.fromExecutable(Path.of("/opt/local/libexec/port")).isEmpty());
        assertTrue(PrefixLayout.fromExecutable(Path.of("/opt/local/port")).isEmpty());
    }

    @Test
    void rejectsNullAndRootLevelExecutables() {
        assertTrue(PrefixLayout.fromExecutable(null).isEmpty());
        assertTrue(PrefixLayout.fromExecutable(Path.of("/bin/port")).isEmpty());
    }

    @Test
    void shapeOnlyNeverProvesExistence() {
        Optional<PrefixLayout> layout =
                PrefixLayout.fromExecutable(Path.of("/nonexistent-prefix/bin/port"));

        assertTrue(layout.isPresent());
        assertEquals(Path.of("/nonexistent-prefix"), layout.get().prefix());
    }
}
