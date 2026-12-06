package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.BulkPortInfoParser;
import com.drfits.ports.portsgui.core.CuratedCatalog;
import com.drfits.ports.portsgui.core.InstalledPortsParser;
import com.drfits.ports.portsgui.core.MacPortsCommands;
import com.drfits.ports.portsgui.core.PortCacheFingerprint;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortIndexScanner;
import com.drfits.ports.portsgui.core.sqlite.PortCache;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Fills the port cache from {@code port info}. The rebuild writes a new generation while the
 * previous one keeps answering reads; a failed process, a timeout or a cancelled run drops only
 * the half-written generation.
 *
 * <p>Three phases share one generation: installed ports, the bundled Popular ports, then the whole
 * catalogue. Each phase is flushed, so the app has useful data within a second while the full
 * catalogue streams in behind it.
 */
public final class PortCacheLoader {

    private static final Duration BULK_TIMEOUT = Duration.ofMinutes(5);
    private static final Duration VARIANT_TIMEOUT = Duration.ofSeconds(10);
    private static final int NAMES_PER_BATCH = 256;
    private static final int VARIANTS_WORKERS = 2;
    private static final int VARIANTS_WARM_LIMIT = 400;
    private static final int VARIANT_LIMIT = 64 * 1024;
    private static final int LIST_LIMIT = 2 * 1024 * 1024;
    private static final int STATUS_LIMIT = 64 * 1024;
    private static final Map<String, String> CHILD_ENV = Map.of("LC_ALL", "C", "LANG", "C");
    private static final Logger LOG = Logger.getLogger(PortCacheLoader.class.getName());

    private final Path executable;
    private final ProcessRunner runner;
    private final Executor executor;
    private final PortCache cache;
    private final Path sourcesRoot;
    private final CuratedCatalog catalog;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean pending = new AtomicBoolean();

    public PortCacheLoader(Path executable, ProcessRunner runner, Executor executor,
                           PortCache cache, Path sourcesRoot) {
        this(executable, runner, executor, cache, sourcesRoot, new CuratedCatalog());
    }

    PortCacheLoader(Path executable, ProcessRunner runner, Executor executor,
                    PortCache cache, Path sourcesRoot, CuratedCatalog catalog) {
        this.executable = Objects.requireNonNull(executable, "executable");
        this.runner = Objects.requireNonNull(runner, "runner");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.cache = Objects.requireNonNull(cache, "cache");
        this.sourcesRoot = sourcesRoot;
        this.catalog = Objects.requireNonNull(catalog, "catalog");
    }

    /** Kicks off the fingerprint check and, when it differs, one rebuild. Never blocks the caller. */
    public CompletableFuture<Void> refresh() {
        pending.set(true);
        return pump();
    }

