package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.PortIndexStamp;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Read-only freshness port for the MacPorts PortIndex. Implementations never need root and never
 * open the registry; an unreadable tree yields an empty result instead of an error.
 */
public interface PortIndexPort {

    CompletableFuture<Optional<Instant>> newest();

    /**
     * Timestamp plus the winning source kind. Adapters that only resolve a timestamp keep working
     * and report {@link PortIndexStamp.Source#UNKNOWN}.
     */
    default CompletableFuture<Optional<PortIndexStamp>> newestStamp() {
        return newest().thenApply(stamp -> stamp.map(modified ->
                new PortIndexStamp(modified, PortIndexStamp.Source.UNKNOWN)));
    }
}
