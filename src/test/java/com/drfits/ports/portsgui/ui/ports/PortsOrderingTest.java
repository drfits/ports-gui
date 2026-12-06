package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.PortEntry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PortsOrderingTest {

    private static final Set<String> REQUESTED = Set.of("aom", "curl", "zlib");

    @Test
    void outdatedThenRequestedThenDependency() {
        List<PortRow> rows = List.of(
                row("libpng", "1.6.43_0", true, null),
                row("curl", "8.7.1_0", true, null),
                row("zlib", "1.3.1_0", true, "1.3.2_0"),
                row("aom", "3.15.3_0", true, null));

        assertEquals(List.of("zlib", "aom", "curl", "libpng"),
                names(PortsOrdering.defaultOrder(rows, REQUESTED)));
    }

    @Test
    void requestedRowWithAnUpdateStaysFirst() {
        List<PortRow> rows = List.of(
                row("aom", "3.15.3_0", true, null),
                row("zlib", "1.3.1_0", true, "1.3.2_0"));

        assertEquals(List.of("zlib", "aom"),
                names(PortsOrdering.defaultOrder(rows, REQUESTED)));
    }

    @Test
    void missingRequestedSetStillOrdersByNameWithinGroups() {
        List<PortRow> rows = List.of(
                row("zlib", "1.3.1_0", true, null),
                row("libpng", "1.6.43_0", true, null),
                row("aom", "3.15.3_0", true, null));

        assertEquals(List.of("aom", "libpng", "zlib"),
                names(PortsOrdering.defaultOrder(rows, null)));
    }

    @Test
    void caseInsensitiveNameOrderIsDeterministic() {
        List<PortRow> rows = List.of(
                row("zlib", "1.3.1_0", true, null),
                row("Zlib", "1.3.1_0", true, null));

        assertEquals(List.of("Zlib", "zlib"),
                names(PortsOrdering.defaultOrder(rows, Set.of("Zlib", "zlib"))));
        assertEquals(List.of("Zlib", "zlib"),
                names(PortsOrdering.defaultOrder(List.of(rows.get(1), rows.get(0)),
                        Set.of("Zlib", "zlib"))));
    }

    @Test
    void shuffledInputYieldsTheSameOrder() {
        List<PortRow> rows = new ArrayList<>(List.of(
                row("aom", "3.15.3_0", true, null),
                row("zlib", "1.3.1_0", true, "1.3.2_0"),
                row("libpng", "1.6.43_0", true, null),
                row("curl", "8.7.1_0", true, null)));

        Collections.shuffle(rows, new java.util.Random(7));
        List<String> first = names(PortsOrdering.defaultOrder(rows, REQUESTED));
        Collections.shuffle(rows, new java.util.Random(11));
        List<String> second = names(PortsOrdering.defaultOrder(rows, REQUESTED));

        assertEquals(first, second);
        assertEquals(List.of("zlib", "aom", "curl", "libpng"), first);
    }

    @Test
    void duplicateNamesOrderByBaseVersion() {
        List<PortRow> rows = List.of(
                row("aom", "3.15.3_0", true, null),
                row("aom", "3.15.1_0", false, null));

        List<PortRow> ordered = PortsOrdering.defaultOrder(rows, REQUESTED);

        assertEquals(List.of("3.15.1_0", "3.15.3_0"),
                ordered.stream().map(row -> row.port().version()).toList());
    }

    private static PortRow row(String name, String version, boolean active, String latest) {
        return new PortRow(new PortEntry(name, version, active), latest);
    }

    private static List<String> names(List<PortRow> rows) {
        return rows.stream().map(PortRow::name).toList();
    }
}
