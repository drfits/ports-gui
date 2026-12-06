package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.LineRing;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * ProcessBuilder on virtual threads. Streaming mode merges stderr and feeds a
 * bounded line consumer; capture mode reads split streams with byte limits.
 * Cancellation destroys descendants first, then the process, then forcibly.
 */
public final class VirtualThreadProcessRunner implements ProcessRunner {

    private static final Duration CANCEL_GRACE = Duration.ofSeconds(3);

    @Override
    public ProcessOutput run(ProcessRequest request) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(request.command());
        builder.environment().putAll(request.environment());
        Process process = builder
                .redirectErrorStream(request.mergeStderr())
                .start();
        CompletableFuture<String> stdout = readAsync(process.getInputStream(), request.stdoutLimit());
        CompletableFuture<String> stderr = request.mergeStderr()
                ? CompletableFuture.completedFuture("")
                : readAsync(process.getErrorStream(), request.stderrLimit());
        boolean finished = process.waitFor(request.timeout().toMillis(), TimeUnit.MILLISECONDS);
        if (!finished) {
            killTree(process);
        }
        int exitCode = finished ? process.exitValue() : -1;
        return new ProcessOutput(exitCode, join(stdout), join(stderr), !finished);
    }

    @Override
    public RunningProcess startStreaming(ProcessRequest request) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(request.command());
        builder.environment().putAll(request.environment());
        Process process = builder
                .redirectErrorStream(true)
                .start();
        CompletableFuture<RunResult> completion = new CompletableFuture<>();
        AtomicBoolean cancelled = new AtomicBoolean();
        AtomicBoolean timedOut = new AtomicBoolean();
        Consumer<String> sink = request.lineConsumer() == null ? line -> { } : request.lineConsumer();

        Thread reader = Thread.ofVirtual().name("ports-gui-output").start(() -> {
            try (BufferedReader input = new BufferedReader(new InputStreamReader(
                    process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = input.readLine()) != null) {
                    String value = line.length() > LineRing.MAX_LINE_CHARS
                            ? line.substring(0, LineRing.MAX_LINE_CHARS)
                            : line;
                    try {
                        sink.accept(value);
                    } catch (RuntimeException ignored) {
                        // a broken consumer must not kill the reader
                    }
                }
            } catch (IOException ignored) {
                // stream closed during cancel/timeout
            }
        });

        Thread.ofVirtual().name("ports-gui-waiter").start(() -> {
            boolean finished;
            try {
                finished = process.waitFor(request.timeout().toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                finished = false;
            }
            if (!finished) {
                if (!cancelled.get()) {
                    timedOut.set(true);
                }
                killTree(process);
            }
            try {
                reader.join(Duration.ofSeconds(2).toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            int exitCode = process.isAlive() ? -1 : process.exitValue();
            completion.complete(new RunResult(exitCode, timedOut.get(), cancelled.get()));
        });

        return new RunningProcess() {
            @Override
            public CompletableFuture<RunResult> completion() {
                return completion;
            }

            @Override
            public void cancel() {
                cancelled.set(true);
                killTree(process);
            }
        };
    }

    private static CompletableFuture<String> readAsync(InputStream stream, int limit) {
        CompletableFuture<String> future = new CompletableFuture<>();
        Thread.ofVirtual().name("ports-gui-capture").start(() -> {
            try (InputStream input = stream) {
                future.complete(readBounded(input, limit));
            } catch (IOException e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    /** Keeps the first {@code limit} bytes but drains the stream so the child never blocks. */
    private static String readBounded(InputStream input, int limit) throws IOException {
        byte[] buffer = new byte[8 * 1024];
        byte[] kept = new byte[Math.max(limit, 0)];
        int keptLength = 0;
        int read;
        while ((read = input.read(buffer)) >= 0) {
            int remaining = kept.length - keptLength;
            if (remaining > 0) {
                int copy = Math.min(remaining, read);
                System.arraycopy(buffer, 0, kept, keptLength, copy);
                keptLength += copy;
            }
        }
        return new String(kept, 0, keptLength, StandardCharsets.UTF_8);
    }

    private static String join(CompletableFuture<String> future) throws InterruptedException {
        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException e) {
            return "";
        } catch (java.util.concurrent.TimeoutException e) {
            return "";
        }
    }

    private static void killTree(Process process) {
        // Snapshot before signalling: a TERM-ignoring child may be reparented if the
        // parent exits during the grace period, but this handle list still force-kills it.
        List<ProcessHandle> descendants = process.descendants().toList();
        descendants.forEach(ProcessHandle::destroy);
        process.destroy();
        boolean parentExited = false;
        try {
            parentExited = process.waitFor(CANCEL_GRACE.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        for (ProcessHandle descendant : descendants) {
            if (descendant.isAlive()) {
                descendant.destroyForcibly();
            }
        }
        if (!parentExited || process.isAlive()) {
            process.destroyForcibly();
        }
    }
}
