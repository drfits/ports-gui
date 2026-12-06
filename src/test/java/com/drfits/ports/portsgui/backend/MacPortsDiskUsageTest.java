package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.DiskUsage;
import com.drfits.ports.portsgui.core.PrefixLayout;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacPortsDiskUsageTest {

    @TempDir
    Path temp;

    @Test
    void resolvesLayoutFromATempPrefix() throws IOException {
        Path prefix = temp.resolve("opt");
        Path executable = executable(prefix);

        Optional<PrefixLayout> layout = MacPortsDiskUsage.resolveLayout(executable);

        Path real = prefix.toRealPath();
        assertTrue(layout.isPresent());
        assertEquals(real, layout.get().prefix());
        assertEquals(real.resolve("var/macports"), layout.get().macPortsRoot());
        assertEquals(real.resolve("var/macports/software"), layout.get().softwareDir());
    }

    @Test
    void symlinkedExecutableResolvesTheRealPrefix() throws IOException {
        Path realPrefix = temp.resolve("real");
        Path realExecutable = executable(realPrefix);
        Path aliasPrefix = temp.resolve("alias");
        Path aliasBin = Files.createDirectories(aliasPrefix.resolve("bin"));
        Path alias;
        try {
            alias = Files.createSymbolicLink(aliasBin.resolve("port"), realExecutable);
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.assumeTrue(false, "symlinks are unsupported on this filesystem");
            return;
        }

        Optional<PrefixLayout> layout = MacPortsDiskUsage.resolveLayout(alias);

        assertTrue(layout.isPresent());
        assertEquals(realPrefix.toRealPath(), layout.get().prefix());
    }

    @Test
    void missingMacPortsRootIsUnavailableNotGuessed() throws IOException {
        Path prefix = temp.resolve("bare");
        Path bin = Files.createDirectories(prefix.resolve("bin"));
        Path executable = Files.write(bin.resolve("port"), new byte[0]);

        assertTrue(MacPortsDiskUsage.resolveLayout(executable).isEmpty());
        assertTrue(MacPortsDiskUsage.resolveLayout(null).isEmpty());
    }

    @Test
    void scanRunsOnTheSuppliedExecutor() throws Exception {
        Path prefix = temp.resolve("scan");
        Path executable = executable(prefix);
        PrefixLayout layout = MacPortsDiskUsage.resolveLayout(executable).orElseThrow();

        DiskUsage usage = new MacPortsDiskUsage(layout, Runnable::run)
                .scan(Set.of("zlib@1.3.1_0")).get();

        assertEquals(0, usage.totalArchiveBytes());
        assertTrue(usage.complete());
    }

    @Test
    void unavailablePortReportsItselfAndFailsDefensively() {
        UnavailableDiskUsage port = new UnavailableDiskUsage();

        assertFalse(port.available());
        ExecutionException error = assertThrows(ExecutionException.class,
                () -> port.scan(Set.of()).get());
        assertEquals("Disk usage is unavailable", error.getCause().getMessage());
    }

    private static Path executable(Path prefix) throws IOException {
        Files.createDirectories(prefix.resolve("var/macports"));
        Path bin = Files.createDirectories(prefix.resolve("bin"));
        return Files.write(bin.resolve("port"), new byte[0]);
    }
}
