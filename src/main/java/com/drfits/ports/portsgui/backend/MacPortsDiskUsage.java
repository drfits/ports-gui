package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.DiskUsage;
import com.drfits.ports.portsgui.core.DiskUsageScanner;
import com.drfits.ports.portsgui.core.NioDirectorySizes;
import com.drfits.ports.portsgui.core.PrefixLayout;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Real disk-usage adapter: resolves the prefix layout from the located {@code port} executable
 * and runs {@link DiskUsageScanner} on the shared virtual-thread executor. Sizes come from a
 * read-only {@code du} process ({@link DuDirectorySizes}) with a NIO logical fallback.
 */
public final class MacPortsDiskUsage implements DiskUsagePort {

    private final DiskUsageScanner scanner;
    private final Executor executor;

    public MacPortsDiskUsage(PrefixLayout layout, Executor executor) {
        this.scanner = new DiskUsageScanner(Objects.requireNonNull(layout, "layout"),
                new DuDirectorySizes(new NioDirectorySizes()));
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    @Override
    public CompletableFuture<DiskUsage> scan(Set<String> activeKeys) {
        Set<String> keys = Set.copyOf(activeKeys == null ? Set.of() : activeKeys);
        return CompletableFuture.supplyAsync(() -> scanner.scan(keys), executor);
    }

    /**
     * Strict layout resolution: canonical executable path, {@code …/bin/port} shape, and an
     * existing {@code <prefix>/var/macports}. Anything else is unavailable, never {@code /opt/local}.
     */
    public static Optional<PrefixLayout> resolveLayout(Path executable) {
        if (executable == null) {
            return Optional.empty();
        }
        Path real;
        try {
            real = executable.toRealPath();
        } catch (IOException e) {
            real = executable.toAbsolutePath().normalize();
        }
        return PrefixLayout.fromExecutable(real)
                .filter(layout -> Files.isDirectory(layout.macPortsRoot()));
    }
}
