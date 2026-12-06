package com.drfits.ports.portsgui.backend;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacPortsVersionProbeTest {

    private final Path executable = Path.of("/custom/bin/port");

    @Test
    void runsQuietVersionWithTheCParsingEnvironment() {
        AtomicReference<ProcessRequest> seen = new AtomicReference<>();
        MacPortsVersionProbe probe = new MacPortsVersionProbe(fakeRunner(seen,
                new ProcessOutput(0, "Version: 2.12.7\n", "", false)));

        assertEquals(Optional.of("2.12.7"), probe.version(executable));
        ProcessRequest request = seen.get();
        assertEquals(List.of("/custom/bin/port", "-q", "version"), request.command());
        assertEquals("C", request.environment().get("LC_ALL"));
        assertEquals("C", request.environment().get("LANG"));
    }

    @Test
    void failuresAndTimeoutsAreEmpty() {
        assertTrue(new MacPortsVersionProbe(fakeRunner(new AtomicReference<>(),
                new ProcessOutput(1, "", "Error: not a port", false)))
                .version(executable).isEmpty());
        assertTrue(new MacPortsVersionProbe(fakeRunner(new AtomicReference<>(),
                new ProcessOutput(-1, "", "", true)))
                .version(executable).isEmpty());
        assertTrue(new MacPortsVersionProbe(failingRunner()).version(executable).isEmpty());
        assertTrue(new MacPortsVersionProbe(failingRunner()).version(null).isEmpty());
    }

    private static ProcessRunner fakeRunner(AtomicReference<ProcessRequest> seen,
                                            ProcessOutput output) {
        return new ProcessRunner() {
            @Override
            public ProcessOutput run(ProcessRequest request) {
                seen.set(request);
                return output;
            }

            @Override
            public RunningProcess startStreaming(ProcessRequest request) {
                throw new UnsupportedOperationException();
            }
        };
    }

    private static ProcessRunner failingRunner() {
        return new ProcessRunner() {
            @Override
            public ProcessOutput run(ProcessRequest request) throws IOException {
                throw new IOException("missing");
            }

            @Override
            public RunningProcess startStreaming(ProcessRequest request) {
                throw new UnsupportedOperationException();
            }
        };
    }
}
