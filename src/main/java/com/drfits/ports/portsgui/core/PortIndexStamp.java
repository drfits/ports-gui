package com.drfits.ports.portsgui.core;

import java.time.Instant;
import java.util.Objects;

/**
 * One read-only PortIndex observation: when the winning file was last modified and which kind of
 * source it came from. Pure value; nothing here opens the registry or starts a process.
 */
public record PortIndexStamp(Instant modified, Source source) {

    /** Where the winning {@code PortIndex} file lives. */
    public enum Source {
        /** rsync {@code tarballs/ports/PortIndex} candidate. */
        RSYNC_TARBALL,
        /** File discovered by the bounded sources-tree walk. */
        SOURCES_TREE,
        /** Older adapters only report a timestamp. */
        UNKNOWN
    }

    public PortIndexStamp {
        Objects.requireNonNull(modified, "modified");
        source = source == null ? Source.UNKNOWN : source;
    }
}
