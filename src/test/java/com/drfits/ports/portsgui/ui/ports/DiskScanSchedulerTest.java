package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.backend.DiskUsagePort;
import com.drfits.ports.portsgui.core.DiskUsage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiskScanSchedulerTest {

    private static final DiskUsage USED =
            new DiskUsage(100, 10, 20, 1, 3, List.of(), true);

    private final ControlledPort port = new ControlledPort();
    private final List<DiskUsage> applied = new ArrayList<>();
    private final List<Boolean> scanning = new ArrayList<>();
    private final DiskScanScheduler scheduler = new DiskScanScheduler(
            port, Runnable::run, applied::add, scanning::add);

    @Test
    void successAppliesUsageAndTogglesScanning() {
        scheduler.request(Set.of("zlib@1.3.1_0"));

        assertTrue(scanning.contains(Boolean.TRUE));
        assertTrue(applied.isEmpty());

        port.completeNext(USED, null);

        assertEquals(List.of(USED), applied);
        assertEquals(List.of(Boolean.TRUE, Boolean.FALSE), scanning);
    }

    @Test
    void failureAppliesNullWithoutThrowing() {
        scheduler.request(Set.of("zlib@1.3.1_0"));

        port.completeNext(null, new IllegalStateException("boom"));

        assertEquals(1, applied.size());
        assertNull(applied.get(0));
        assertEquals(List.of(Boolean.TRUE, Boolean.FALSE), scanning);
    }

    @Test
    void unavailablePortNeverStartsAScan() {
        port.available = false;

        scheduler.request(Set.of("zlib@1.3.1_0"));

        assertEquals(0, port.requests.size());
        assertEquals(1, applied.size());
        assertNull(applied.get(0));
        assertEquals(List.of(Boolean.FALSE), scanning);
        assertEquals(0, scheduler.startedScans());
    }

    @Test
    void onlyOneScanIsInFlightAtATime() {
        scheduler.request(Set.of("a@1"));
        scheduler.request(Set.of("b@2"));

        assertEquals(1, port.requests.size());
        assertEquals(1, scheduler.startedScans());

        port.completeNext(USED, null);

        assertEquals(2, port.requests.size());
        assertEquals(Set.of("b@2"), port.requests.get(1));
        assertEquals(2, scheduler.startedScans());
    }

    @Test
    void staleResultIsDroppedAndTheLatestPendingWins() {
        scheduler.request(Set.of("a@1"));
        scheduler.request(Set.of("b@2"));
        scheduler.request(Set.of("c@3"));

        port.completeNext(USED, null);

        assertTrue(applied.isEmpty(), "the stale completion must not reach the UI");
        assertEquals(Set.of("c@3"), port.requests.get(1));

        DiskUsage latest = new DiskUsage(200, 30, 40, 2, 5, List.of(), true);
        port.completeNext(latest, null);

        assertEquals(List.of(latest), applied);
        assertEquals(List.of(Boolean.TRUE, Boolean.TRUE, Boolean.FALSE), scanning);
    }

    @Test
    void cancelDropsTheInFlightResult() {
        scheduler.request(Set.of("a@1"));

        scheduler.cancel();
        port.completeNext(USED, null);

        assertTrue(applied.isEmpty());
        assertEquals(List.of(Boolean.TRUE, Boolean.FALSE), scanning);
        assertEquals(1, scheduler.startedScans());
    }

    @Test
    void unavailablePortCancelsScanningAndIgnoresTheInFlightResult() {
        scheduler.request(Set.of("a@1"));
        port.available = false;

        scheduler.request(Set.of("b@2"));

        assertEquals(1, applied.size());
        assertNull(applied.get(0));
        assertEquals(List.of(Boolean.TRUE, Boolean.FALSE), scanning);
        assertEquals(1, scheduler.startedScans());

        port.completeNext(USED, null);

        assertEquals(1, applied.size(), "stale result after becoming unavailable");
        assertEquals(List.of(Boolean.TRUE, Boolean.FALSE), scanning);
    }

    /** Returns one manually completed future per scan so tests control ordering. */
    private static final class ControlledPort implements DiskUsagePort {

        private final List<Set<String>> requests = new ArrayList<>();
        private final List<CompletableFuture<DiskUsage>> futures = new ArrayList<>();
        private boolean available = true;

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public CompletableFuture<DiskUsage> scan(Set<String> activeKeys) {
            requests.add(Set.copyOf(activeKeys));
            CompletableFuture<DiskUsage> future = new CompletableFuture<>();
            futures.add(future);
            return future;
        }

        private void completeNext(DiskUsage usage, Throwable error) {
            CompletableFuture<DiskUsage> future = futures.remove(0);
            if (error == null) {
                future.complete(usage);
            } else {
                future.completeExceptionally(error);
            }
        }
    }
}
