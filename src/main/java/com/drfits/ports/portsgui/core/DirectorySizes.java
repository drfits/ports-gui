package com.drfits.ports.portsgui.core;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

/**
 * Measures allocated bytes per directory under a root in one bounded pass. Implementations are
 * responsible for hardlink de-duplication, the entry cap and the timeout; the caller only
 * classifies the returned directory sizes.
 */
public interface DirectorySizes {

    /**
     * @param root existing directory to measure
     * @param depth maximum directory depth relative to {@code root} (0 = root only)
     * @param maxEntries cap on measured entries; the result is marked incomplete past it
     * @param timeout wall-clock budget; the measurement is cut short when exceeded
     */
    Result measure(Path root, int depth, int maxEntries, Duration timeout);

    /** Allocated bytes per directory; {@code complete=false} means the result is a lower bound. */
    record Result(Map<Path, Long> bytesByDirectory, boolean complete) {

        public Result {
            bytesByDirectory = Map.copyOf(bytesByDirectory);
        }

        public long bytes(Path directory) {
            return bytesByDirectory.getOrDefault(directory, 0L);
        }
    }
}
