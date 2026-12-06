package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.EnvironmentProbe;

import java.util.concurrent.CompletableFuture;

/**
 * Async port for the #91 environment snapshot. Implementations run the blocking probe off the FX
 * thread; callers only see a future whose value is an immutable {@link EnvironmentProbe.Snapshot}.
 */
@FunctionalInterface
public interface EnvironmentSnapshotPort {

    CompletableFuture<EnvironmentProbe.Snapshot> capture();
}
