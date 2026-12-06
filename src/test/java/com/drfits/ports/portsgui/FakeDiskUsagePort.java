package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.DiskUsagePort;
import com.drfits.ports.portsgui.core.DiskUsage;
import com.drfits.ports.portsgui.core.DiskUsageUnavailableException;
import com.drfits.ports.portsgui.core.InactiveBuild;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/** Deterministic disk-usage port for UI tests; never touches the host filesystem. */
final class FakeDiskUsagePort implements DiskUsagePort {

    static final long TOTAL = 4_831_838_208L;
    static final long INACTIVE = 1_288_490_189L;
    static final long DISTFILES = 2_362_232_013L;
    static final int INACTIVE_BUILDS = 2;
    static final int DISTFILES_FILES = 42;
    static final List<InactiveBuild> BUILDS = List.of(
            new InactiveBuild("aom", "3.15.1_0", 700_000_000L),
            new InactiveBuild("python313", "3.13.0_2", 588_490_189L));
    /** Per-port software-directory sizes; libpng is the leaf-size fixture. */
    static final Map<String, Long> SOFTWARE = Map.of(
            "aom", 700_000_000L, "python313", 588_490_189L, "libpng", 734_003_200L);

    private final boolean available;
    private final DiskUsage usage;
    private final boolean fail;
    private final AtomicInteger scans = new AtomicInteger();

    private FakeDiskUsagePort(boolean available, DiskUsage usage, boolean fail) {
        this.available = available;
        this.usage = usage;
        this.fail = fail;
    }

    /** 4.5 GB used, 1.20 GB inactive plus 2.20 GB distfiles. */
    static FakeDiskUsagePort standard() {
        return new FakeDiskUsagePort(true,
                new DiskUsage(TOTAL, INACTIVE, DISTFILES, INACTIVE_BUILDS, DISTFILES_FILES,
                        BUILDS, SOFTWARE, true), false);
    }

    /** Same numbers, but the measurement stopped early: totals are lower bounds. */
    static FakeDiskUsagePort incomplete() {
        return new FakeDiskUsagePort(true,
                new DiskUsage(TOTAL, INACTIVE, DISTFILES, INACTIVE_BUILDS, DISTFILES_FILES,
                        BUILDS, SOFTWARE, false), false);
    }

    /** Same totals, but no per-port software sizes: the leaf card must show an unknown size. */
    static FakeDiskUsagePort withoutSoftwareSizes() {
        return new FakeDiskUsagePort(true,
                new DiskUsage(TOTAL, INACTIVE, DISTFILES, INACTIVE_BUILDS, DISTFILES_FILES,
                        BUILDS, Map.of(), true), false);
    }

    /** {@code count} inactive builds with distinct rows; exercises the four-row disclosure box. */
    static FakeDiskUsagePort withBuilds(int count) {
        List<InactiveBuild> builds = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            builds.add(new InactiveBuild("build" + String.format("%02d", i), "1.0_" + i,
                    1_000_000L));
        }
        return new FakeDiskUsagePort(true,
                new DiskUsage(TOTAL, INACTIVE, DISTFILES, count, DISTFILES_FILES,
                        List.copyOf(builds), SOFTWARE, true), false);
    }

    /** No inactive builds: the builds card must stay calm while distfiles are still reclaimable. */
    static FakeDiskUsagePort noInactiveBuilds() {
        return new FakeDiskUsagePort(true,
                new DiskUsage(TOTAL, 0, DISTFILES, 0, DISTFILES_FILES, List.of(), SOFTWARE, true),
                false);
    }

    /** No distfiles: the distfiles card must stay calm while inactive builds are reclaimable. */
    static FakeDiskUsagePort noDistfiles() {
        return new FakeDiskUsagePort(true,
                new DiskUsage(TOTAL, INACTIVE, 0, INACTIVE_BUILDS, 0, BUILDS, SOFTWARE, true),
                false);
    }

    static FakeDiskUsagePort empty() {
        return new FakeDiskUsagePort(true,
                new DiskUsage(0, 0, 0, 0, 0, List.of(), Map.of(), true), false);
    }

    static FakeDiskUsagePort unavailable() {
        return new FakeDiskUsagePort(false, null, false);
    }

    static FakeDiskUsagePort failing() {
        return new FakeDiskUsagePort(true, null, true);
    }

    int scanCount() {
        return scans.get();
    }

    @Override
    public boolean available() {
        return available;
    }

    @Override
    public CompletableFuture<DiskUsage> scan(Set<String> activeKeys) {
        scans.incrementAndGet();
        if (!available || fail) {
            return CompletableFuture.failedFuture(
                    new DiskUsageUnavailableException("Disk usage is unavailable"));
        }
        return CompletableFuture.completedFuture(usage);
    }
}
