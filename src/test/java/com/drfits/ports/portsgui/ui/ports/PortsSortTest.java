package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.PortEntry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortsSortTest {

    private static final Set<String> REQUESTED = Set.of("zlib");

    @Test
    void nameSortsCaseInsensitivelyAndReverses() {
        List<PortRow> rows = List.of(row("zlib", "1.0", true, null), row("Aom", "1.0", true, null));

        assertEquals(List.of("Aom", "zlib"), names(rows, PortsSort.Column.NAME, false));
        assertEquals(List.of("zlib", "Aom"), names(rows, PortsSort.Column.NAME, true));
    }

    @Test
    void versionComparesNumericRunsNotRawText() {
        List<PortRow> rows = List.of(
                row("aom", "1.10.0_0", true, null),
                row("curl", "1.9.0_0", true, null),
                row("zlib", "1.9.0_10", true, null));

        assertEquals(List.of("curl", "zlib", "aom"),
                names(rows, PortsSort.Column.VERSION, false));
        assertEquals(List.of("aom", "zlib", "curl"),
                names(rows, PortsSort.Column.VERSION, true));
    }

    @Test
    void versionComparatorHandlesPrefixesAndSuffixes() {
        assertTrue(PortsSort.compareVersions("1.2", "1.2_0") < 0);
        assertTrue(PortsSort.compareVersions("1.2.0_0", "1.2.0_1") < 0);
        assertEquals(0, PortsSort.compareVersions("1.02", "1.2"));
    }

    @Test
    void statusPutsOutdatedThenActiveThenInactive() {
        List<PortRow> rows = List.of(
                row("curl", "1.0", false, null),
                row("aom", "1.0", true, null),
                row("zlib", "1.0", true, "2.0"));

        assertEquals(List.of("zlib", "aom", "curl"), names(rows, PortsSort.Column.STATUS, false));
        assertEquals(List.of("curl", "aom", "zlib"), names(rows, PortsSort.Column.STATUS, true));
    }

    @Test
    void typePutsMyAppsBeforeDependencies() {
        List<PortRow> rows = List.of(row("aom", "1.0", true, null), row("zlib", "1.0", true, null));

        assertEquals(List.of("zlib", "aom"), names(rows, PortsSort.Column.TYPE, false));
        assertEquals(List.of("aom", "zlib"), names(rows, PortsSort.Column.TYPE, true));
    }

    @Test
    void installedDateOrdersOldestFirstAndKeepsNullsLastBothWays() {
        PortRow old = new PortRow(new PortEntry("aom", "1.0", true), null,
                Instant.parse("2025-01-01T00:00:00Z"));
        PortRow recent = new PortRow(new PortEntry("zlib", "1.0", true), null,
                Instant.parse("2026-01-01T00:00:00Z"));
        PortRow unknown = row("curl", "1.0", true, null);
        List<PortRow> rows = List.of(recent, unknown, old);

        assertEquals(List.of("aom", "zlib", "curl"),
                names(rows, PortsSort.Column.INSTALLED, false));
        assertEquals(List.of("zlib", "aom", "curl"),
                names(rows, PortsSort.Column.INSTALLED, true));
    }

    @Test
    void equalKeysFallBackToTheNameOrder() {
        List<PortRow> rows = List.of(row("zlib", "1.0", true, null), row("aom", "1.0", true, null));

        assertEquals(List.of("aom", "zlib"), names(rows, PortsSort.Column.STATUS, false));
    }

    @Test
    void nullRowsSortLast() {
        Comparator<PortRow> comparator = PortsSort.comparator(PortsSort.Column.NAME, null);

        assertTrue(comparator.compare(null, row("aom", "1.0", true, null)) > 0);
        assertTrue(comparator.compare(row("aom", "1.0", true, null), null) < 0);
    }

    private static List<String> names(List<PortRow> rows, PortsSort.Column column,
                                      boolean descending) {
        Comparator<PortRow> comparator = PortsSort.comparator(column, REQUESTED, descending);
        return rows.stream().sorted(comparator).map(PortRow::name).toList();
    }

    private static PortRow row(String name, String version, boolean active, String latest) {
        return new PortRow(new PortEntry(name, version, active), latest);
    }
}
