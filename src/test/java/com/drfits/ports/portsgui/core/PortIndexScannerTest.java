package com.drfits.ports.portsgui.core;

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

class PortIndexScannerTest {

    private static final Instant OLD = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant NEWER = Instant.parse("2026-11-20T00:00:00Z");

    @TempDir
    Path temp;

    @Test
    void prefersRsyncTarballsPortIndexOverANewerDiscovery() throws IOException {
        Path preferred = write("rsync.macports.org/release/tarballs/ports/PortIndex", OLD);
        write("other/PortIndex", NEWER);

        Optional<Instant> stamp = new PortIndexScanner(temp).newest();

        assertEquals(Optional.of(modified(preferred)), stamp);
    }

    @Test
    void walkPrefersTarballsPortsSuffixThenNewest() throws IOException {
        Path preferred = write("example/tarballs/ports/PortIndex", OLD);
        write("example/cache/PortIndex", NEWER);

        assertEquals(Optional.of(modified(preferred)), new PortIndexScanner(temp).newest());

        Files.delete(preferred);
        assertEquals(Optional.of(NEWER), new PortIndexScanner(temp).newest());
    }

    @Test
    void missingRootAndDepthLimitReturnEmpty() throws IOException {
        assertTrue(new PortIndexScanner(temp.resolve("absent")).newest().isEmpty());

        write("a/b/c/d/e/f/PortIndex", NEWER);
        assertTrue(new PortIndexScanner(temp).newest().isEmpty());
    }

    @Test
    void directoryNamedPortIndexIsIgnored() throws IOException {
        Files.createDirectories(temp.resolve("example").resolve("PortIndex"));

        assertTrue(new PortIndexScanner(temp).newest().isEmpty());
    }

    @Test
    void newestStampReportsRsyncTarballSource() throws IOException {
        write("rsync.macports.org/release/tarballs/ports/PortIndex", OLD);
        write("other/PortIndex", NEWER);

        PortIndexStamp stamp = new PortIndexScanner(temp).newestStamp().orElseThrow();

        assertEquals(OLD, stamp.modified());
        assertEquals(PortIndexStamp.Source.RSYNC_TARBALL, stamp.source());
    }

    @Test
    void newestStampReportsSourcesTreeSource() throws IOException {
        write("example/cache/PortIndex", NEWER);

        PortIndexStamp stamp = new PortIndexScanner(temp).newestStamp().orElseThrow();

        assertEquals(NEWER, stamp.modified());
        assertEquals(PortIndexStamp.Source.SOURCES_TREE, stamp.source());
    }

    private Path write(String relative, Instant time) throws IOException {
        Path file = temp.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "portindex");
        Files.setLastModifiedTime(file, FileTime.from(time));
        return file;
    }

    private static Instant modified(Path file) throws IOException {
        return Instant.ofEpochMilli(Files.getLastModifiedTime(file).toMillis());
    }
}
