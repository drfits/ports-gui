package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.ui.AppState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Default table order when no column sort applies: updates first, then apps the user requested,
 * then automatic dependencies, alphabetical inside each group. Pure and locale-independent so the
 * order is identical across refreshes and language switches.
 */
final class PortsOrdering {

    /** Case-insensitive first, then the raw name: {@code Zlib} and {@code zlib} stay ordered. */
    private static final Comparator<String> NAME = String.CASE_INSENSITIVE_ORDER
            .thenComparing(Comparator.naturalOrder());
    private static final Comparator<PortRow> ACTIVE_FIRST =
            Comparator.comparing(PortRow::active, Comparator.reverseOrder());

    private PortsOrdering() {
    }

    static Comparator<PortRow> defaultComparator(Set<String> requestedNames) {
        Set<String> requested = requestedNames == null ? Set.of() : requestedNames;
        return Comparator.comparingInt((PortRow row) -> rank(row, requested))
                .thenComparing(PortRow::name, NAME)
                .thenComparing(row -> row.port().baseVersion())
                .thenComparing(ACTIVE_FIRST);
    }

    /**
     * Sorts a bounded copy: the caller keeps the FX list, the hard cap matches the table cap. The
     * cap is applied before the sort, so outdated rows in a dropped input tail never reach group 0.
     */
    static List<PortRow> defaultOrder(List<PortRow> rows, Set<String> requestedNames) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        int size = Math.min(rows.size(), AppState.MAX_INSTALLED);
        List<PortRow> copy = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            copy.add(rows.get(i));
        }
        copy.sort(defaultComparator(requestedNames));
        return List.copyOf(copy);
    }

    /** 0 = outdated, 1 = requested and current, 2 = automatic dependency. */
    static int rank(PortRow row, Set<String> requestedNames) {
        if (row.outdated()) {
            return 0;
        }
        return requestedNames.contains(row.name()) ? 1 : 2;
    }
}
