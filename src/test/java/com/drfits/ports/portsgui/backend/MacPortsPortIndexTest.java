package com.drfits.ports.portsgui.backend;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacPortsPortIndexTest {

    @TempDir
    Path temp;

    @Test
    void readsThePreferredStampOffTheCallingThread() throws Exception {
        Path index = temp.resolve("rsync.macports.org/release/tarballs/ports/PortIndex");
        Files.createDirectories(index.getParent());
        Files.writeString(index, "portindex");
        Instant time = Instant.parse("2026-11-20T00:00:00Z");
        Files.setLastModifiedTime(index, FileTime.from(time));

        Optional<Instant> stamp = new MacPortsPortIndex(temp, Runnable::run).newest().get();

        assertEquals(Optional.of(time), stamp);
    }

    @Test
    void missingTreeIsAnEmptyResultNotAFailure() throws Exception {
        Optional<Instant> stamp = new MacPortsPortIndex(temp.resolve("absent"), Runnable::run)
                .newest().get();

        assertTrue(stamp.isEmpty());
    }
}
