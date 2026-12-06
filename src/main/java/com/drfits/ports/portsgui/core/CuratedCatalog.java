package com.drfits.ports.portsgui.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Bundled offline catalog shown when the search box is empty. Loaded once from a small classpath
 * resource; malformed rows are skipped and the list is capped. Descriptions are upstream MacPorts
 * data; category titles are localized by the UI through {@link Category#messageKey()}.
 */
public final class CuratedCatalog {

    /** Fixed four groups from the search prototype. */
    public enum Category {
        DEVELOPER("developer", "search.category.developer"),
        MEDIA("media", "search.category.media"),
        NETWORK("network", "search.category.network"),
        SYSTEM("system", "search.category.system");

        private final String id;
        private final String messageKey;

        Category(String id, String messageKey) {
            this.id = id;
            this.messageKey = messageKey;
        }

        public String id() {
            return id;
        }

        public String messageKey() {
            return messageKey;
        }

        static Category byId(String id) {
            if (id == null) {
                return null;
            }
            String value = id.strip().toLowerCase(Locale.ROOT);
            for (Category category : values()) {
                if (category.id.equals(value)) {
                    return category;
                }
            }
            return null;
        }
    }

    /** One curated port: name, group and the upstream English description. */
    public record Entry(String name, Category category, String description) {
    }

    public static final String RESOURCE =
            "/com/drfits/ports/portsgui/data/curated-ports.tsv";
    /** Catalog never exceeds this many rows, even if the resource grows. */
    public static final int MAX_ENTRIES = 25;

    private final List<Entry> entries;
    private final Map<Category, List<Entry>> byCategory;

    public CuratedCatalog() {
        this(load(RESOURCE));
    }

    CuratedCatalog(List<Entry> entries) {
        this.entries = List.copyOf(entries.stream().limit(MAX_ENTRIES).toList());
        Map<Category, List<Entry>> grouped = new LinkedHashMap<>();
        for (Category category : Category.values()) {
            grouped.put(category, this.entries.stream()
                    .filter(entry -> entry.category() == category)
                    .toList());
        }
        this.byCategory = java.util.Collections.unmodifiableMap(grouped);
    }

    public List<Entry> entries() {
        return entries;
    }

    /** Immutable groups in prototype order; empty groups are retained for a stable grid. */
    public Map<Category, List<Entry>> byCategory() {
        return byCategory;
    }

    private static List<Entry> load(String resource) {
        InputStream stream = CuratedCatalog.class.getResourceAsStream(resource);
        if (stream == null) {
            return List.of();
        }
        List<Entry> loaded = new ArrayList<>(MAX_ENTRIES);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null && loaded.size() < MAX_ENTRIES) {
                Entry entry = parse(line);
                if (entry == null) {
                    continue;
                }
                boolean duplicate = loaded.stream()
                        .anyMatch(existing -> existing.name().equals(entry.name()));
                if (!duplicate) {
                    loaded.add(entry);
                }
            }
        } catch (IOException unreadable) {
            return List.of();
        }
        return List.copyOf(loaded);
    }

    private static Entry parse(String line) {
        if (line == null) {
            return null;
        }
        String text = line.strip();
        if (text.isEmpty() || text.startsWith("#")) {
            return null;
        }
        String[] cells = text.split("\t", -1);
        if (cells.length < 3) {
            return null;
        }
        String name = cells[0].strip();
        Category category = Category.byId(cells[1]);
        if (name.isEmpty() || category == null) {
            return null;
        }
        return new Entry(name, category, cells[2].strip());
    }
}
