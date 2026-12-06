package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.PortIndexScanner;
import com.drfits.ports.portsgui.core.PortIndexStamp;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Real PortIndex adapter: the bounded scanner on the shared background executor. */
public final class MacPortsPortIndex implements PortIndexPort {

    private final PortIndexScanner scanner;
    private final Executor executor;

    public MacPortsPortIndex(Path sourcesRoot, Executor executor) {
        this.scanner = new PortIndexScanner(Objects.requireNonNull(sourcesRoot, "sourcesRoot"));
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    @Override
    public CompletableFuture<Optional<Instant>> newest() {
        return CompletableFuture.supplyAsync(scanner::newest, executor);
    }

    @Override
    public CompletableFuture<Optional<PortIndexStamp>> newestStamp() {
        return CompletableFuture.supplyAsync(scanner::newestStamp, executor);
    }
}
