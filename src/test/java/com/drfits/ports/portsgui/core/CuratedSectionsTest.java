package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CuratedSectionsTest {

    @Test
    void fullCatalogKeepsCategoryOrderAndCounts() {
        CuratedCatalog catalog = new CuratedCatalog();
        Set<String> names = catalog.entries().stream()
                .map(CuratedCatalog.Entry::name)
                .collect(java.util.stream.Collectors.toSet());

        List<CuratedSections.Section> sections =
                CuratedSections.of(catalog, names, true);

        assertEquals(4, sections.size());
        int total = 0;
        for (int i = 0; i < sections.size(); i++) {
            CuratedSections.Section section = sections.get(i);
            assertEquals(CuratedCatalog.Category.values()[i], section.category());
            assertEquals(catalog.byCategory().get(section.category()).size(), section.count());
            assertFalse(section.library());
            total += section.count();
        }
        assertEquals(catalog.entries().size(), total);
    }

    @Test
    void visibleNamesDropEmptyGroupsAndKeepCatalogOrder() {
        CuratedCatalog catalog = new CuratedCatalog();

        List<CuratedSections.Section> sections = CuratedSections.of(catalog,
                List.of("htop", "git", "curl", "ffmpeg"), true);

        assertEquals(List.of(CuratedCatalog.Category.DEVELOPER,
                        CuratedCatalog.Category.MEDIA,
                        CuratedCatalog.Category.NETWORK,
                        CuratedCatalog.Category.SYSTEM),
                sections.stream().map(CuratedSections.Section::category).toList());
        assertEquals(List.of("git"),
                sections.get(0).entries().stream().map(CuratedCatalog.Entry::name).toList());
        assertEquals(1, sections.get(3).count());

        assertEquals(List.of(), CuratedSections.of(catalog, List.of("missing-port"), true));
    }

    @Test
    void librarySubportsMoveToTheirOwnSectionOnlyWhenUnhidden() {
        CuratedCatalog catalog = new CuratedCatalog(List.of(
                new CuratedCatalog.Entry("git", CuratedCatalog.Category.DEVELOPER, "VCS"),
                new CuratedCatalog.Entry("py310-requests", CuratedCatalog.Category.DEVELOPER,
                        "HTTP library"),
                new CuratedCatalog.Entry("htop", CuratedCatalog.Category.SYSTEM, "Process viewer")));

        List<CuratedSections.Section> hidden =
                CuratedSections.of(catalog, List.of("git", "py310-requests", "htop"), true);
        assertEquals(2, hidden.size());
        assertEquals(List.of("git"), namesOf(hidden.get(0)));

        List<CuratedSections.Section> shown =
                CuratedSections.of(catalog, List.of("git", "py310-requests", "htop"), false);
        assertEquals(3, shown.size());
        CuratedSections.Section library = shown.get(2);
        assertTrue(library.library());
        assertNull(library.category());
        assertEquals(CuratedSections.LIBRARY_TITLE_KEY, library.titleKey());
        assertEquals(List.of("py310-requests"), namesOf(library));
        assertEquals(List.of("git"), namesOf(shown.get(0)));
    }

    private static List<String> namesOf(CuratedSections.Section section) {
        return section.entries().stream().map(CuratedCatalog.Entry::name).toList();
    }
}
