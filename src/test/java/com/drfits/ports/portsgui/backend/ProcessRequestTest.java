package com.drfits.ports.portsgui.backend;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcessRequestTest {

    @Test
    void withEnvironmentMergesWithoutMutatingTheOriginal() {
        ProcessRequest base = ProcessRequest.capture(
                "port", List.of("-q", "installed"), Duration.ofSeconds(5), 4096, 4096);

        ProcessRequest withEnv = base.withEnvironment(Map.of("LC_ALL", "C"));

        assertTrue(base.environment().isEmpty());
        assertEquals(Map.of("LC_ALL", "C"), withEnv.environment());
        assertEquals(base.command(), withEnv.command());
        assertEquals(base.timeout(), withEnv.timeout());
    }

    @Test
    void emptyEnvironmentReturnsTheSameRequest() {
        ProcessRequest base = ProcessRequest.capture(
                "port", List.of("version"), Duration.ofSeconds(5), 4096, 4096);

        assertSame(base, base.withEnvironment(Map.of()));
        assertSame(base, base.withEnvironment(null));
    }
}
