package com.drfits.ports.portsgui.ui.operation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bounded retention: cap, order, empty text and concurrent appends. */
class OperationLogTest {

    private final OperationLog log = new OperationLog();

    @Test
    void emptyLogHasNoTextAndCopiesNothing() {
        assertTrue(log.snapshot().isEmpty());
        assertEquals("", log.text());
        assertEquals(0, log.size());
    }

    @Test
    void keepsLinesInOrderUpToTheCapacity() {
        for (int i = 0; i < 3; i++) {
            log.append("line-" + i);
        }

        assertEquals(List.of("line-0", "line-1", "line-2"), log.snapshot());
        assertEquals("line-0\nline-1\nline-2", log.text());
    }

    @Test
    void overflowDropsTheOldestLines() {
        for (int i = 0; i < OperationLog.CAPACITY + 20; i++) {
            log.append("line-" + i);
        }

        assertEquals(OperationLog.CAPACITY, log.size());
        assertEquals("line-20", log.snapshot().get(0));
        assertEquals("line-" + (OperationLog.CAPACITY + 19),
                log.snapshot().get(OperationLog.CAPACITY - 1));
    }

    @Test
    void clearEmptiesTheLog() {
        log.append("one");
        log.clear();

        assertEquals(0, log.size());
        assertEquals("", log.text());
    }

    @Test
    void nullLinesAreIgnored() {
        log.append(null);

        assertEquals(0, log.size());
    }

    @Test
    void concurrentAppendsStayBoundedAndUnique() throws Exception {
        int threads = 8;
        int perThread = 200;        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Throwable> failures = new ArrayList<>();
        try {
            for (int t = 0; t < threads; t++) {
                int base = t * perThread;
                pool.execute(() -> {
                    try {
                        start.await();
                        for (int i = 0; i < perThread; i++) {
                            log.append("t" + base + "-" + i);
                        }
                    } catch (Throwable failure) {
                        failures.add(failure);
                    }
                });
            }
            start.countDown();
        } finally {
            pool.shutdown();
        }
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS), "appends finish");

        assertTrue(failures.isEmpty(), "no append throws");
        int expected = Math.min(threads * perThread, OperationLog.CAPACITY);
        assertEquals(expected, log.size());
        assertEquals(expected, log.snapshot().size());
        assertEquals(expected, log.text().split("\n").length);
    }
}
