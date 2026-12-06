package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Read side of the port catalogue cache. Implementations are read-only here; the loader writes
 * generations through its own type. Every method is safe to call from an I/O thread.
 */
public interface PortMetadataStore {

    /** Static metadata for one port, or empty when the active generation does not know it. */
    Optional<PortMetadata> find(String name);

    /** Ports that depend on {@code dependency}; empty when the cache has no catalogue yet. */
    List<String> dependents(String dependency);

    /** Short descriptions for the known names; names outside the cache are simply absent. */
    default Map<String, String> descriptions(Set<String> names) {
        return Map.of();
    }

    /** Raw {@code port variants} output for one port, when the cache warmed it. */
    default Optional<String> variantsText(String name) {
        return Optional.empty();
    }

    /** A store that knows nothing: used when the cache could not be opened. */
    static PortMetadataStore empty() {
        return new PortMetadataStore() {
            @Override
            public Optional<PortMetadata> find(String name) {
                return Optional.empty();
            }

            @Override
            public List<String> dependents(String dependency) {
                return List.of();
            }
        };
    }
}
