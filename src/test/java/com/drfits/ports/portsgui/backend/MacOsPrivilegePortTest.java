package com.drfits.ports.portsgui.backend;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Contract of the macOS privilege adapter: adapter choice, cleanup, cancellation, bounds. */
class MacOsPrivilegePortTest {

    private static final String PORT = "/opt/local/bin/port";
    private static final List<String> UPGRADE_ZLIB = List.of(PORT, "upgrade", "zlib");

    @Test
    void passwordlessSudoRunsTheChainWithoutARedirectWrapper() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0, "", "", false));

        port(runner).start(List.of(UPGRADE_ZLIB), line -> { }).join();

        assertEquals("/usr/bin/sudo", runner.lastStreaming.executable());
        assertEquals(List.of("-n", "/bin/sh", "-c",
                "/opt/local/bin/port upgrade zlib"), runner.lastStreaming.args());
        assertEquals(4, runner.lastStreaming.args().size());
        assertEquals("C", runner.lastStreaming.environment().get("LC_ALL"));
    }

    @Test
    void sudoFailureFallsBackToTheOsascriptPrompt() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(1, "", "password required", false));

        port(runner).start(List.of(List.of(PORT, "selfupdate")), line -> { }).join();

        assertEquals("/usr/bin/osascript", runner.lastStreaming.executable());
        assertEquals("-e", runner.lastStreaming.args().get(0));
        String script = runner.lastStreaming.args().get(1);
        assertTrue(script.startsWith("do shell script \""), script);
        assertTrue(script.contains("/opt/local/bin/port selfupdate"), script);
        assertFalse(script.contains(" -v "), script);
        assertTrue(script.endsWith("\" with administrator privileges"), script);
        assertTrue(runner.lastStreaming.mergeStderr());
    }

    @Test
    void osascriptScriptRedirectsToATempLogThatIsAlreadyGoneAtCompletion() {
        ScriptRunner runner = new ScriptRunner(true);

        port(runner).start(List.of(UPGRADE_ZLIB), line -> { }).join();

        String script = runner.lastStreaming.args().get(1);
        assertTrue(script.startsWith("do shell script \""), script);
        assertTrue(script.contains("export LC_ALL=C LANG=C;"), script);
        assertTrue(script.contains("/opt/local/bin/port upgrade zlib"), script);
        assertTrue(script.contains("> '" + runner.logPath + "' 2>&1"), script);
        assertTrue(script.contains("__PORTSGUI_RC__=$rc"), script);
        assertTrue(script.endsWith("\" with administrator privileges"), script);
        assertEquals(1, occurrences(script, "do shell script"),
                "exactly one native authorization prompt");
        assertTrue(runner.logExistedAtStart, "the log exists before osascript starts");
        assertFalse(Files.exists(runner.logPath), "log deleted before completion resolves");
    }

    @Test
    void tempLogIsOwnerOnlyOnPosixFilesystems() {
        Assumptions.assumeTrue(
                FileSystems.getDefault().supportedFileAttributeViews().contains("posix"),
                "POSIX permissions are required");
        ScriptRunner runner = new ScriptRunner(true);

        port(runner).start(List.of(UPGRADE_ZLIB), line -> { }).join();

        assertEquals(PosixFilePermissions.fromString("rw-------"), runner.logPermissions,
                "the redirect log must not be readable by group or others");
    }

    @Test
    void markerSuppliesTheRealExitCodeAndStreamsLines() throws IOException {
        ScriptRunner runner = new ScriptRunner(false);
        List<String> lines = new ArrayList<>();
        RunningProcess process = port(runner).start(List.of(UPGRADE_ZLIB), lines::add).join();

        runner.writeLog("--->  Upgrading zlib\n" + PrivilegedCommand.RC_MARKER + "=64\n");
        runner.finish(1, false);

        RunResult result = process.completion().join();

        assertEquals(64, result.exitCode());
        assertFalse(result.timedOut());
        assertEquals(List.of("--->  Upgrading zlib"), lines);
        assertFalse(Files.exists(runner.logPath), "log deleted before completion resolves");
    }

    @Test
    void timedOutRunKeepsItsExitCodeDrainsTheFragmentAndDeletesTheLog() throws IOException {
        ScriptRunner runner = new ScriptRunner(false);
        List<String> lines = new ArrayList<>();
        RunningProcess process = port(runner).start(List.of(UPGRADE_ZLIB), lines::add).join();

        runner.writeLog("partial line");
        runner.finish(-1, true);

        RunResult result = process.completion().join();

        assertEquals(-1, result.exitCode());
        assertTrue(result.timedOut());
        assertEquals(List.of("partial line"), lines);
        assertFalse(Files.exists(runner.logPath));
    }

    @Test
    void cancelledRunKeepsTheRawCodeAndDeletesTheLog() throws IOException {
        ScriptRunner runner = new ScriptRunner(false);
        List<String> lines = new ArrayList<>();
        RunningProcess process = port(runner).start(List.of(UPGRADE_ZLIB), lines::add).join();

        runner.writeLog(PrivilegedCommand.RC_MARKER + "=0\n");
        runner.finish(130, false, true);

        RunResult result = process.completion().join();

        assertEquals(130, result.exitCode(), "a cancelled run keeps the raw process code");
        assertTrue(result.cancelled());
        assertTrue(lines.isEmpty(), "the marker is never streamed");
        assertFalse(Files.exists(runner.logPath));
    }

    @Test
    void cancelForwardsToTheRunningProcess() throws IOException {
        ScriptRunner runner = new ScriptRunner(false);

        RunningProcess process = port(runner).start(List.of(UPGRADE_ZLIB), line -> { }).join();
        process.cancel();

        assertTrue(runner.cancelled, "cancel must reach the underlying process");

        runner.finish(130, false, true);
        assertTrue(process.completion().join().cancelled());
        assertFalse(Files.exists(runner.logPath));
    }

    @Test
    void failingLogDeleteDoesNotThrowOrChangeTheOutcome() throws IOException {
        ScriptRunner runner = new ScriptRunner(false);
        List<String> lines = new ArrayList<>();
        Set<Thread> tailsBefore = tailThreads();
        MacOsPrivilegePort port = new MacOsPrivilegePort(runner, Runnable::run, path -> {
            throw new IOException("read-only parent");
        });
        RunningProcess process = port.start(List.of(UPGRADE_ZLIB), lines::add).join();

        runner.writeLog("--->  Upgrading zlib\n" + PrivilegedCommand.RC_MARKER + "=64\n");
        runner.finish(1, false);

        RunResult result = process.completion().join();

        assertEquals(64, result.exitCode());
        assertFalse(result.timedOut());
        assertEquals(List.of("--->  Upgrading zlib"), lines);
        assertTrue(Files.exists(runner.logPath), "the seam refused the delete");
        assertNoNewTailThread(tailsBefore);
        Files.deleteIfExists(runner.logPath);
    }

    @Test
    void exceptionalCompletionStopsTheTailAndDeletesTheLog() throws IOException {
        ScriptRunner runner = new ScriptRunner(false);
        List<String> lines = new ArrayList<>();
        Set<Thread> tailsBefore = tailThreads();
        RunningProcess process = port(runner).start(List.of(UPGRADE_ZLIB), lines::add).join();

        runner.writeLog("--->  Upgrading zlib\n");
        runner.fail(new IOException("reader died"));

        CompletionException error = assertThrows(CompletionException.class,
                () -> process.completion().join());

        assertInstanceOf(IOException.class, error.getCause());
        assertEquals("reader died", error.getCause().getMessage());
        assertFalse(Files.exists(runner.logPath), "log deleted on an exceptional completion");
        assertNoNewTailThread(tailsBefore);
    }

    @Test
    void startFailureDeletesTheTempLog() {
        ScriptRunner runner = new ScriptRunner(true);
        runner.failStart(new IOException("osascript missing"));

        CompletionException error = assertThrows(CompletionException.class,
                () -> port(runner).start(List.of(List.of(PORT, "selfupdate")), line -> { }).join());

        assertTrue(error.getCause().getMessage().contains("osascript missing"));
        assertNotNull(runner.logPath);
        assertFalse(Files.exists(runner.logPath), "no temp log may leak on start failure");
    }

    private static MacOsPrivilegePort port(ProcessRunner runner) {
        return new MacOsPrivilegePort(runner, Runnable::run);
    }

    private static Set<Thread> tailThreads() {
        Set<Thread> found = new HashSet<>();
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.isAlive() && thread.getName().equals("ports-gui-tail")) {
                found.add(thread);
            }
        }
        return found;
    }

    private static void assertNoNewTailThread(Set<Thread> before) {
        Set<Thread> stray = tailThreads();
        stray.removeAll(before);
        assertTrue(stray.isEmpty(), "no tail thread may survive: " + stray);
    }

    private static int occurrences(String text, String token) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    /** Passwordless probe fails and osascript is used; owns the real temp log the port creates. */
    private static final class ScriptRunner implements ProcessRunner {

        private static final Pattern REDIRECT = Pattern.compile("> '([^']*)' 2>&1");

        private final boolean autoFinish;
        private final CompletableFuture<RunResult> completion = new CompletableFuture<>();
        private Path logPath;
        private boolean logExistedAtStart;
        private Set<PosixFilePermission> logPermissions = Set.of();
        private ProcessRequest lastStreaming;
        private IOException startFailure;
        private boolean cancelled;

        private ScriptRunner(boolean autoFinish) {
            this.autoFinish = autoFinish;
        }

        @Override
        public ProcessOutput run(ProcessRequest request) {
            return new ProcessOutput(1, "", "password required", false);
        }

        @Override
        public RunningProcess startStreaming(ProcessRequest request) throws IOException {
            lastStreaming = request;
            Matcher redirect = REDIRECT.matcher(request.args().get(1));
            if (!redirect.find()) {
                throw new IOException("no redirect in script: " + request.args().get(1));
            }
            logPath = Path.of(redirect.group(1));
            logExistedAtStart = Files.exists(logPath);
            try {
                logPermissions = Files.getPosixFilePermissions(logPath);
            } catch (UnsupportedOperationException e) {
                logPermissions = Set.of();
            }
            if (startFailure != null) {
                throw startFailure;
            }
            if (autoFinish) {
                completion.complete(new RunResult(0, false, false));
            }
            return new RunningProcess() {
                @Override
                public CompletableFuture<RunResult> completion() {
                    return completion;
                }

                @Override
                public void cancel() {
                    cancelled = true;
                }
            };
        }

        private void writeLog(String text) throws IOException {
            Files.writeString(logPath, text);
        }

        private void finish(int exitCode, boolean timedOut) {
            completion.complete(new RunResult(exitCode, timedOut, false));
        }

        private void finish(int exitCode, boolean timedOut, boolean cancelled) {
            completion.complete(new RunResult(exitCode, timedOut, cancelled));
        }

        private void fail(IOException error) {
            completion.completeExceptionally(error);
        }

        private void failStart(IOException error) {
            startFailure = error;
        }
    }

    private static final class FakeRunner implements ProcessRunner {

        private final ProcessOutput output;
        private ProcessRequest lastStreaming;

        private FakeRunner(ProcessOutput output) {
            this.output = output;
        }

        @Override
        public ProcessOutput run(ProcessRequest request) {
            return output;
        }

        @Override
        public RunningProcess startStreaming(ProcessRequest request) {
            lastStreaming = request;
            return new RunningProcess() {
                private final CompletableFuture<RunResult> completion =
                        CompletableFuture.completedFuture(new RunResult(0, false, false));

                @Override
                public CompletableFuture<RunResult> completion() {
                    return completion;
                }

                @Override
                public void cancel() {
                    // finished
                }
            };
        }
    }
}
