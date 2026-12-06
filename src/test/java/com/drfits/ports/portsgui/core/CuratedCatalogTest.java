package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CuratedCatalogTest {

    @Test
    void bundlesTwentyToTwentyFivePortsAcrossTheFourCategories() {
        CuratedCatalog catalog = new CuratedCatalog();

        assertTrue(catalog.entries().size() >= 20, "catalog too small");
        assertTrue(catalog.entries().size() <= CuratedCatalog.MAX_ENTRIES, "catalog too large");
        assertEquals(4, catalog.byCategory().size());
        for (CuratedCatalog.Category category : CuratedCatalog.Category.values()) {
            assertFalse(catalog.byCategory().get(category).isEmpty(), category.name());
        }
    }

    @Test
    void everyEntryHasAUniqueNameARequirementAndADescription() {
        CuratedCatalog catalog = new CuratedCatalog();

        long unique = catalog.entries().stream().map(CuratedCatalog.Entry::name).distinct().count();
        assertEquals(catalog.entries().size(), unique);
        for (CuratedCatalog.Entry entry : catalog.entries()) {
            assertFalse(entry.name().isBlank());
            assertFalse(entry.description().isBlank(), entry.name());
            assertTrue(entry.category() != null);
        }
    }

    @Test
    void popularListMixesDesktopAppsAndDropsToolsMacosAlreadyShips() {
        CuratedCatalog catalog = new CuratedCatalog();
        List<String> names = catalog.entries().stream().map(CuratedCatalog.Entry::name).toList();

        assertTrue(names.containsAll(List.of("qBittorrent", "VLC", "KeePassXC", "wireshark4")),
                "desktop apps are the point of the popular list");
        assertFalse(names.contains("unzip"), "macOS ships unzip");
        assertFalse(names.contains("graphviz"), "graphviz is a niche CLI, not a desktop app");
        for (CuratedCatalog.Category category : CuratedCatalog.Category.values()) {
            assertEquals(6, catalog.byCategory().get(category).size(), category.name());
        }
    }

    @Test
    void groupsKeepPrototypeOrderAndStayImmutable() {
        CuratedCatalog catalog = new CuratedCatalog();

        assertEquals(List.of(CuratedCatalog.Category.DEVELOPER, CuratedCatalog.Category.MEDIA,
                        CuratedCatalog.Category.NETWORK, CuratedCatalog.Category.SYSTEM),
                List.copyOf(catalog.byCategory().keySet()));
        assertThrowsUnsupported(() -> catalog.byCategory()
                .put(CuratedCatalog.Category.SYSTEM, List.of()));
    }

    private static void assertThrowsUnsupported(Runnable action) {
        try {
            action.run();
            throw new AssertionError("expected UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            // immutable view
        }
    }
}
