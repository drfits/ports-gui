package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutdatedPortsTest {

    @Test
    void splitsKeysAndSortsByPortName() {
        Map<String, String> updates = new LinkedHashMap<>();
        updates.put("zlib@1.3.1_0", "1.3.2_0");
        updates.put("expat@2.10.0_0", "2.11.0_0");

        List<OutdatedPort> rows = OutdatedPorts.fromUpdates(updates);

        assertEquals(List.of(new OutdatedPort("expat", "2.10.0_0", "2.11.0_0"),
                new OutdatedPort("zlib", "1.3.1_0", "1.3.2_0")), rows);
    }

    @Test
    void skipsMalformedKeysAndBlankVersions() {
        Map<String, String> updates = new LinkedHashMap<>();
        updates.put("zlib-1.3.1_0", "1.3.2_0");
        updates.put("@1.3.1_0", "1.3.2_0");
        updates.put("expat@", "2.11.0_0");
        updates.put("aom@3.15.1_0", " ");
        updates.put("libpng@1.6.43_0", "1.6.44_0");

        List<OutdatedPort> rows = OutdatedPorts.fromUpdates(updates);

        assertEquals(List.of(new OutdatedPort("libpng", "1.6.43_0", "1.6.44_0")), rows);
    }

    @Test
    void emptyAndNullMapsYieldNoRows() {
        assertTrue(OutdatedPorts.fromUpdates(null).isEmpty());
        assertTrue(OutdatedPorts.fromUpdates(Map.of()).isEmpty());
    }

    @Test
    void capsTheRowCount() {
        Map<String, String> updates = new LinkedHashMap<>();
        for (int i = 0; i <= OutdatedPorts.MAX_ROWS; i++) {
            updates.put("port" + i + "@1_0", "2_0");
        }

        assertEquals(OutdatedPorts.MAX_ROWS, OutdatedPorts.fromUpdates(updates).size());
    }
}
