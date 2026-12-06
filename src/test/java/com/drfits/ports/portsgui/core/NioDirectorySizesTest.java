package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NioDirectorySizesTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @TempDir
    Path temp;

    private final DirectorySizes sizes = new NioDirectorySizes();

    @Test
    void emptyTreeStillReportsItsRoot() throws IOException {
        Path root = Files.createDirectories(temp.resolve("empty"));

        DirectorySizes.Result result = sizes.measure(root, 2, 400_000, TIMEOUT);

        assertTrue(result.complete());
        assertTrue(result.bytesByDirectory().containsKey(root));
        assertEquals(0, result.bytes(root));
    }

    @Test
    void entryCapMarksTheMeasurementIncomplete() throws IOException {
        Path root = Files.createDirectories(temp.resolve("software"));
        Files.createDirectories(root.resolve("aom").resolve("aom-3.15.3_0.darwin_25.arm64"));
        Files.createDirectories(root.resolve("aom").resolve("aom-3.15.1_0.darwin_25.arm64"));

        DirectorySizes.Result result = sizes.measure(root, 2, 1, TIMEOUT);

        assertFalse(result.complete());
    }

    @Test
    void zeroTimeoutMarksTheMeasurementIncomplete() throws IOException {
        Path root = Files.createDirectories(temp.resolve("software"));
        Files.createDirectories(root.resolve("zlib").resolve("zlib-1.3.1_0.darwin_23.arm64"));

        DirectorySizes.Result result = sizes.measure(root, 2, 400_000, Duration.ZERO);

        assertFalse(result.complete());
    }

    @Test
    void sumsFilesIntoEveryAncestorUpToDepth() throws IOException {
        Path root = Files.createDirectories(temp.resolve("software"));
        Path archive = Files.createDirectories(
                root.resolve("zlib").resolve("zlib-1.3.1_0.darwin_23.arm64"));
        Files.write(root.resolve("zlib").resolve("packed.tbz2"), new byte[30]);
        Files.write(archive.resolve("file"), new byte[40]);

        DirectorySizes.Result result = sizes.measure(root, 2, 400_000, TIMEOUT);

        assertEquals(70, result.bytes(root));
        assertEquals(40, result.bytes(archive));
        assertEquals(70, result.bytes(root.resolve("zlib")));
    }
}
