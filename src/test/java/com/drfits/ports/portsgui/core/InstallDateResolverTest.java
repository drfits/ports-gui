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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallDateResolverTest {

    private static final Instant FIRST = Instant.parse("2024-01-02T10:00:00Z");
    private static final Instant SECOND = Instant.parse("2024-02-03T11:00:00Z");
    private static final Instant THIRD = Instant.parse("2024-03-04T12:00:00Z");

    @TempDir
    Path temp;

    @Test
    void newestArchiveForTheExactVersionWins() throws IOException {
        Path software = Files.createDirectories(temp.resolve("software"));
        Path port = Files.createDirectories(software.resolve("zlib"));
        touch(Files.writeString(port.resolve("zlib-1.3.1_0.tbz2"), "x"), FIRST);
        touch(Files.writeString(port.resolve("zlib-1.3.1_0.txz"), "x"), SECOND);
        touch(Files.writeString(port.resolve("zlib-1.3.2_0.tbz2"), "x"), THIRD);

        assertEquals(Optional.of(SECOND),
                InstallDateResolver.of(software).installedAt("zlib", "1.3.1_0"));
    }

    @Test
    void tgzArchivesAreAccepted() throws IOException {
        Path software = Files.createDirectories(temp.resolve("software"));
        Path port = Files.createDirectories(software.resolve("pkgconfig"));
        touch(Files.writeString(port.resolve("pkgconfig-0.29.2_0.tgz"), "x"), SECOND);

        assertEquals(Optional.of(SECOND),
                InstallDateResolver.of(software).installedAt("pkgconfig", "0.29.2_0"));
    }

    @Test
    void variantOrderMismatchFallsBackToTheBaseVersion() throws IOException {
        Path software = Files.createDirectories(temp.resolve("software"));
        Path port = Files.createDirectories(software.resolve("python314"));
        touch(Files.writeString(port.resolve("python314-3.14.0_1+debug+universal.txz"), "x"), THIRD);

        assertEquals(Optional.of(THIRD), InstallDateResolver.of(software)
                .installedAt("python314", "3.14.0_1+universal+debug"));
    }

    @Test
    void directoryMtimeIsTheFallbackWhenNoArchiveMatches() throws IOException {
        Path software = Files.createDirectories(temp.resolve("software"));
        Path port = Files.createDirectories(software.resolve("zlib"));
        touch(Files.writeString(port.resolve("zlib-9.9.9_0.tbz2"), "x"), FIRST);
        touch(port, SECOND);

        assertEquals(Optional.of(SECOND),
                InstallDateResolver.of(software).installedAt("zlib", "1.3.1_0"));
    }

    @Test
    void missingDirectoryAndMissingPortsAreUnknown() throws IOException {
        Path software = Files.createDirectories(temp.resolve("software"));
        InstallDateResolver resolver = InstallDateResolver.of(software);

        assertTrue(resolver.installedAt("zlib", "1.3.1_0").isEmpty());
        assertTrue(resolver.installedAt("", "1.3.1_0").isEmpty());
        assertTrue(resolver.installedAt("zlib", " ").isEmpty());
        assertFalse(InstallDateResolver.unavailable().installedAt("zlib", "1.3.1_0").isPresent());
    }

    @Test
    void originIsArchiveOnlyWhenABuildArchiveExists() throws IOException {
        Path software = Files.createDirectories(temp.resolve("software"));
        Path port = Files.createDirectories(software.resolve("zlib"));
        touch(Files.writeString(port.resolve("zlib-1.3.1_0.tbz2"), "x"), FIRST);
        Path sourcePort = Files.createDirectories(software.resolve("libpng"));
        touch(Files.writeString(sourcePort.resolve("libpng-1.6.43_0.txt"), "x"), FIRST);
        InstallDateResolver resolver = InstallDateResolver.of(software);

        assertEquals(Optional.of(InstallDateResolver.Origin.ARCHIVE),
                resolver.origin("zlib", "1.3.1_0"));
        assertEquals(Optional.of(InstallDateResolver.Origin.SOURCE),
                resolver.origin("libpng", "1.6.43_0"));
        assertTrue(resolver.origin("missing", "1_0").isEmpty());
        assertTrue(InstallDateResolver.unavailable().origin("zlib", "1.3.1_0").isEmpty());
    }

    @Test
    void namesThatEscapeTheSoftwareRootAreRejected() throws IOException {
        Path software = Files.createDirectories(temp.resolve("software"));
        Path outside = Files.createDirectories(temp.resolve("outside"));
        touch(Files.writeString(outside.resolve("etc-1_0.tbz2"), "x"), THIRD);
        InstallDateResolver resolver = InstallDateResolver.of(software);

        assertTrue(resolver.installedAt("../outside", "1_0").isEmpty());
        assertTrue(resolver.installedAt("..", "1_0").isEmpty());
        assertTrue(resolver.installedAt("a/b", "1_0").isEmpty());
    }

    @Test
    void nonArchivesAreIgnored() throws IOException {
        Path software = Files.createDirectories(temp.resolve("software"));
        Path port = Files.createDirectories(software.resolve("zlib"));
        touch(Files.writeString(port.resolve("zlib-1.3.1_0.txt"), "x"), FIRST);
        touch(port, SECOND);

        assertEquals(Optional.of(SECOND),
                InstallDateResolver.of(software).installedAt("zlib", "1.3.1_0"));
    }

    private static void touch(Path path, Instant instant) throws IOException {
        Files.setLastModifiedTime(path, FileTime.from(instant));
    }
}
