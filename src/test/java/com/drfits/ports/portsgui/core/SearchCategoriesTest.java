package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchCategoriesTest {

    @Test
    void workflowGroupsMapToTheProbedMacPortsCategories() {
        assertEquals(List.of("devel", "lang"),
                SearchCategories.portCategories(CuratedCatalog.Category.DEVELOPER));
        assertEquals(List.of("graphics", "multimedia", "audio", "video"),
                SearchCategories.portCategories(CuratedCatalog.Category.MEDIA));
        assertEquals(List.of("net", "www", "security"),
                SearchCategories.portCategories(CuratedCatalog.Category.NETWORK));
        assertEquals(List.of("sysutils", "archivers"),
                SearchCategories.portCategories(CuratedCatalog.Category.SYSTEM));
        assertEquals(List.of(), SearchCategories.portCategories(null));
    }

    @Test
    void matchRequiresOneOfTheMappedCategories() {
        PortSearchHit devel = new PortSearchHit("git", "2.47", List.of("devel", "textproc"), "");
        PortSearchHit net = new PortSearchHit("curl", "8.0", List.of("net"), "");

        assertTrue(SearchCategories.matches(CuratedCatalog.Category.DEVELOPER, devel));
        assertFalse(SearchCategories.matches(CuratedCatalog.Category.NETWORK, devel));
        assertTrue(SearchCategories.matches(CuratedCatalog.Category.NETWORK, net));
        assertFalse(SearchCategories.matches(CuratedCatalog.Category.DEVELOPER, net));
        assertFalse(SearchCategories.matches(CuratedCatalog.Category.MEDIA, net));
        assertFalse(SearchCategories.matches(null, devel));
        assertFalse(SearchCategories.matches(CuratedCatalog.Category.DEVELOPER, null));
        assertFalse(SearchCategories.matches(CuratedCatalog.Category.DEVELOPER,
                new PortSearchHit("bare", "1", List.of(), "")));
    }
}
