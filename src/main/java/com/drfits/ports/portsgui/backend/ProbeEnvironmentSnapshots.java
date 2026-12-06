package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.EnvironmentProbe;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Adapter from the core environment probe to the app's shared I/O executor. One probe per call;
 * nothing is cached and the caller's thread never blocks.
 */
public final class ProbeEnvironmentSnapshots implements EnvironmentSnapshotPort {

    private final EnvironmentProbe probe;
    private final Executor executor;

    public ProbeEnvironmentSnapshots(EnvironmentProbe probe, Executor executor) {
        this.probe = Objects.requireNonNull(probe, "probe");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    @Override
    public CompletableFuture<EnvironmentProbe.Snapshot> capture() {
        return CompletableFuture.supplyAsync(probe::capture, executor);
    }
}
