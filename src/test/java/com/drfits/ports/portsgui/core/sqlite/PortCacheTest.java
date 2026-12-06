package com.drfits.ports.portsgui.core.sqlite;

import com.drfits.ports.portsgui.core.PortMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class PortCacheTest {

    @TempDir
    Path temp;

    @Test
    void aGenerationServesPortsAndDependentsOnlyAfterTheCommit() {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        try (PortCache cache = new PortCache(temp.resolve("ports.sqlite"))) {
            assertTrue(cache.find("zlib").isEmpty());
            assertTrue(cache.activeFingerprint().isEmpty());

            int generation = cache.beginGeneration();
            cache.put(generation, port("zlib", List.of("gmake"), List.of("bzip2")));
            cache.put(generation, port("aom", List.of(), List.of("zlib")));

            assertTrue(cache.find("zlib").isEmpty(), "rows are invisible until the batch commits");
            cache.flush(generation);

            assertTrue(cache.find("zlib").isPresent(),
                    "a flushed batch is readable before the final commit");
            assertEquals(List.of("aom"), cache.dependents("zlib"));
            cache.commit(generation, "fingerprint-1");

            assertTrue(cache.activeFingerprint().orElseThrow().equals("fingerprint-1"));
            PortMetadata zlib = cache.find("zlib").orElseThrow();
            assertEquals("1.3.1", zlib.version());
            assertEquals(List.of("gmake"), zlib.buildDependencies());
            assertEquals(List.of("aom"), cache.dependents("zlib"));
            assertTrue(cache.dependents("missing").isEmpty());
            assertEquals(2, cache.size());
        }
    }

    @Test
    void aNewGenerationReplacesTheOldOneAndAbandonLeavesItAlone() {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        try (PortCache cache = new PortCache(temp.resolve("again.sqlite"))) {
            int first = cache.beginGeneration();
            cache.put(first, port("zlib", List.of(), List.of()));
            cache.commit(first, "one");

            int abandoned = cache.beginGeneration();
            cache.put(abandoned, port("lost", List.of(), List.of()));
            cache.abandon(abandoned);
            assertEquals("one", cache.activeFingerprint().orElseThrow());
            assertTrue(cache.find("lost").isEmpty());
            assertEquals(1, cache.size());

            int second = cache.beginGeneration();
            cache.put(second, port("aom", List.of(), List.of()));
            cache.commit(second, "two");

            assertEquals("two", cache.activeFingerprint().orElseThrow());
            assertTrue(cache.find("zlib").isEmpty(), "the old generation was pruned");
            assertTrue(cache.find("aom").isPresent());
            assertEquals(1, cache.size());
        }
    }

    @Test
    void aSecondConnectionSeesTheActiveGeneration() {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        Path file = temp.resolve("shared.sqlite");
        try (PortCache writer = new PortCache(file)) {
            int generation = writer.beginGeneration();
            writer.put(generation, port("zlib", List.of(), List.of()));
            writer.commit(generation, "shared");

            try (PortCache reader = new PortCache(file)) {
                assertEquals("shared", reader.activeFingerprint().orElseThrow());
                assertTrue(reader.find("zlib").isPresent());
            }
        }
    }

    @Test
    void descriptionsComeFromTheActiveGenerationAndFromAFlushedBatch() {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        try (PortCache cache = new PortCache(temp.resolve("descriptions.sqlite"))) {
            int first = cache.beginGeneration();
            cache.put(first, port("zlib", List.of(), List.of()));
            cache.commit(first, "one");

            assertEquals(Map.of("zlib", "summary"),
                    cache.descriptions(Set.of("zlib", "missing")));

            int building = cache.beginGeneration();
            cache.put(building, port("xz", List.of(), List.of()));
            cache.flush(building);

            assertEquals(Map.of("xz", "summary"), cache.descriptions(Set.of("xz")),
                    "the building generation answers before the final commit");
            assertTrue(cache.descriptions(Set.of()).isEmpty());
        }
    }

    @Test
    void variantsTextIsScopedToItsGenerationAndDroppedWithIt() {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        try (PortCache cache = new PortCache(temp.resolve("variants.sqlite"))) {
            int first = cache.beginGeneration();
            cache.put(first, port("zlib", List.of(), List.of()));
            cache.commit(first, "one");
            cache.putVariants(first, "zlib", "[+]universal: Build for multiple architectures");

            assertEquals(Optional.of("[+]universal: Build for multiple architectures"),
                    cache.variantsText("zlib"));
            cache.putVariants(first, "novariants", "");
            assertEquals(Optional.of(""), cache.variantsText("novariants"),
                    "a port without variants is cached too");
            assertTrue(cache.variantsText("missing").isEmpty());

            int second = cache.beginGeneration();
            cache.put(second, port("zlib", List.of(), List.of()));
            cache.commit(second, "two");

            assertTrue(cache.variantsText("zlib").isEmpty(),
                    "a new generation starts without stale variant text");
        }
    }

    @Test
    void clearDropsEveryRowAndAllowsAFreshGeneration() {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        try (PortCache cache = new PortCache(temp.resolve("clear.sqlite"))) {
            int first = cache.beginGeneration();
            cache.put(first, port("zlib", List.of("gmake"), List.of("bzip2")));
            cache.commit(first, "one");
            cache.putVariants(first, "zlib", "[+]universal: Build for multiple architectures");
            assertEquals(1, cache.size());

            cache.clear();

            assertTrue(cache.find("zlib").isEmpty());
            assertEquals(0, cache.size());
            assertTrue(cache.activeFingerprint().isEmpty());
            assertTrue(cache.variantsText("zlib").isEmpty());
            assertTrue(cache.descriptions(Set.of("zlib")).isEmpty());

            int second = cache.beginGeneration();
            cache.put(second, port("zlib", List.of(), List.of()));
            cache.commit(second, "two");
            assertEquals(1, cache.size());
            assertEquals("two", cache.activeFingerprint().orElseThrow());
        }
    }

    @Test
    void disabledCacheAnswersLikeAnEmptyStoreAndTakesNoDiskSpace() {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        Path file = temp.resolve("disabled.sqlite");
        try (PortCache cache = new PortCache(file)) {
            int gen = cache.beginGeneration();
            cache.put(gen, port("zlib", List.of("gmake"), List.of("bzip2")));
            cache.commit(gen, "one");
            cache.putVariants(gen, "zlib", "[+]universal: Build for multiple architectures");
            assertTrue(cache.find("zlib").isPresent());
            assertTrue(Files.exists(file));

            cache.setEnabled(false);

            assertTrue(cache.find("zlib").isEmpty());
            assertTrue(cache.descriptions(Set.of("zlib")).isEmpty());
            assertTrue(cache.variantsText("zlib").isEmpty());
            assertTrue(cache.dependents("gmake").isEmpty());
            assertEquals(0, cache.size(), "a disabled cache owns no rows");
            assertFalse(Files.exists(file), "a disabled cache leaves no database behind");
            assertFalse(Files.exists(file.resolveSibling(file.getFileName() + "-wal")));
            assertFalse(Files.exists(file.resolveSibling(file.getFileName() + "-shm")));
            assertFalse(cache.enabled());

            cache.setEnabled(true);
            assertTrue(cache.find("zlib").isEmpty(), "enabling starts from an empty cache");
            int second = cache.beginGeneration();
            cache.put(second, port("zlib", List.of(), List.of()));
            cache.commit(second, "two");
            assertTrue(cache.find("zlib").isPresent());
        }
    }

    @Test
    void unknownPortsAndBlankNamesAreSafe() {
        assumeTrue(NativeSqlite.isAvailable(), "system SQLite is required");
        try (PortCache cache = new PortCache(temp.resolve("empty.sqlite"))) {
            assertEquals(Optional.empty(), cache.find("not-installed"));
            assertEquals(Optional.empty(), cache.find(""));
            assertFalse(cache.dependents(null).iterator().hasNext());
            assertEquals(0, cache.size());
        }
    }

    private static PortMetadata port(String name, List<String> build, List<String> runtime) {
        return new PortMetadata(name, "1.3.1", "0", List.of("devel"), List.of("darwin"),
                "https://example.org", "Zlib", List.of("nobody"), "summary", "long",
                List.of("universal"), build, runtime);
    }
}
