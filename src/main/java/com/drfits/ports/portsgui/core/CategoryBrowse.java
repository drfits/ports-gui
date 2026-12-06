package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Set;

/**
 * One live category browse: the first bounded hits, the exact distinct port total of the full
 * output, and every distinct port name so installed counts can be computed beyond the row cap.
 *
 * <p>Raw CLI output is never retained. The name set is bounded by the process capture limit and
 * callers cache at most a few results.</p>
 */
public record CategoryBrowse(List<PortSearchHit> hits, int total, Set<String> names) {

    public CategoryBrowse {
        hits = hits == null ? List.of() : List.copyOf(hits);
        names = names == null ? Set.of() : Set.copyOf(names);
        total = Math.max(0, total);
    }

    public static CategoryBrowse empty() {
        return new CategoryBrowse(List.of(), 0, Set.of());
    }
}
