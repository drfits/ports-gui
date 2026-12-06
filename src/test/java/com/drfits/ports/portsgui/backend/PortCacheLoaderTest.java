package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.sqlite.NativeSqlite;
import com.drfits.ports.portsgui.core.sqlite.PortCache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PortCacheLoaderTest {

    private static final String BULK = "port -q info --index --line";

    @TempDir
    Path temp;

    @Test
    void oneBulkRunFillsTheCacheAndASecondRefreshWithTheSameIndexDoesNothing() throws IOException {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        Path sources = sourcesRoot("index-1");
        try (PortCache cache = new PortCache(temp.resolve("ports.sqlite"))) {
            BulkRunner runner = new BulkRunner(0, List.of(line("zlib", "1.3.1"),
                    line("aom", "3.15.1")));
            PortCacheLoader loader = new PortCacheLoader(Path.of("/opt/local/bin/port"), runner,
                    Runnable::run, cache, sources);

            loader.refresh().join();

            assertTrue(cache.activeFingerprint().isPresent());
            assertEquals(2, cache.size());
            assertTrue(cache.find("zlib").isPresent());
            assertEquals(2, runner.bulkRuns(),
                    "one Popular batch plus the whole-catalogue run; no installed names here");

            loader.refresh().join();

            assertEquals(2, runner.bulkRuns(), "the same Index fingerprint skips the rebuild");
            assertEquals(2, cache.size());
        }
    }

    @Test
    void aChangedIndexStartsANewGenerationAndAFailedRunKeepsTheOldOne() throws IOException {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        Path sources = sourcesRoot("index-1");
        try (PortCache cache = new PortCache(temp.resolve("rebuild.sqlite"))) {
            new PortCacheLoader(Path.of("/opt/local/bin/port"),
                    new BulkRunner(0, List.of(line("zlib", "1.3.1"))),
                    Runnable::run, cache, sources).refresh().join();
            assertEquals(1, cache.size());

            Files.writeString(index(sources), "changed index");
            BulkRunner failing = new BulkRunner(1, List.of(line("aom", "3.15.1")));
            new PortCacheLoader(Path.of("/opt/local/bin/port"), failing, Runnable::run, cache,
                    sources).refresh().join();

            assertEquals(1, cache.size(), "a failed rebuild leaves the old generation serving");
            assertTrue(cache.find("zlib").isPresent());
            assertTrue(cache.find("aom").isEmpty());
        }
    }

    private static Path sourcesRoot(String content) throws IOException {
        Path root = Files.createTempDirectory("sources");
        Path file = root.resolve(
                "rsync.macports.org/macports/release/tarballs/ports/PortIndex");
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return root;
    }

    private static Path index(Path sourcesRoot) {
        return sourcesRoot.resolve(
                "rsync.macports.org/macports/release/tarballs/ports/PortIndex");
    }

    private static String line(String name, String version) {
        return String.join("\t", name, version, "0", "devel", "darwin",
                "https://example.org", "Zlib", "nobody", "summary", "long",
                "universal", "", "", "", "", "", "", "");
    }

    private static final class BulkRunner implements ProcessRunner {

        private final int exit;
        private final List<String> lines;
        private int bulkRuns;

        private BulkRunner(int exit, List<String> lines) {
            this.exit = exit;
            this.lines = lines;
        }

        private int bulkRuns() {
            return bulkRuns;
        }

        @Override
        public ProcessOutput run(ProcessRequest request) {
            return new ProcessOutput(0, "Version: 2.12.7", "", false);
        }

        @Override
        public RunningProcess startStreaming(ProcessRequest request) {
            bulkRuns++;
            assertTrue(String.join(" ", request.command()).contains(BULK),
                    "unexpected streaming command: " + request.command());
            lines.forEach(line -> request.lineConsumer().accept(line));
            CompletableFuture<RunResult> completion =
                    CompletableFuture.completedFuture(new RunResult(exit, false, false));
            return new RunningProcess() {
                @Override
                public CompletableFuture<RunResult> completion() {
                    return completion;
                }

                @Override
                public void cancel() {
                }
            };
        }
    }
}
