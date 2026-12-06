package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.ui.AppState;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Toolkit-free tests for the prefetch key derivation and pruning rules. */
class PortsControllerPrefetchTest {

    @Test
    void fetchedNameMapsToTheOutdatedKey() {
        Map<String, String> updates = Map.of("zlib@1.3.1_0", "1.3.2_0");

        assertEquals(Set.of("zlib@1.3.1_0"),
                PortsController.prefetchKeys(Set.of("zlib"), updates));
    }

    @Test
    void foreignFetchedNamesAreIgnored() {
        Map<String, String> updates = Map.of("zlib@1.3.1_0", "1.3.2_0");

        assertTrue(PortsController.prefetchKeys(Set.of("aom"), updates).isEmpty());
    }

    @Test
    void everyVersionOfAFetchedNameIsMarked() {
        Map<String, String> updates = new LinkedHashMap<>();
        updates.put("aom@3.15.1_0", "3.15.4_0");
        updates.put("aom@3.15.3_0", "3.15.4_0");
        updates.put("zlib@1.3.1_0", "1.3.2_0");

        assertEquals(Set.of("aom@3.15.1_0", "aom@3.15.3_0"),
                PortsController.prefetchKeys(Set.of("aom"), updates));
    }

    @Test
    void pruningDropsVanishedKeysAndKeepsStillOutdatedOnes() {
        Set<String> keys = Set.of("zlib@1.3.1_0", "aom@3.15.3_0");

        assertEquals(Set.of("zlib@1.3.1_0"),
                PortsController.retainOutdated(keys, Map.of("zlib@1.3.1_0", "1.3.2_0")));
    }

    @Test
    void pruningWithAnEmptyMapClearsEverything() {
        assertTrue(PortsController.retainOutdated(Set.of("zlib@1.3.1_0"), Map.of()).isEmpty());
    }

    @Test
    void prefetchKeysAreCappedAtTheStateLimit() {
        Set<String> fetched = new LinkedHashSet<>();
        Map<String, String> updates = new LinkedHashMap<>();
        for (int i = 0; i < AppState.MAX_PREFETCHED + 5; i++) {
            String name = "port" + i;
            fetched.add(name);
            updates.put(name + "@1.0_0", "1.1_0");
        }

        assertEquals(AppState.MAX_PREFETCHED,
                PortsController.prefetchKeys(fetched, updates).size());
    }

    @Test
    void nullInputsYieldEmptyResults() {
        assertTrue(PortsController.prefetchKeys(null, Map.of("zlib@1.3.1_0", "1.3.2_0")).isEmpty());
        assertTrue(PortsController.prefetchKeys(Set.of("zlib"), null).isEmpty());
        assertTrue(PortsController.retainOutdated(null, Map.of("zlib@1.3.1_0", "1.3.2_0"))
                .isEmpty());
        assertTrue(PortsController.retainOutdated(Set.of("zlib@1.3.1_0"), null).isEmpty());
    }
}
