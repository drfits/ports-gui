package com.drfits.ports.portsgui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SingleInstanceTest {

    @TempDir
    Path temp;

    @Test
    void onlyTheFirstClaimSucceeds() {
        SingleInstance first = SingleInstance.claim(temp, Runnable::run).orElseThrow();
        try {
            assertTrue(SingleInstance.claim(temp, Runnable::run).isEmpty(),
                    "a second launch must not open a second window");
        } finally {
            first.close();
        }
        Optional<SingleInstance> afterClose = SingleInstance.claim(temp, Runnable::run);
        assertTrue(afterClose.isPresent(), "quitting releases the lock for the next launch");
        afterClose.get().close();
    }

    @Test
    void aSignalRaisesTheRunningInstance() throws Exception {
        SingleInstance owner = SingleInstance.claim(temp, Runnable::run).orElseThrow();
        CountDownLatch raised = new CountDownLatch(1);
        owner.onActivate(raised::countDown);
        try {
            assertTrue(SingleInstance.signal(temp), "the running instance is reachable");
            assertTrue(raised.await(5, TimeUnit.SECONDS), "the window is asked to come forward");
        } finally {
            owner.close();
        }
    }

    @Test
    void aSignalWithoutAnOwnerFailsQuietly() {
        assertFalse(SingleInstance.signal(temp), "nothing listens before the first launch");
    }
}
