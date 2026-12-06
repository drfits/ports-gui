package com.drfits.ports.portsgui.backend;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * macOS {@link PrivilegePort}. Prefers passwordless {@code sudo -n} when it already works;
 * otherwise asks through the native authorization dialog and streams the redirected output.
 *
 * <p>The osascript adapter buffers its child's output, so the chain writes to an owner-only temp
 * log that a tail thread streams into the same sink. Completion stops the tail, deletes the log and
 * replaces the osascript exit code with the marker the script recorded. All of this is inherited
 * from the shipped features 12/18/19; this class only gives it a port boundary.
 */
public final class MacOsPrivilegePort implements PrivilegePort {

    private static final String SUDO = "/usr/bin/sudo";
    private static final Path TEMP_DIR = Path.of("/tmp");
    private static final String TEMP_PREFIX = "portsgui-";
    private static final String TEMP_SUFFIX = ".log";
    private static final Duration PROBE_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration PRIVILEGE_TIMEOUT = Duration.ofMinutes(30);
    private static final Map<String, String> CHILD_ENV = Map.of("LC_ALL", "C", "LANG", "C");
    private static final Logger LOG = Logger.getLogger(MacOsPrivilegePort.class.getName());

    private final ProcessRunner runner;
    private final Executor executor;
    private final TempLogCleaner cleaner;

    public MacOsPrivilegePort(ProcessRunner runner, Executor executor) {
        this(runner, executor, Files::deleteIfExists);
    }

    /** Test seam: production cleanup is {@link Files#deleteIfExists(Path)}. */
    MacOsPrivilegePort(ProcessRunner runner, Executor executor, TempLogCleaner cleaner) {
        this.runner = runner;
        this.executor = executor;
        this.cleaner = cleaner;
    }

    /** Temp log removal; kept as a seam so a failing delete is testable. */
    @FunctionalInterface
    interface TempLogCleaner {
        void delete(Path path) throws IOException;
    }

    @Override
    public CompletableFuture<RunningProcess> start(List<List<String>> commands, Consumer<String> sink) {
        List<List<String>> chain = commands.stream().map(List::copyOf).toList();
        return CompletableFuture.supplyAsync(() -> launch(chain, sink), executor);
    }

    private RunningProcess launch(List<List<String>> commands, Consumer<String> sink) {
        if (commands.isEmpty()) {
            throw new CompletionException(
                    new IllegalArgumentException("at least one command is required"));
        }
        try {
            if (hasPasswordlessSudo()) {
                return runner.startStreaming(streaming(
                        SUDO, PrivilegedCommand.sudoArgs(commands), sink));
            }
            return startPrompted(commands, sink);
        } catch (IOException e) {
            throw new CompletionException(new IllegalStateException(messageOf(e), e));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CompletionException(
                    new IllegalStateException("Interrupted while asking for privileges", e));
        }
    }

    /**
     * osascript buffers its child's output, so the chain writes to a temp log that a tail thread
     * streams into the same sink. Completion stops the tail, deletes the log and replaces the
     * osascript exit code with the marker the script recorded.
     */
    private RunningProcess startPrompted(List<List<String>> commands, Consumer<String> sink)
            throws IOException {
        Path log = createTempLog();
        try {
            String script = PrivilegedCommand.redirectedScript(commands, log);
            LogTailer tailer = new LogTailer(log, sink);
            RunningProcess raw = runner.startStreaming(streaming(
                    PrivilegedCommand.executable(),
                    PrivilegedCommand.osascriptArgsForScript(script),
                    sink));
            tailer.start();
            CompletableFuture<RunResult> completion = raw.completion().handle((result, error) -> {
                // A failed runner future must still stop the tail and drop the temp log.
                tailer.stopAndDrain();
                deleteQuietly(log);
                if (error != null) {
                    throw error instanceof CompletionException wrapped
                            ? wrapped : new CompletionException(error);
                }
                return new RunResult(exitCodeOf(result, tailer),
                        result.timedOut(), result.cancelled());
            });
            return new RunningProcess() {
                @Override
                public CompletableFuture<RunResult> completion() {
                    return completion;
                }

                @Override
                public void cancel() {
                    raw.cancel();
                }
            };
        } catch (IOException | RuntimeException e) {
            deleteQuietly(log);
            throw e;
        }
    }

    /** Marker only when the run ended normally; a timeout or cancel keeps the process code. */
    private static int exitCodeOf(RunResult result, LogTailer tailer) {
        if (result.timedOut() || result.cancelled()) {
            return result.exitCode();
        }
        return tailer.exitCode().orElse(result.exitCode());
    }

    private static Path createTempLog() throws IOException {
        Path log;
        try {
            log = Files.createTempFile(TEMP_DIR, TEMP_PREFIX, TEMP_SUFFIX);
        } catch (IOException e) {
            log = Files.createTempFile(TEMP_PREFIX, TEMP_SUFFIX);
        }
        restrictToOwner(log);
        return log;
    }

    /** Owner-only log: the redirected port output must not be world readable. */
    private static void restrictToOwner(Path log) throws IOException {
        try {
            Files.setPosixFilePermissions(log, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException e) {
            // non-POSIX filesystem: createTempFile already keeps the file owner-only
        }
    }

    private void deleteQuietly(Path log) {
        try {
            cleaner.delete(log);
        } catch (IOException e) {
            // root may still hold the file open after a kill; cleanup is best effort.
            LOG.log(Level.FINE, "Could not delete " + log, e);
        }
    }

    private boolean hasPasswordlessSudo() throws IOException, InterruptedException {
        ProcessOutput probe = runner.run(ProcessRequest.capture(
                SUDO, List.of("-n", "-v"), PROBE_TIMEOUT, 4 * 1024, 4 * 1024));
        return !probe.timedOut() && probe.exitCode() == 0;
    }

    private static ProcessRequest streaming(String program, List<String> args, Consumer<String> sink) {
        return ProcessRequest.streaming(program, args, PRIVILEGE_TIMEOUT, sink)
                .withEnvironment(CHILD_ENV);
    }

    private static String messageOf(IOException e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }
}
