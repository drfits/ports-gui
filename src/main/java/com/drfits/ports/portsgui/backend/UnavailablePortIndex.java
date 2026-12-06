package com.drfits.ports.portsgui.backend;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** Honest unknown state when no MacPorts tree exists on this host. */
public final class UnavailablePortIndex implements PortIndexPort {

    @Override
    public CompletableFuture<Optional<Instant>> newest() {
        return CompletableFuture.completedFuture(Optional.empty());
    }
}