    /** One rebuild at a time; a request that lands mid-run is remembered for the next check. */
    private CompletableFuture<Void> pump() {
        if (!pending.compareAndSet(true, false)) {
            return CompletableFuture.completedFuture(null);
        }
        if (!running.compareAndSet(false, true)) {
            pending.set(true);
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.runAsync(this::refreshBlocking, executor)
                .whenComplete((ignored, error) -> {
                    running.set(false);
                    if (pending.get()) {
                        pump();
                    }
                });
    }

    private void refreshBlocking() {
        if (!cache.enabled()) {
            return;
        }
        Optional<String> fingerprint = fingerprint();
        if (fingerprint.isEmpty()) {
            return;
        }
        if (fingerprint.get().equals(cache.activeFingerprint().orElse(""))) {
            return;
        }
        int generation = cache.beginGeneration();
        AtomicBoolean failed = new AtomicBoolean();
        AtomicInteger written = new AtomicInteger();
        try {
            List<String> installed = installedNames();
            warmPriority(generation, installed, failed, written);
            if (failed.get()) {
                cache.abandon(generation);
                return;
            }
            if (!bulk(generation, MacPortsCommands.bulkInfo(), failed, written) || failed.get()) {
                cache.abandon(generation);
                LOG.log(Level.FINE, "Port cache rebuild discarded: bulk run failed");
                return;
            }
            cache.commit(generation, fingerprint.get());
            LOG.log(Level.FINE, "Port cache generation {0} holds {1} ports",
                    new Object[]{generation, written.get()});
            // The variant warm-up takes tens of seconds; it must not hold the single-flight guard
            // that protects catalogue rebuilds.
            CompletableFuture.runAsync(() -> warmVariants(generation, installed), executor);
        } catch (IOException | RuntimeException failure) {
            cache.abandon(generation);
            LOG.log(Level.FINE, "Port cache rebuild failed", failure);
        }
    }

    /** Installed and Popular rows first, so the first click after launch is already cached. */
    private void warmPriority(int generation, List<String> installed, AtomicBoolean failed,
                              AtomicInteger written) throws IOException {
        for (List<String> batch : batches(installed)) {
            if (!cache.enabled()) {
                failed.set(true);
                return;
            }
            bulkOrOneByOne(generation, batch, failed, written);
            if (failed.get()) {
                return;
            }
        }
        cache.flush(generation);
        List<String> popular = catalog.entries().stream().map(CuratedCatalog.Entry::name).toList();
        if (!popular.isEmpty()) {
            bulkOrOneByOne(generation, popular, failed, written);
            cache.flush(generation);
        }
    }

    /**
     * One batched run per name block; an unknown name aborts the remainder of a batch, so the
     * block is retried one name at a time and the casualties are skipped.
     */
    private void bulkOrOneByOne(int generation, List<String> names, AtomicBoolean failed,
                                AtomicInteger written) throws IOException {
        if (names.isEmpty()) {
            return;
        }
        if (bulk(generation, MacPortsCommands.bulkInfo(names), failed, written)) {
            return;
        }
        for (String name : names) {
            if (failed.get() || !cache.enabled()) {
                return;
            }
            bulk(generation, MacPortsCommands.bulkInfo(List.of(name)), failed, written);
        }
    }

    /** Variants for installed and Popular ports, so those clicks need no process. */
    private void warmVariants(int generation, List<String> installed) {
        LinkedHashSet<String> names = new LinkedHashSet<>(installed);
        for (CuratedCatalog.Entry entry : catalog.entries()) {
            names.add(entry.name());
        }
        List<String> warm = names.stream().limit(VARIANTS_WARM_LIMIT).toList();
        if (warm.isEmpty()) {
            return;
        }
        java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newFixedThreadPool(VARIANTS_WORKERS, runnable -> {
                    Thread thread = new Thread(runnable, "ports-variants-warm");
                    thread.setDaemon(true);
                    return thread;
                });
        try {
            CompletableFuture<?>[] tasks = warm.stream()
                    .map(name -> CompletableFuture.runAsync(
                            () -> warmVariantsOne(generation, name), pool))
                    .toArray(CompletableFuture[]::new);
            CompletableFuture.allOf(tasks).join();
        } finally {
            pool.shutdown();
        }
    }

    /** One {@code port variants} call; failure of one port never stops the rest. */
    private void warmVariantsOne(int generation, String name) {
        try {
            if (!cache.enabled() || !cache.isActive(generation)
                    || cache.variantsText(name).isPresent()) {
                return;
            }
            ProcessOutput output = runner.run(ProcessRequest.capture(executable.toString(),
                    MacPortsCommands.variants(name), VARIANT_TIMEOUT,
                    VARIANT_LIMIT, STATUS_LIMIT).withEnvironment(CHILD_ENV));
            if (output.exitCode() != 0) {
                return;
            }
            cache.putVariants(generation, name,
                    String.join("\n", output.stdout().lines().toList()));
        } catch (IOException | RuntimeException failure) {
            LOG.log(Level.FINE, "Variant warm-up skipped " + name, failure);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** Streams one bulk process into the generation; false when the process failed. */
    private boolean bulk(int generation, List<String> argv, AtomicBoolean failed,
                         AtomicInteger written) throws IOException {
        RunningProcess process = runner.startStreaming(ProcessRequest.streaming(
                executable.toString(), argv, BULK_TIMEOUT, line -> {
                    if (failed.get()) {
                        return;
                    }
                    BulkPortInfoParser.parse(line).ifPresent(port -> {
                        try {
                            cache.put(generation, port);
                            written.incrementAndGet();
                        } catch (RuntimeException failure) {
                            failed.set(true);
                        }
                    });
                }).withEnvironment(CHILD_ENV));
        RunResult result = process.completion().join();
        return result.exitCode() == 0 && !result.cancelled();
    }

    /** Names from the local registry, deduplicated in report order; empty when it cannot be read. */
    private List<String> installedNames() {
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(executable.toString(),
                    MacPortsCommands.installed(), BULK_TIMEOUT, LIST_LIMIT, STATUS_LIMIT)
                    .withEnvironment(CHILD_ENV));
            if (output.exitCode() != 0) {
                return List.of();
            }
            LinkedHashSet<String> names = new LinkedHashSet<>();
            for (PortEntry entry : InstalledPortsParser.parse(output.stdout().lines().toList())) {
                names.add(entry.name());
            }
            return List.copyOf(names);
        } catch (IOException failure) {
            LOG.log(Level.FINE, "Installed names unavailable for the cache warm-up", failure);
            return List.of();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }

    private static List<List<String>> batches(List<String> names) {
        List<List<String>> batches = new ArrayList<>();
        for (int start = 0; start < names.size(); start += NAMES_PER_BATCH) {
            batches.add(List.copyOf(names.subList(start,
                    Math.min(names.size(), start + NAMES_PER_BATCH))));
        }
        return batches;
    }

    /** Index digest plus the MacPorts version and the schema; empty when no index is readable. */
    private Optional<String> fingerprint() {
        Path index = new PortIndexScanner(sourcesRoot).newestFile().orElse(null);
        if (index == null) {
            return Optional.empty();
        }
        String tool = new MacPortsVersionProbe(runner).version(executable).orElse("");
        return PortCacheFingerprint.of(index, tool, PortCache.SCHEMA);
    }
}
