package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Groups the bundled curated catalog into the sections the empty-query grid renders: the four
 * fixed workflow categories in prototype order plus an optional library-subport group.
 *
 * <p>Pure and bounded: input names are filtered against the catalog, output holds at most one
 * section per category and one library section, and every list is immutable. No JavaFX types and no
 * static state, so the ordering and counts are unit tested without a toolkit.</p>
 */
public final class CuratedSections {

    /** Five sections at most: four categories plus the optional library group. */
    public static final int MAX_SECTIONS = 5;
    /** Message key for the optional library-subport group title. */
    public static final String LIBRARY_TITLE_KEY = "search.libraryGroup";

    private CuratedSections() {
    }

    /**
     * One rendered group. A {@code null} category marks the library group; {@code titleKey} is the
     * locale key the UI resolves, never a literal title.
     */
    public record Section(CuratedCatalog.Category category, String titleKey,
                          List<CuratedCatalog.Entry> entries) {

        public Section {
            Objects.requireNonNull(titleKey, "titleKey");
            entries = entries == null ? List.of() : List.copyOf(entries);
        }

        public boolean library() {
            return category == null;
        }

        public int count() {
            return entries.size();
        }
    }

    /**
     * Sections for the given visible port names. Empty categories are omitted so a filter never
     * leaves a blank card; library entries leave their category group and only appear in the
     * library section when the hide filter is off.
     */
    public static List<Section> of(CuratedCatalog catalog, Collection<String> visibleNames,
                                   boolean hideLibrary) {
        if (catalog == null) {
            return List.of();
        }
        Set<String> names = new HashSet<>();
        if (visibleNames != null) {
            for (String name : visibleNames) {
                if (name != null && !name.isBlank() && names.size() < CuratedCatalog.MAX_ENTRIES) {
                    names.add(name.strip());
                }
            }
        }
        List<Section> sections = new ArrayList<>(MAX_SECTIONS);
        for (CuratedCatalog.Category category : CuratedCatalog.Category.values()) {
            List<CuratedCatalog.Entry> entries = catalog.byCategory().get(category).stream()
                    .filter(entry -> names.contains(entry.name()))
                    .filter(entry -> !PortSearchHit.isLibrarySubport(entry.name()))
                    .toList();
            if (!entries.isEmpty()) {
                sections.add(new Section(category, category.messageKey(), entries));
            }
        }
        if (!hideLibrary) {
            List<CuratedCatalog.Entry> library = catalog.entries().stream()
                    .filter(entry -> names.contains(entry.name()))
                    .filter(entry -> PortSearchHit.isLibrarySubport(entry.name()))
                    .toList();
            if (!library.isEmpty()) {
                sections.add(new Section(null, LIBRARY_TITLE_KEY, library));
            }
        }
        return List.copyOf(sections);
    }
}
