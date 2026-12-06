package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.backend.DiskUsagePort;
import com.drfits.ports.portsgui.core.DiskUsage;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Single-flight disk-scan lifecycle. No JavaFX import: the UI executor is injected, and every
 * completion is re-dispatched through it, so all mutable state stays confined to the FX thread.
 *
 * <p>Requests carry a generation counter. While a scan runs, a newer request replaces the pending
 * key set; a stale completion is dropped and never mutates state.
 */
final class DiskScanScheduler {

    private final DiskUsagePort port;
    private final Executor uiExecutor;
    private final Consumer<DiskUsage> onUsage;
    private final Consumer<Boolean> onScanning;

    private int generation;
    private Set<String> pending;
    private boolean inFlight;
    private int startedScans;

    DiskScanScheduler(DiskUsagePort port, Executor uiExecutor,
                      Consumer<DiskUsage> onUsage, Consumer<Boolean> onScanning) {
        this.port = Objects.requireNonNull(port, "port");
        this.uiExecutor = Objects.requireNonNull(uiExecutor, "uiExecutor");
        this.onUsage = Objects.requireNonNull(onUsage, "onUsage");
        this.onScanning = Objects.requireNonNull(onScanning, "onScanning");
    }

    /** Called on the UI executor with the latest active-key snapshot. */
    void request(Set<String> keys) {
        generation++;
        pending = keys == null ? Set.of() : Set.copyOf(keys);
        if (!port.available()) {
            pending = null;
            onUsage.accept(null);
            onScanning.accept(false);
            return;
        }
        if (!inFlight) {
            startNext();
        }
    }

    /** Drops pending and in-flight results; used for NotFound and over-cap key sets. */
    void cancel() {
        generation++;
        pending = null;
        onScanning.accept(false);
    }

    /** Scans started so far; package-private for tests. */
    int startedScans() {
        return startedScans;
    }

    private void startNext() {
        Set<String> keys = pending;
        if (keys == null) {
            onScanning.accept(false);
            return;
        }
        pending = null;
        int request = generation;
        inFlight = true;
        startedScans++;
        onScanning.accept(true);
        CompletableFuture<DiskUsage> future;
        try {
            future = port.scan(keys);
        } catch (RuntimeException e) {
            future = CompletableFuture.failedFuture(e);
        }
        future.whenComplete((usage, error) ->
                uiExecutor.execute(() -> complete(request, usage, error)));
    }

    private void complete(int request, DiskUsage usage, Throwable error) {
        inFlight = false;
        if (request == generation) {
            onUsage.accept(error == null ? usage : null);
            if (pending == null) {
                onScanning.accept(false);
            }
        }
        if (pending != null) {
            startNext();
        }
    }
}
