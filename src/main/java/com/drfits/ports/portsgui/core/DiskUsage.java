package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

/**
 * Fixed-size disk metrics for the MacPorts tree. Byte counts are <em>allocated</em> bytes
 * ({@code st_blocks × 512}), hardlink-deduplicated by {@code (dev, ino)}; this matches {@code du}
 * and Finder. APFS clones/compression may still make the totals differ from the logical file size.
 * {@code complete=false} means the walk hit the deadline, the entry cap, the hardlink bookkeeping
 * cap or an unreadable subtree, so every total is a lower bound.
 *
 * <p>{@code inactiveBuildCount} is the total detected builds; {@code inactiveBuilds} keeps at most
 * {@link #MAX_INACTIVE_BUILDS} rows for the confirmation preview.
 * {@code softwareBytesByPort} keeps at most {@link #MAX_SOFTWARE_PORT_SIZES} per-port software
 * directory sizes, used by the leaf-dependency card; a missing port is unknown, never {@code 0}.
 */
public record DiskUsage(long totalArchiveBytes, long inactiveArchiveBytes, long distfilesBytes,
                        int inactiveBuildCount, int distfilesFileCount,
                        List<InactiveBuild> inactiveBuilds,
                        Map<String, Long> softwareBytesByPort, boolean complete) {

    public static final int MAX_INACTIVE_BUILDS = 200;
    public static final int MAX_SOFTWARE_PORT_SIZES = 512;

    public DiskUsage {
        if (totalArchiveBytes < 0 || inactiveArchiveBytes < 0 || distfilesBytes < 0) {
            throw new IllegalArgumentException("byte counts must not be negative");
        }
        if (inactiveBuildCount < 0) {
            throw new IllegalArgumentException("build count must not be negative");
        }
        if (distfilesFileCount < 0) {
            throw new IllegalArgumentException("file count must not be negative");
        }
        inactiveBuilds = inactiveBuilds == null ? List.of() : List.copyOf(inactiveBuilds);
        if (inactiveBuilds.size() > MAX_INACTIVE_BUILDS) {
            throw new IllegalArgumentException(
                    "at most " + MAX_INACTIVE_BUILDS + " inactive builds may be retained");
        }
        softwareBytesByPort =
                softwareBytesByPort == null ? Map.of() : Map.copyOf(softwareBytesByPort);
        if (softwareBytesByPort.size() > MAX_SOFTWARE_PORT_SIZES) {
            throw new IllegalArgumentException(
                    "at most " + MAX_SOFTWARE_PORT_SIZES + " port sizes may be retained");
        }
        for (Map.Entry<String, Long> entry : softwareBytesByPort.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                throw new IllegalArgumentException("port names must not be blank");
            }
            if (entry.getValue() == null || entry.getValue() < 0) {
                throw new IllegalArgumentException("port sizes must not be negative");
            }
        }
    }

    /** Backwards-compatible shape for callers that only need archives and distfiles. */
    public DiskUsage(long totalArchiveBytes, long inactiveArchiveBytes, long distfilesBytes,
                     int inactiveBuildCount, int distfilesFileCount,
                     List<InactiveBuild> inactiveBuilds, boolean complete) {
        this(totalArchiveBytes, inactiveArchiveBytes, distfilesBytes, inactiveBuildCount,
                distfilesFileCount, inactiveBuilds, Map.of(), complete);
    }

    /** Inactive archive bytes plus every distfile byte: what {@code port reclaim} can free. */
    public long reclaimableBytes() {
        return inactiveArchiveBytes + distfilesBytes;
    }

    public boolean hasReclaimable() {
        return reclaimableBytes() > 0;
    }

    /** Software-directory bytes for one installed port; empty when the scan did not retain it. */
    public OptionalLong softwareBytes(String port) {
        Long bytes = port == null ? null : softwareBytesByPort.get(port);
        return bytes == null ? OptionalLong.empty() : OptionalLong.of(bytes);
    }
}
