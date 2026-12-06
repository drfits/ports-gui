package com.drfits.ports.portsgui.core;

import com.drfits.ports.portsgui.backend.DuDirectorySizes;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiskUsageScannerTest {

    private static final long BLOCK_BYTES = 512L;

    @TempDir
    Path temp;

    @Test
    void activeArchiveCountsAsUsedButNotReclaimable() throws IOException {
        PrefixLayout layout = layout();
        Path archive = archive(layout, "zlib", "zlib-1.3.1_0.darwin_23.arm64");
        write(archive.resolve("file"), 100);
        write(archive.resolve("nested").resolve("other"), 50);

        DiskUsage usage = logicalScanner(layout).scan(Set.of("zlib@1.3.1_0"));

        assertEquals(150, usage.totalArchiveBytes());
        assertEquals(0, usage.inactiveArchiveBytes());
        assertEquals(0, usage.inactiveBuildCount());
        assertTrue(usage.complete());
    }

    @Test
    void softwareSizesAreRetainedPerPortIncludingTheActiveBuild() throws IOException {
        PrefixLayout layout = layout();
        write(archive(layout, "zlib", "zlib-1.3.1_0.darwin_23.arm64").resolve("file"), 30);
        write(archive(layout, "aom", "aom-3.15.1_0.darwin_23.arm64").resolve("file"), 20);

        DiskUsage usage = logicalScanner(layout).scan(Set.of("zlib@1.3.1_0"));

        assertEquals(30, usage.softwareBytes("zlib").orElseThrow());
        assertEquals(20, usage.softwareBytes("aom").orElseThrow());
        assertTrue(usage.softwareBytes("missing").isEmpty());
        assertEquals(50, usage.totalArchiveBytes());
    }

    @Test
    void inactiveVersionIsReclaimable() throws IOException {
        PrefixLayout layout = layout();
        write(archive(layout, "aom", "aom-3.15.3_0.darwin_25.arm64").resolve("file"), 100);
        write(archive(layout, "aom", "aom-3.15.1_0.darwin_25.arm64").resolve("file"), 40);

        DiskUsage usage = logicalScanner(layout).scan(Set.of("aom@3.15.3_0"));

        assertEquals(140, usage.totalArchiveBytes());
        assertEquals(40, usage.inactiveArchiveBytes());
        assertEquals(1, usage.inactiveBuildCount());
    }

    @Test
    void inactiveRowsAreSortedByPortThenVersion() throws IOException {
        PrefixLayout layout = layout();
        write(archive(layout, "zlib", "zlib-1.3.1_0.darwin_25.arm64").resolve("file"), 40);
        write(archive(layout, "aom", "aom-3.15.1_0.darwin_25.arm64").resolve("file"), 100);

        DiskUsage usage = logicalScanner(layout).scan(Set.of());

        assertEquals(List.of(
                new InactiveBuild("aom", "3.15.1_0", 100),
                new InactiveBuild("zlib", "1.3.1_0", 40)), usage.inactiveBuilds());
    }

    @Test
    void inactiveRowsAreCappedWhileTheTotalCountStaysHonest() throws IOException {
        PrefixLayout layout = layout();
        for (int i = 0; i <= DiskUsage.MAX_INACTIVE_BUILDS; i++) {
            String port = String.format("p%03d", i);
            write(archive(layout, port, port + "-1.0_0.darwin_25.arm64").resolve("file"), 1);
        }

        DiskUsage usage = logicalScanner(layout).scan(Set.of());

        assertEquals(DiskUsage.MAX_INACTIVE_BUILDS, usage.inactiveBuilds().size());
        assertEquals(DiskUsage.MAX_INACTIVE_BUILDS + 1, usage.inactiveBuildCount());
        for (int i = 1; i < usage.inactiveBuilds().size(); i++) {
            String previous = usage.inactiveBuilds().get(i - 1).port();
            String current = usage.inactiveBuilds().get(i).port();
            assertTrue(previous.compareTo(current) < 0, previous + " before " + current);
        }
    }

    @Test
    void variantsStayPartOfTheActiveKey() throws IOException {
        PrefixLayout layout = layout();
        write(archive(layout, "python314",
                "python314-3.14.10_0+lto+optimizations.darwin_25.x86_64").resolve("file"), 70);

        DiskUsage active = logicalScanner(layout)
                .scan(Set.of("python314@3.14.10_0+lto+optimizations"));
        DiskUsage other = logicalScanner(layout).scan(Set.of("python314@3.14.10_0"));

        assertEquals(0, active.inactiveArchiveBytes());
        assertEquals(70, other.inactiveArchiveBytes());
    }

    @Test
    void hyphenatedPortNameIsParsedAndPlatformSuffixStripped() throws IOException {
        PrefixLayout layout = layout();
        write(archive(layout, "py39-numpy", "py39-numpy-1.26.4_0.darwin_23.arm64")
                .resolve("file"), 30);

        DiskUsage usage = logicalScanner(layout).scan(Set.of("py39-numpy@1.26.4_0"));

        assertEquals(30, usage.totalArchiveBytes());
        assertEquals(0, usage.inactiveArchiveBytes());
    }

    @Test
    void missingDirectoriesYieldZerosAndNoIncompleteFlag() {
        PrefixLayout layout = PrefixLayout.fromExecutable(temp.resolve("prefix/bin/port"))
                .orElseThrow();

        DiskUsage usage = logicalScanner(layout).scan(Set.of());

        assertEquals(0, usage.totalArchiveBytes());
        assertEquals(0, usage.distfilesBytes());
        assertEquals(0, usage.distfilesFileCount());
        assertTrue(usage.complete());
    }

    @Test
    void unreadableSubdirectoryMarksTheScanIncomplete() throws IOException {
        PrefixLayout layout = layout();
        Path archive = archive(layout, "zlib", "zlib-1.3.1_0.darwin_23.arm64");
        write(archive.resolve("file"), 20);
        Path blocked = Files.createDirectory(archive.resolve("blocked"));
        write(blocked.resolve("hidden"), 10);
        Assumptions.assumeTrue(supportsPosix(temp),
                "requires POSIX permissions and a non-root user");
        Files.setPosixFilePermissions(blocked, PosixFilePermissions.fromString("---------"));
        try {
            DiskUsage usage = logicalScanner(layout).scan(Set.of("zlib@1.3.1_0"));

            assertFalse(usage.complete());
            assertEquals(20, usage.totalArchiveBytes());
        } finally {
            Files.setPosixFilePermissions(blocked, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    @Test
    void symlinksAreNeverFollowed() throws IOException {
        PrefixLayout layout = layout();
        Path archive = archive(layout, "zlib", "zlib-1.3.1_0.darwin_23.arm64");
        write(archive.resolve("file"), 10);
        Path outside = temp.resolve("outside");
        write(outside.resolve("big"), 5_000);
        assertTrue(createSymlink(outside.resolve("big"), archive.resolve("linked")));

        Path externalTree = temp.resolve("external-software");
        write(archive(externalTree, "zlib", "zlib-9.9_9.darwin_23.arm64").resolve("file"), 7_000);
        assertTrue(createSymlink(externalTree, layout.softwareDir().resolve("linked-port")));

        DiskUsage usage = logicalScanner(layout).scan(Set.of("zlib@1.3.1_0"));

        assertEquals(10, usage.totalArchiveBytes());
        assertEquals(0, usage.inactiveArchiveBytes());
    }

    @Test
    void zeroDeadlineWithNoRootEntryIsUnknownNotZeroBytes() throws IOException {
        PrefixLayout layout = layout();
        write(archive(layout, "aom", "aom-3.15.3_0.darwin_25.arm64").resolve("file"), 10);

        DiskUsageScanner scanner = new DiskUsageScanner(layout, new NioDirectorySizes(), 400_000,
                Duration.ZERO, () -> 0L);

        assertThrows(DiskUsageUnavailableException.class, () -> scanner.scan(Set.of()));
    }

    @Test
    void emptySoftwareDirectoryIsZeroNotUnknown() throws IOException {
        PrefixLayout layout = layout();

        DiskUsage usage = logicalScanner(layout).scan(Set.of());

        assertEquals(0, usage.totalArchiveBytes());
        assertTrue(usage.complete());
    }

    @Test
    void incompleteMeasurementWithRootEntryIsALowerBound() throws IOException {
        PrefixLayout layout = layout();
        Path root = layout.softwareDir();
        Path archive = root.resolve("zlib").resolve("zlib-1.3.1_0.darwin_23.arm64");
        DirectorySizes sizes = (measured, depth, maxEntries, timeout) ->
                new DirectorySizes.Result(Map.of(root, 1_000L, archive, 400L), false);

        DiskUsage usage = new DiskUsageScanner(layout, sizes).scan(Set.of());

        assertEquals(1_000, usage.totalArchiveBytes());
        assertEquals(400, usage.inactiveArchiveBytes());
        assertFalse(usage.complete());
    }

    @Test
    void incompleteMeasurementWithoutRootEntryIsUnknown() throws IOException {
        PrefixLayout layout = layout();
        DirectorySizes sizes = (measured, depth, maxEntries, timeout) ->
                new DirectorySizes.Result(Map.of(), false);

        DiskUsageScanner scanner = new DiskUsageScanner(layout, sizes);

        assertThrows(DiskUsageUnavailableException.class, () -> scanner.scan(Set.of()));
    }

    @Test
    void unparseableArchiveCountsTowardTotalOnly() throws IOException {
        PrefixLayout layout = layout();
        write(archive(layout, "zlib", "legacy-bundle").resolve("file"), 40);

        DiskUsage usage = logicalScanner(layout).scan(Set.of("zlib@1.3.1_0"));

        assertEquals(40, usage.totalArchiveBytes());
        assertEquals(0, usage.inactiveArchiveBytes());
        assertEquals(0, usage.inactiveBuildCount());
        assertTrue(usage.complete());
    }

    @Test
    void nestedDistfilesAreSummed() throws IOException {
        PrefixLayout layout = layout();
        write(layout.distfilesDir().resolve("zlib").resolve("source.tar.gz"), 30);
        write(layout.distfilesDir().resolve("zlib").resolve("patch").resolve("fix.diff"), 20);

        DiskUsage usage = logicalScanner(layout).scan(Set.of());

        assertEquals(50, usage.distfilesBytes());
        assertEquals(50, usage.reclaimableBytes());
        assertEquals(2, usage.distfilesFileCount());
    }

    @Test
    void directoriesAndSymlinksAreNotCountedAsDistfiles() throws IOException {
        PrefixLayout layout = layout();
        write(layout.distfilesDir().resolve("zlib").resolve("source.tar.gz"), 30);
        write(layout.distfilesDir().resolve("zlib").resolve("patch").resolve("fix.diff"), 20);
        Path outside = temp.resolve("outside-file");
        write(outside, 5);
        assertTrue(createSymlink(outside, layout.distfilesDir().resolve("linked.tar.gz")));

        DiskUsage usage = logicalScanner(layout).scan(Set.of());

        assertEquals(2, usage.distfilesFileCount());
        assertTrue(usage.complete());
    }

    @Test
    void distfilesCountCapStopsTheWalkAndMarksTheScanIncomplete() throws IOException {
        PrefixLayout layout = layout();
        for (int i = 0; i < 3; i++) {
            write(layout.distfilesDir().resolve("zlib").resolve("file" + i), 1);
        }
        DiskUsageScanner scanner = new DiskUsageScanner(layout, new NioDirectorySizes(), 400_000,
                Duration.ofSeconds(10), () -> 0L, 2);

        DiskUsage usage = scanner.scan(Set.of());

        assertEquals(2, usage.distfilesFileCount());
        assertFalse(usage.complete());
    }

    @Test
    void distfilesDeadlineStopsTheCountWalkWithAPartialCount() throws IOException {
        PrefixLayout layout = PrefixLayout.fromExecutable(temp.resolve("prefix/bin/port"))
                .orElseThrow();
        for (int i = 0; i < 3; i++) {
            write(layout.distfilesDir().resolve("file" + i), 1);
        }
        AtomicInteger calls = new AtomicInteger();
        // Clock calls in order: scan start, distfiles measure, root preVisit, then one per file.
        // The first three stay at 0; from the fourth on the 1 s deadline is long gone.
        LongSupplier clock = () ->
                calls.getAndIncrement() < 3 ? 0L : Duration.ofSeconds(5).toNanos();
        DiskUsageScanner scanner = new DiskUsageScanner(layout, new NioDirectorySizes(), 400_000,
                Duration.ofSeconds(1), clock);

        DiskUsage usage = scanner.scan(Set.of());

        assertEquals(3, usage.distfilesBytes(), "the byte total still saw the whole tree");
        assertEquals(1, usage.distfilesFileCount(), "the count walk stopped one file in");
        assertFalse(usage.complete());
    }

    @Test
    void portLevelFileCountsTowardTotalOnly() throws IOException {
        PrefixLayout layout = layout();
        write(layout.softwareDir().resolve("zlib").resolve("zlib-1.3.1_0.darwin_23.arm64.tbz2"),
                25);

        DiskUsage usage = logicalScanner(layout).scan(Set.of());

        assertEquals(25, usage.totalArchiveBytes(),
                "the packed archive in software/<port>/ is part of du's total");
        assertEquals(0, usage.inactiveArchiveBytes(), "unparseable entries stay total-only");
        assertTrue(usage.complete());
    }

    @Test
    void hardLinkedFilesAreCountedOnceInAllocatedAccounting() throws IOException {
        Assumptions.assumeTrue(duAvailable(), "requires du");
        PrefixLayout layout = layout();
        Path archive = archive(layout, "zlib", "zlib-1.3.1_0.darwin_23.arm64");
        Path file = archive.resolve("file");
        write(file, 4_096);
        Path link = archive.resolve("link");
        Assumptions.assumeTrue(createHardLink(file, link), "requires hardlink support");

        long withLink = allocatedScanner(layout).scan(Set.of("zlib@1.3.1_0"))
                .totalArchiveBytes();
        Files.delete(link);
        long withoutLink = allocatedScanner(layout).scan(Set.of("zlib@1.3.1_0"))
                .totalArchiveBytes();

        assertTrue(withLink > 0, "hardlink must allocate blocks");
        assertEquals(withoutLink, withLink, "one inode, two names must allocate once");
    }

    @Test
    void allocatedAccountingUsesBlocksNotLogicalSize() throws IOException {
        Assumptions.assumeTrue(duAvailable(), "requires du");
        PrefixLayout layout = layout();
        Path file = archive(layout, "zlib", "zlib-1.3.1_0.darwin_23.arm64").resolve("file");
        write(file, 100);

        long allocated = allocatedScanner(layout).scan(Set.of("zlib@1.3.1_0"))
                .totalArchiveBytes();

        assertTrue(allocated > 0, "allocated bytes must be reported");
        assertEquals(0, allocated % BLOCK_BYTES, "allocation is reported in 512-byte blocks");
        assertNotEquals(Files.size(file), allocated, "du reports allocation, not logical size");
    }

    private DiskUsageScanner logicalScanner(PrefixLayout layout) {
        return new DiskUsageScanner(layout, new NioDirectorySizes());
    }

    private DiskUsageScanner allocatedScanner(PrefixLayout layout) {
        return new DiskUsageScanner(layout, new DuDirectorySizes(new NioDirectorySizes()));
    }

    private PrefixLayout layout() throws IOException {
        Path prefix = temp.resolve("prefix");
        Path root = prefix.resolve("var").resolve("macports");
        Files.createDirectories(root.resolve("software"));
        Files.createDirectories(root.resolve("distfiles"));
        return new PrefixLayout(prefix, root, root.resolve("software"), root.resolve("distfiles"));
    }

    private static Path archive(PrefixLayout layout, String port, String name) throws IOException {
        return archive(layout.softwareDir(), port, name);
    }

    private static Path archive(Path softwareDir, String port, String name) throws IOException {
        return Files.createDirectories(softwareDir.resolve(port).resolve(name));
    }

    private static void write(Path file, int bytes) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[bytes]);
    }

    private static boolean duAvailable() {
        return Files.isExecutable(Path.of("/usr/bin/du")) || Files.isExecutable(Path.of("/bin/du"));
    }

    private static boolean supportsPosix(Path path) {
        return path.getFileSystem().supportedFileAttributeViews().contains("posix")
                && !System.getProperty("user.name", "").equals("root");
    }

    private static boolean createSymlink(Path target, Path link) {
        try {
            Files.createSymbolicLink(link, target);
            return true;
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.assumeTrue(false, "symlinks are unsupported on this filesystem");
            return false;
        }
    }

    private static boolean createHardLink(Path existing, Path link) {
        try {
            Files.createLink(link, existing);
            return true;
        } catch (IOException | UnsupportedOperationException e) {
            return false;
        }
    }
}
