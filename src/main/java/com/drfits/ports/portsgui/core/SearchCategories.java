package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Fixed mapping from the four workflow groups of the Search screen to the MacPorts categories a
 * live browse asks for. Pure data, no JavaFX and no state, so the mapping is unit tested.
 *
 * <p>MacPorts does not accept comma lists ({@code --category devel,lang} returns no match); the
 * gateway repeats the flag once per mapped category.</p>
 */
public final class SearchCategories {

    private SearchCategories() {
    }

    /**
     * MacPorts categories behind a workflow group. A listed category may currently have zero ports
     * (for example {@code video}); the browse then honestly returns an empty total.
     */
    public static List<String> portCategories(CuratedCatalog.Category category) {
        if (category == null) {
            return List.of();
        }
        return switch (category) {
            case DEVELOPER -> List.of("devel", "lang");
            case MEDIA -> List.of("graphics", "multimedia", "audio", "video");
            case NETWORK -> List.of("net", "www", "security");
            case SYSTEM -> List.of("sysutils", "archivers");
        };
    }

    /** True when the hit declares at least one MacPorts category of the workflow group. */
    public static boolean matches(CuratedCatalog.Category category, PortSearchHit hit) {
        if (category == null || hit == null) {
            return false;
        }
        Set<String> wanted = Set.copyOf(portCategories(category));
        for (String value : hit.categories()) {
            if (value != null && wanted.contains(value.strip().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}
