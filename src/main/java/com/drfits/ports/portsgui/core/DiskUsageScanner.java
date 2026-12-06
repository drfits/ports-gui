package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Read-only, bounded classification of the MacPorts software and distfiles trees.
 *
 * <p>Byte counts are <em>allocated</em> bytes ({@code st_blocks × 512}), hardlink-deduplicated;
 * this matches {@code du} and Finder. The measurement itself is delegated to
 * {@link DirectorySizes} ({@code du} in production, a NIO logical-size walk as fallback), so this
 * class only walks the returned directory entries: archive-name parsing, active/inactive
 * classification and the shared entry/deadline budget.
 *
 * <p>APFS clones/compression may still make the totals differ from the logical file size. Only
 * counters and one bounded directory map are retained; no per-file list. Symlinks are never
 * followed, one unreadable archive degrades completeness instead of failing the scan, and the scan
 * runs off the FX thread through {@code MacPortsDiskUsage}.
 */
public final class DiskUsageScanner {

    public static final int DEFAULT_MAX_ENTRIES = 400_000;
    public static final int DISTFILES_COUNT_LIMIT = 200_000;
    public static final Duration DEFAULT_DEADLINE = Duration.ofSeconds(10);

    private static final String DARWIN = ".darwin_";
    private static final int SOFTWARE_DEPTH = 2;
    private static final int DISTFILES_DEPTH = 0;

    private final PrefixLayout layout;
    private final DirectorySizes sizes;
    private final int maxEntries;
    private final Duration deadline;
    private final LongSupplier nanoTime;
    private final int distfilesCountLimit;

    public DiskUsageScanner(PrefixLayout layout, DirectorySizes sizes) {
        this(layout, sizes, DEFAULT_MAX_ENTRIES, DEFAULT_DEADLINE, System::nanoTime,
                DISTFILES_COUNT_LIMIT);
    }

    /** Test seam: explicit entry cap, deadline and clock. */
    DiskUsageScanner(PrefixLayout layout, DirectorySizes sizes, int maxEntries, Duration deadline,
                     LongSupplier nanoTime) {
        this(layout, sizes, maxEntries, deadline, nanoTime, DISTFILES_COUNT_LIMIT);
    }

    /** Test seam: an explicit distfiles file-count cap. */
    DiskUsageScanner(PrefixLayout layout, DirectorySizes sizes, int maxEntries, Duration deadline,
                     LongSupplier nanoTime, int distfilesCountLimit) {
        this.layout = Objects.requireNonNull(layout, "layout");
        this.sizes = Objects.requireNonNull(sizes, "sizes");
        this.maxEntries = maxEntries;
        this.deadline = deadline;
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        if (distfilesCountLimit < 0) {
            throw new IllegalArgumentException("distfiles count limit must not be negative");
        }
        this.distfilesCountLimit = distfilesCountLimit;
    }

    public DiskUsage scan(Set<String> activeKeys) {
        Scan scan = new Scan(activeKeys == null ? Set.of() : activeKeys);
        scan.software();
        scan.distfiles();
        return new DiskUsage(scan.total, scan.inactive, scan.distfiles,
                scan.inactiveCount, scan.distfilesFileCount, scan.builds,
                scan.softwarePortSizes, scan.complete);
    }

    /** Parsed archive name: the owning port directory plus the version segment. */
    private record BuildRef(String port, String version) {

        String key() {
            return port + "@" + version;
        }
    }

    /** {@code <parent>-<version>…​.darwin_<os>.<arch>} → port and version; null if unparseable. */
    private static BuildRef archiveRef(Path archive) {
        Path name = archive.getFileName();
        Path portDir = archive.getParent();
        if (name == null || portDir == null || portDir.getFileName() == null) {
            return null;
        }
        String port = portDir.getFileName().toString();
        String child = name.toString();
        int marker = child.lastIndexOf(DARWIN);
        if (marker < 0) {
            return null;
        }
        String base = child.substring(0, marker);
        String suffix = child.substring(marker + DARWIN.length());
        String prefix = port + "-";
        if (suffix.isEmpty() || !base.startsWith(prefix)) {
            return null;
        }
        String version = base.substring(prefix.length());
        return version.isEmpty() ? null : new BuildRef(port, version);
    }

    private static int depthOf(Path root, Path directory) {
        return directory.equals(root) ? 0 : root.relativize(directory).getNameCount();
    }

    private final class Scan {

