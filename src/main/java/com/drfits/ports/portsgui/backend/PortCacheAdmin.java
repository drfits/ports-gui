package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.sqlite.PortCache;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/** {@link CacheAdminPort} over the SQLite file, including its WAL sidecars. */
public final class PortCacheAdmin implements CacheAdminPort {

    private final PortCache cache;
    private final Runnable onEnabled;

    public PortCacheAdmin(PortCache cache) {
        this(cache, null);
    }

    /** {@code onEnabled} runs after the switch flips on, so the catalogue can warm again. */
    public PortCacheAdmin(PortCache cache, Runnable onEnabled) {
        this.cache = Objects.requireNonNull(cache, "cache");
        this.onEnabled = onEnabled;
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public long sizeBytes() {
        Path file = cache.file();
        return size(file)
                + size(file.resolveSibling(file.getFileName() + "-wal"))
                + size(file.resolveSibling(file.getFileName() + "-shm"));
    }

    @Override
    public boolean enabled() {
        return cache.enabled();
    }

    @Override
    public void setEnabled(boolean enabled) {
        cache.setEnabled(enabled);
        if (enabled && onEnabled != null) {
            onEnabled.run();
        }
    }

    @Override
    public void clear() {
        cache.clear();
    }

    private static long size(Path file) {
        try {
            return Files.exists(file) ? Files.size(file) : 0L;
        } catch (IOException | RuntimeException unreadable) {
            return 0L;
        }
    }
}
