package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One match from {@code port search --name --description --line}: the port name, its version,
 * the categories it belongs to and the short description. Immutable and bounded: categories keep
 * at most {@link #MAX_CATEGORIES} entries.
 */
public record PortSearchHit(String name, String version, List<String> categories,
                            String description) {

    /** One line of MacPorts output never needs more categories than this. */
    public static final int MAX_CATEGORIES = 8;

    /**
     * Library subports follow the language-prefixed build names MacPorts uses for modules, e.g.
     * {@code py310-requests}, {@code p5.32-foo}, {@code rb32-foo}, {@code perl5.32-foo}.
     */
    private static final Pattern LIBRARY_SUBPORT =
            Pattern.compile("^(?:py\\d+-|p5\\.\\d+-|rb\\d+-|perl5\\.\\d+-).+");

    public PortSearchHit {
        name = name == null ? "" : name.strip();
        version = version == null ? "" : version.strip();
        description = description == null ? "" : description.replace('\t', ' ').strip();
        Objects.requireNonNull(categories, "categories");
        categories = categories.stream()
                .filter(category -> category != null && !category.isBlank())
                .map(String::strip)
                .distinct()
                .limit(MAX_CATEGORIES)
                .toList();
    }

    /** True for a language-prefixed module subport name the `Hide library subports` box hides. */
    public static boolean isLibrarySubport(String name) {
        return name != null && !name.isEmpty() && LIBRARY_SUBPORT.matcher(name).matches();
    }

    /** True for language-prefixed module subports the `Hide library subports` box hides. */
    public boolean librarySubport() {
        return isLibrarySubport(name);
    }
}
