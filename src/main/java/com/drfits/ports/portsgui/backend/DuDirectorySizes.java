package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.DirectorySizes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Allocated-size measurement through one read-only {@code du -d <depth> -k <root>} process per
 * root. {@code du} reports {@code st_blocks}-based allocation and de-duplicates hardlinks, so the
 * totals match Finder/{@code du} on macOS and Linux. The process is bracketed by the caller's
 * timeout, output is parsed line by line and bounded, and failures degrade to
 * {@link NioDirectorySizes} (logical sizes) instead of failing the scan.
 */
public final class DuDirectorySizes implements DirectorySizes {

    private static final long JOIN_MILLIS = 2_000;
    private static final long KIB = 1024L;

    private final DirectorySizes fallback;

    public DuDirectorySizes(DirectorySizes fallback) {
        this.fallback = fallback;
    }

    @Override
    public Result measure(Path root, int depth, int maxEntries, Duration timeout) {
        Process process;
        try {
            ProcessBuilder builder =
                    new ProcessBuilder("du", "-d", Integer.toString(depth), "-k", root.toString())
                            .redirectErrorStream(false);
            builder.environment().put("LC_ALL", "C");
            process = builder.start();
        } catch (IOException | RuntimeException e) {
            return fallback.measure(root, depth, maxEntries, timeout);
        }
        Map<Path, Long> sizes = new ConcurrentHashMap<>();
        AtomicBoolean complete = new AtomicBoolean(true);
        AtomicInteger lines = new AtomicInteger();
        AtomicBoolean warned = new AtomicBoolean();
        Thread reader = Thread.ofVirtual().start(() -> read(process, sizes, complete, lines, maxEntries));
        Thread errors = Thread.ofVirtual().start(() -> drainErrors(process, warned));
        // A zero or negative budget means "no time to wait", like the NIO fallback: du may have
        // already exited on a tiny tree, so asking the process is not enough.
        boolean finished = timeout != null && !timeout.isPositive()
                ? false
                : waitFor(process, timeout);
        if (!finished) {
            complete.set(false);
            process.destroyForcibly();
            waitFor(process, Duration.ofMillis(JOIN_MILLIS));
        }
        join(reader);
        join(errors);
        if (process.isAlive()) {
            complete.set(false);
        } else if (process.exitValue() != 0) {
            complete.set(false);
        }
        if (warned.get()) {
            complete.set(false);
        }
        return new Result(sizes, complete.get());
    }

    private static void read(Process process, Map<Path, Long> sizes, AtomicBoolean complete,
                             AtomicInteger lines, int maxEntries) {
        try (BufferedReader out = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = out.readLine()) != null) {
                if (lines.incrementAndGet() > maxEntries) {
                    complete.set(false);
                    process.destroyForcibly();
                    return;
                }
                int tab = line.indexOf('\t');
                if (tab <= 0) {
                    complete.set(false);
                    continue;
                }
                long kib;
                try {
                    kib = Long.parseLong(line.substring(0, tab).strip());
                } catch (NumberFormatException e) {
                    complete.set(false);
                    continue;
                }
                sizes.put(Path.of(line.substring(tab + 1)), kib * KIB);
            }
        } catch (IOException e) {
            complete.set(false);
        }
    }

    /** {@code du} writes unreadable-directory warnings here; any warning makes totals a lower bound. */
    private static void drainErrors(Process process, AtomicBoolean warned) {
        try (BufferedReader err = new BufferedReader(
                new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean anyWarning = false;
            while ((line = err.readLine()) != null) {
                if (!line.isBlank()) {
                    anyWarning = true;
                }
            }
            if (anyWarning) {
                warned.set(true);
            }
        } catch (IOException e) {
            warned.set(true);
        }
    }

    private static boolean waitFor(Process process, Duration timeout) {
        long nanos = timeout == null ? Long.MAX_VALUE : Math.max(0, timeout.toNanos());
        try {
            return process.waitFor(nanos, TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static void join(Thread thread) {
        try {
            thread.join(JOIN_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
