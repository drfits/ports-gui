package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.DiskUsage;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Port for read-only MacPorts disk metrics. Implementations must return without blocking the
 * caller, measure off the caller thread, run no privileged command and may run one bounded
 * read-only {@code du} measurement per tree. A scan fails (unknown usage) when the tree exists but
 * cannot be measured; callers render {@code –} and keep Clean disabled.
 */
public interface DiskUsagePort {

    CompletableFuture<DiskUsage> scan(Set<String> activeKeys);

    /** False when no MacPorts tree was resolved for the current executable. */
    default boolean available() {
        return true;
    }
}
