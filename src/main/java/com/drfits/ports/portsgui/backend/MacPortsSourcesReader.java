package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.MacPortsSources;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Read-only {@code sources.conf} reader for the Settings card (#8). The file is small in practice
 * but the reader still refuses files above 64 KB and caps retained lines at 256 before delegating
 * to {@link MacPortsSources#parse(List)}. Missing, unreadable or oversized files become
 * {@link MacPortsSources#unreadable()} – never an exception, never a guessed source list.
 */
public final class MacPortsSourcesReader {

    static final long MAX_BYTES = 64L * 1024;
    static final int MAX_LINES = 256;

    public MacPortsSources read(Path sourcesConf) {
        if (sourcesConf == null) {
            return MacPortsSources.unreadable();
        }
        try {
            if (!Files.isRegularFile(sourcesConf) || Files.size(sourcesConf) > MAX_BYTES) {
                return MacPortsSources.unreadable();
            }
            List<String> lines = Files.readAllLines(sourcesConf, StandardCharsets.UTF_8);
            if (lines.size() > MAX_LINES) {
                lines = List.copyOf(lines.subList(0, MAX_LINES));
            }
            return new MacPortsSources(MacPortsSources.parse(lines).entries(), true);
        } catch (IOException | RuntimeException unreadable) {
            return MacPortsSources.unreadable();
        }
    }
}
