package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure policy for the orphan-dependency section of the Clean confirmation: an installed leaf port
 * is unused when it is not requested and nothing else depends on it. The leaves set comes from
 * {@code port echo leaves}; the caller bounds it and hides the section on empty or failed reads.
 */
public final class OrphanLeaves {

    public static final int MAX_ORPHANS = 200;

    private OrphanLeaves() {
    }

    /** Retained names (sorted, capped) and the full intersection size for the {@code +N more} line. */
    public record Preview(List<String> names, int total) {

        public Preview {
            names = names == null ? List.of() : List.copyOf(names);
            if (total < 0) {
                throw new IllegalArgumentException("total must not be negative");
            }
        }
    }

    /**
     * Reclaimable-size policy for the retained leaves. A leaf without a resolved software-directory
     * size, or one cut by the retention cap, makes the result incomplete: callers must render an
     * unknown size rather than a partial sum.
     */
    public record Size(long knownBytes, int unknownCount, int total) {

        public Size {
            if (knownBytes < 0) {
                throw new IllegalArgumentException("knownBytes must not be negative");
            }
            if (unknownCount < 0 || total < 0) {
                throw new IllegalArgumentException("counts must not be negative");
            }
            if (unknownCount > total) {
                throw new IllegalArgumentException("unknownCount must not exceed total");
            }
        }

        public boolean complete() {
            return unknownCount == 0 && total > 0;
        }
    }

    public static Preview select(Set<String> leaves, Set<String> installed, Set<String> requested) {
        Set<String> leafSet = leaves == null ? Set.of() : leaves;
        Set<String> installedSet = installed == null ? Set.of() : installed;
        Set<String> requestedSet = requested == null ? Set.of() : requested;
        List<String> names = leafSet.stream()
                .filter(name -> name != null && !name.isBlank())
                .filter(installedSet::contains)
                .filter(name -> !requestedSet.contains(name))
                .sorted()
                .toList();
        List<String> retained = names.size() <= MAX_ORPHANS
                ? names
                : names.subList(0, MAX_ORPHANS);
        return new Preview(retained, names.size());
    }

    /**
     * Sums the software-directory sizes of the retained leaves. Unretained leaves (above
     * {@link #MAX_ORPHANS}) and retained leaves missing from {@code bytesByPort} are unknown.
     */
    public static Size size(Preview preview, Map<String, Long> bytesByPort) {
        Preview safe = preview == null ? new Preview(List.of(), 0) : preview;
        Map<String, Long> sizes = bytesByPort == null ? Map.of() : bytesByPort;
        long known = 0;
        int resolved = 0;
        for (String name : safe.names()) {
            Long bytes = sizes.get(name);
            if (bytes != null && bytes >= 0) {
                known += bytes;
                resolved++;
            }
        }
        int unknown = Math.max(0, safe.total() - resolved);
        return new Size(known, unknown, safe.total());
    }
}
