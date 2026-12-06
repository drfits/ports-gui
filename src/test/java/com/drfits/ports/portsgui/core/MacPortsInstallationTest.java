package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacPortsInstallationTest {

    @TempDir
    Path dir;

    @Test
    void withoutAnOverrideDetectionIsUsed() {
        Path detected = dir.resolve("bin").resolve("port");
        MacPortsInstallation installation =
                MacPortsInstallation.resolve(Optional.of(detected), null);

        assertEquals(Optional.of(detected), installation.effective());
        assertTrue(installation.configured().isEmpty());
        assertFalse(installation.overrideRejected());
    }

    @Test
    void relativeOverrideIsIgnored() {
        MacPortsInstallation installation =
                MacPortsInstallation.resolve(Optional.empty(), "bin/port");

        assertTrue(installation.configured().isEmpty());
        assertTrue(installation.effective().isEmpty());
        assertFalse(installation.overrideRejected());
    }

    @Test
    void missingOverrideFallsBackToDetection() {
        Path detected = dir.resolve("bin").resolve("port");
        Path missing = dir.resolve("custom").resolve("port");
        MacPortsInstallation installation =
                MacPortsInstallation.resolve(Optional.of(detected), missing.toString());

        assertEquals(Optional.of(missing), installation.configured());
        assertEquals(Optional.of(detected), installation.effective());
        assertTrue(installation.overrideRejected());
    }

    @Test
    @EnabledOnOs({OS.MAC, OS.LINUX})
    void runnableOverrideWins() throws Exception {
        Path custom = Files.createFile(dir.resolve("port"));
        assertTrue(custom.toFile().setExecutable(true));
        Path detected = dir.resolve("detected").resolve("port");
        MacPortsInstallation installation =
                MacPortsInstallation.resolve(Optional.of(detected), custom.toString());

        assertEquals(Optional.of(custom), installation.effective());
        assertFalse(installation.overrideRejected());
    }
}
