package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.DirectorySizes;
import com.drfits.ports.portsgui.core.NioDirectorySizes;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DuDirectorySizesTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @TempDir
    Path temp;

    private final DirectorySizes sizes = new DuDirectorySizes(new NioDirectorySizes());

    @Test
    void archiveSizesMatchDu() throws IOException {
        Assumptions.assumeTrue(duAvailable(), "requires du");
        Path software = Files.createDirectories(temp.resolve("software"));
        Path archive = Files.createDirectories(
                software.resolve("zlib").resolve("zlib-1.3.1_0.darwin_23.arm64"));
        Files.write(archive.resolve("file"), new byte[100]);

        DirectorySizes.Result result = sizes.measure(software, 2, 400_000, TIMEOUT);

        assertTrue(result.complete());
        assertEquals(duBytes(archive), result.bytes(archive));
        assertEquals(duBytes(software), result.bytes(software),
                "depth-2 measurement must expose the whole-tree total");
        assertTrue(result.bytes(archive) > 0);
    }

    @Test
    void depthZeroReturnsTheRootTotal() throws IOException {
        Assumptions.assumeTrue(duAvailable(), "requires du");
        Path distfiles = Files.createDirectories(temp.resolve("distfiles").resolve("zlib"));
        Files.write(distfiles.resolve("one.tar.gz"), new byte[200]);
        Files.write(distfiles.resolve("two.patch"), new byte[50]);
        Path root = distfiles.getParent();

        DirectorySizes.Result result = sizes.measure(root, 0, 400_000, TIMEOUT);

        assertTrue(result.complete());
        assertEquals(duBytes(root), result.bytes(root));
    }

    @Test
    void entryCapMarksTheResultIncomplete() throws IOException {
        Assumptions.assumeTrue(duAvailable(), "requires du");
        Path software = Files.createDirectories(temp.resolve("software"));
        Files.createDirectories(software.resolve("aom").resolve("aom-3.15.3_0.darwin_25.arm64"));
        Files.createDirectories(software.resolve("aom").resolve("aom-3.15.1_0.darwin_25.arm64"));

        DirectorySizes.Result result = sizes.measure(software, 2, 1, TIMEOUT);

        assertFalse(result.complete());
    }

    @Test
    void zeroTimeoutMarksTheResultIncompleteAndDoesNotThrow() throws IOException {
        Assumptions.assumeTrue(duAvailable(), "requires du");
        Path software = Files.createDirectories(temp.resolve("software"));
        Files.createDirectories(software.resolve("zlib").resolve("zlib-1.3.1_0.darwin_23.arm64"));

        DirectorySizes.Result result = sizes.measure(software, 2, 400_000, Duration.ZERO);

        assertFalse(result.complete());
    }

    private static boolean duAvailable() {
        return Files.isExecutable(Path.of("/usr/bin/du")) || Files.isExecutable(Path.of("/bin/du"));
    }

    private static long duBytes(Path directory) throws IOException {
        Process process = new ProcessBuilder("du", "-sk", directory.toString()).start();
        try (BufferedReader out = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line = out.readLine();
            process.waitFor();
            int separator = line.indexOf('\t');
            if (separator < 0) {
                separator = line.indexOf(' ');
            }
            return Long.parseLong(line.substring(0, separator).strip()) * 1024L;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while waiting for du", e);
        } finally {
            process.destroy();
        }
    }
}
