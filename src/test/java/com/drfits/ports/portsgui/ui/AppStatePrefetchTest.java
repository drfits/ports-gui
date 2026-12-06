package com.drfits.ports.portsgui.ui;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppStatePrefetchTest {

    private final AppState state = new AppState();

    @Test
    void prefetchingDefaultsToFalse() {
        assertFalse(state.prefetching().get());
    }

    @Test
    void prefetchingPropertyToggles() {
        state.prefetching().set(true);
        assertTrue(state.prefetching().get());

        state.prefetching().set(false);
        assertFalse(state.prefetching().get());
    }

    @Test
    void prefetchedKeysStartEmpty() {
        assertTrue(state.prefetchedKeys().isEmpty());
    }

    @Test
    void replacePrefetchedSkipsNullAndBlankKeys() {
        Set<String> keys = new LinkedHashSet<>();
        keys.add("zlib@1.3.1_0");
        keys.add(null);
        keys.add("  ");
        keys.add("aom@3.15.3_0");

        state.replacePrefetched(keys);

        assertEquals(Set.of("zlib@1.3.1_0", "aom@3.15.3_0"), state.prefetchedKeys());
    }

    @Test
    void replacePrefetchedCopiesAndStaysImmutable() {
        Set<String> keys = new LinkedHashSet<>(Set.of("zlib@1.3.1_0"));
        state.replacePrefetched(keys);
        keys.add("aom@3.15.3_0");

        assertEquals(Set.of("zlib@1.3.1_0"), state.prefetchedKeys());
        assertThrows(UnsupportedOperationException.class,
                () -> state.prefetchedKeys().add("expat@2.10.0_0"));
    }

    @Test
    void replacePrefetchedCapsAtTheLimit() {
        Set<String> keys = new LinkedHashSet<>();
        for (int i = 0; i < AppState.MAX_PREFETCHED + 1; i++) {
            keys.add("port" + i + "@1.0_0");
        }

        state.replacePrefetched(keys);

        assertEquals(AppState.MAX_PREFETCHED, state.prefetchedKeys().size());
    }

    @Test
    void replacePrefetchedWithNullClearsTheSet() {
        state.replacePrefetched(Set.of("zlib@1.3.1_0"));
        state.replacePrefetched(null);

        assertTrue(state.prefetchedKeys().isEmpty());
    }
}
