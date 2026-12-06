package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortExecutablesTest {

    @TempDir
    Path dir;

    @Test
    void blankAndRelativePathsAreNotConfigured() {
        assertTrue(PortExecutables.configured(null).isEmpty());
        assertTrue(PortExecutables.configured("  ").isEmpty());
        assertTrue(PortExecutables.configured("bin/port").isEmpty());

        Path absolute = dir.resolve("bin").resolve("port").toAbsolutePath();
        assertEquals(absolute.normalize(),
                PortExecutables.configured(absolute + java.io.File.separator + ".").orElseThrow());
    }

    @Test
    @EnabledOnOs({OS.MAC, OS.LINUX})
    void filesystemStatesShortCircuitBeforeTheProbe() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        PortExecutables.VersionProbe probe = executable -> {
            calls.incrementAndGet();
            return Optional.of("2.12.7");
        };

        Path missing = dir.resolve("missing");
        assertEquals(PortExecutables.State.MISSING,
                PortExecutables.validate(missing, probe).state());

        Path plain = Files.createFile(dir.resolve("plain"));
        plain.toFile().setExecutable(false);
        assertEquals(PortExecutables.State.NOT_EXECUTABLE,
                PortExecutables.validate(plain, probe).state());
        assertEquals(0, calls.get());
    }

    @Test
    @EnabledOnOs({OS.MAC, OS.LINUX})
    void validExecutableCarriesTheProbeVersion() throws Exception {
        Path script = Files.createFile(dir.resolve("port"));
        assertTrue(script.toFile().setExecutable(true));

        PortExecutables.Validation validation = PortExecutables.validate(script,
                executable -> Optional.of(" 2.12.7 "));
        assertTrue(validation.valid());
        assertEquals("2.12.7", validation.version());
    }

    @Test
    @EnabledOnOs({OS.MAC, OS.LINUX})
    void executableWithoutAVersionIsNotAPort() throws Exception {
        Path script = Files.createFile(dir.resolve("port"));
        assertTrue(script.toFile().setExecutable(true));

        PortExecutables.Validation validation = PortExecutables.validate(script,
                executable -> Optional.empty());
        assertEquals(PortExecutables.State.NOT_A_PORT, validation.state());
        assertFalse(validation.valid());
    }

    @Test
    @EnabledOnOs({OS.MAC, OS.LINUX})
    void runnableCheckRejectsDirectoriesAndMissingFiles() throws Exception {
        assertFalse(PortExecutables.isRunnableFile(null));
        assertFalse(PortExecutables.isRunnableFile(dir));
        assertFalse(PortExecutables.isRunnableFile(dir.resolve("missing")));

        Path script = Files.createFile(dir.resolve("port"));
        assertTrue(script.toFile().setExecutable(true));
        assertTrue(PortExecutables.isRunnableFile(script));
    }
}