        private final Set<String> activeKeys;
        private final long startNanos = nanoTime.getAsLong();
        private final long deadlineNanos =
                deadline == null ? Long.MAX_VALUE : Math.max(0, deadline.toNanos());
        private int entries;
        private long total;
        private long inactive;
        private long distfiles;
        private int inactiveCount;
        private int distfilesFileCount;
        private final List<InactiveBuild> builds = new ArrayList<>();
        private final Map<String, Long> softwarePortSizes = new LinkedHashMap<>();
        private boolean complete = true;

        private Scan(Set<String> activeKeys) {
            this.activeKeys = activeKeys;
        }

        private void software() {
            Path root = layout.softwareDir();
            if (!Files.isDirectory(root)) {
                return;
            }
            DirectorySizes.Result result = measure(root, SOFTWARE_DEPTH);
            if (!result.bytesByDirectory().containsKey(root)) {
                throw new DiskUsageUnavailableException(
                        "Disk usage is unavailable for " + root);
            }
            total = result.bytes(root);
            List<InactiveBuild> found = new ArrayList<>();
            List<Map.Entry<Path, Long>> portDirs = result.bytesByDirectory().entrySet().stream()
                    .filter(entry -> depthOf(root, entry.getKey()) == 1)
                    .sorted(Comparator.comparing(entry -> entry.getKey().getFileName().toString()))
                    .limit(DiskUsage.MAX_SOFTWARE_PORT_SIZES)
                    .toList();
            for (Map.Entry<Path, Long> entry : portDirs) {
                softwarePortSizes.put(entry.getKey().getFileName().toString(), entry.getValue());
            }
            for (Map.Entry<Path, Long> entry : result.bytesByDirectory().entrySet()) {
                if (depthOf(root, entry.getKey()) != SOFTWARE_DEPTH) {
                    continue;
                }
                BuildRef ref = archiveRef(entry.getKey());
                if (ref != null && !activeKeys.contains(ref.key())) {
                    inactive += entry.getValue();
                    inactiveCount++;
                    if (found.size() < DiskUsage.MAX_INACTIVE_BUILDS) {
                        found.add(new InactiveBuild(ref.port(), ref.version(), entry.getValue()));
                    }
                }
            }
            found.sort(Comparator.comparing(InactiveBuild::port)
                    .thenComparing(InactiveBuild::version));
            builds.addAll(found);
        }

        private void distfiles() {
            Path root = layout.distfilesDir();
            if (!Files.isDirectory(root)) {
                return;
            }
            distfiles = measure(root, DISTFILES_DEPTH).bytes(root);
            countDistfiles(root);
        }

        /** Counter-only walk: file counts cannot come from {@code du}, directories only. */
        private void countDistfiles(Path root) {
            try {
                Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class),
                        Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                            @Override
                            public FileVisitResult preVisitDirectory(Path dir,
                                                                     BasicFileAttributes attrs) {
                                return stopIfExpired();
                            }

                            @Override
                            public FileVisitResult visitFile(Path file,
                                                             BasicFileAttributes attrs) {
                                if (!attrs.isRegularFile()) {
                                    return FileVisitResult.CONTINUE;
                                }
                                if (distfilesFileCount >= distfilesCountLimit) {
                                    complete = false;
                                    return FileVisitResult.TERMINATE;
                                }
                                distfilesFileCount++;
                                return stopIfExpired();
                            }

                            @Override
                            public FileVisitResult visitFileFailed(Path file, IOException exc) {
                                complete = false;
                                return FileVisitResult.CONTINUE;
                            }

                            private FileVisitResult stopIfExpired() {
                                if (deadlineExceeded()) {
                                    complete = false;
                                    return FileVisitResult.TERMINATE;
                                }
                                return FileVisitResult.CONTINUE;
                            }
                        });
            } catch (IOException e) {
                complete = false;
            }
        }

        private boolean deadlineExceeded() {
            return deadlineNanos != Long.MAX_VALUE
                    && nanoTime.getAsLong() - startNanos >= deadlineNanos;
        }

        /** One measurement, sharing the remaining entry and time budget with the other tree. */
        private DirectorySizes.Result measure(Path root, int depth) {
            int remainingEntries = maxEntries - entries;
            long remaining = deadlineNanos == Long.MAX_VALUE
                    ? Long.MAX_VALUE
                    : deadlineNanos - (nanoTime.getAsLong() - startNanos);
            if (remainingEntries <= 0 || remaining <= 0) {
                complete = false;
                return new DirectorySizes.Result(Map.of(), false);
            }
            Duration timeout = remaining == Long.MAX_VALUE ? null : Duration.ofNanos(remaining);
            DirectorySizes.Result result = sizes.measure(root, depth, remainingEntries, timeout);
            entries += result.bytesByDirectory().size();
            complete &= result.complete();
            return result;
        }
    }
}
