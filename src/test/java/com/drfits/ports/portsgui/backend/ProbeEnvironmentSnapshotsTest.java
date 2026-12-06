package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.EnvironmentProbe;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

/** The adapter must hand the blocking probe to the executor, never to the caller's thread. */
class ProbeEnvironmentSnapshotsTest {

    @Test
    void captureRunsTheProbeOffTheCallingThread() throws Exception {
        Thread caller = Thread.currentThread();
        AtomicReference<Thread> probedOn = new AtomicReference<>();
        EnvironmentProbe probe = new EnvironmentProbe(
                (executable, args, timeout) -> {
                    probedOn.set(Thread.currentThread());
                    return new EnvironmentProbe.CommandResult(1, "", false);
                },
                timeout -> {
                    probedOn.set(Thread.currentThread());
                    return new MacPortsStatus.NotFound();
                },
                timeout -> {
                    probedOn.set(Thread.currentThread());
                    return Optional.empty();
                },
                Map.of(),
                Clock.systemUTC(),
                Duration.ofSeconds(1));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            EnvironmentProbe.Snapshot snapshot =
                    new ProbeEnvironmentSnapshots(probe, executor).capture()
                            .get(2, TimeUnit.SECONDS);

            assertEquals(Optional.empty(), snapshot.macOs().version());
            assertNotSame(caller, probedOn.get());
        } finally {
            executor.shutdownNow();
        }
    }
}
