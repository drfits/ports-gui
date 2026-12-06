package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.DiskUsage;
import com.drfits.ports.portsgui.core.DiskUsageUnavailableException;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Disk state when no MacPorts tree was resolved: the UI renders {@code Disk used: –} and disables
 * Clean. {@link #scan} is defensive; the scheduler never calls it because {@link #available()} is
 * false.
 */
public final class UnavailableDiskUsage implements DiskUsagePort {

    @Override
    public boolean available() {
        return false;
    }

    @Override
    public CompletableFuture<DiskUsage> scan(Set<String> activeKeys) {
        return CompletableFuture.failedFuture(
                new DiskUsageUnavailableException("Disk usage is unavailable"));
    }
}
