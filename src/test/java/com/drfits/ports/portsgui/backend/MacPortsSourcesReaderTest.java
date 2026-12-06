package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.MacPortsSources;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacPortsSourcesReaderTest {

    @TempDir
    Path dir;

    private final MacPortsSourcesReader reader = new MacPortsSourcesReader();

    @Test
    void readsEnabledSourcesOnly() throws Exception {
        Path conf = dir.resolve("sources.conf");
        Files.writeString(conf, """
                # MacPorts sources
                rsync://rsync.macports.org/macports/release/tarballs/ports.tar [default]

                file:///Users/me/myports # overlay
                """);

        MacPortsSources sources = reader.read(conf);

        assertTrue(sources.readable());
        assertEquals(2, sources.entries().size());
        assertEquals("default", sources.entries().get(0).options());
        assertEquals("file:///Users/me/myports", sources.entries().get(1).url());
    }

    @Test
    void missingAndOversizedFilesAreExplicitlyUnreadable() throws Exception {
        assertFalse(reader.read(dir.resolve("missing.conf")).readable());
        assertFalse(reader.read(null).readable());

        Path huge = dir.resolve("huge.conf");
        Files.writeString(huge, "x".repeat((int) MacPortsSourcesReader.MAX_BYTES + 1));
        assertFalse(reader.read(huge).readable());
    }

    @Test
    void emptyFileIsReadableWithNoEntries() throws Exception {
        Path conf = Files.createFile(dir.resolve("sources.conf"));
        MacPortsSources sources = reader.read(conf);

        assertTrue(sources.readable());
        assertTrue(sources.entries().isEmpty());
    }
}
