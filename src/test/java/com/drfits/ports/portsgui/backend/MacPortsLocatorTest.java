package com.drfits.ports.portsgui.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledOnOs({OS.MAC, OS.LINUX})
class MacPortsLocatorTest {

    @TempDir
    Path tempDir;

    @Test
    void findsPortOnPath() throws Exception {
        Path port = tempDir.resolve("port");
        Files.writeString(port, "#!/bin/sh\n");
        assertTrue(port.toFile().setExecutable(true));

        Optional<Path> located = new MacPortsLocator(
                Map.of("PATH", tempDir.toString()), java.util.List.of()).locate();

        assertEquals(Optional.of(port), located);
    }

    @Test
    void ignoresNonExecutableAndMissingCandidates() throws Exception {
        Path port = tempDir.resolve("port");
        Files.writeString(port, "not executable");
        assertTrue(port.toFile().setExecutable(false));

        Optional<Path> located = new MacPortsLocator(
                Map.of("PATH", tempDir + ":/nonexistent/bin"), java.util.List.of()).locate();

        assertTrue(located.isEmpty(), "non-executable file must not be selected");
    }
}
