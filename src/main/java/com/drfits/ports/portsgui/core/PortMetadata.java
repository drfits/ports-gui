package com.drfits.ports.portsgui.core;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Static metadata for one port as the index knows it: everything the inspector and the install
 * preview read from the catalogue. Machine-local facts (installed builds, install size, variant
 * descriptions) stay with the CLI.
 */
public record PortMetadata(
        String name,
        String version,
        String revision,
        List<String> categories,
        List<String> platforms,
        String homepage,
        String license,
        List<String> maintainers,
        String description,
        String longDescription,
        List<String> variants,
        List<String> buildDependencies,
        List<String> runtimeDependencies) {

    /** Hard caps keep one odd index line from growing the cache row without a bound. */
    static final int MAX_ITEMS = 256;
    static final int MAX_DESCRIPTION = 4096;
    static final int MAX_LONG_DESCRIPTION = 16_384;

    public PortMetadata {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("port name must not be blank");
        }
        name = name.strip();
        version = text(version);
        revision = text(revision);
        categories = items(categories);
        platforms = items(platforms);
        homepage = text(homepage);
        license = text(license);
        maintainers = items(maintainers);
        description = truncate(text(description), MAX_DESCRIPTION);
        longDescription = truncate(text(longDescription), MAX_LONG_DESCRIPTION);
        variants = items(variants);
        buildDependencies = items(buildDependencies);
        runtimeDependencies = items(runtimeDependencies);
    }

    public PortInfo toInfo() {
        return new PortInfo(homepage, description, license, maintainers, longDescription);
    }

    public PortDependencies toDependencies() {
        return new PortDependencies(buildDependencies, runtimeDependencies);
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }

    private static String truncate(String value, int limit) {
        return value.length() <= limit ? value : value.substring(0, limit);
    }

    private static List<String> items(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            unique.add(value.strip());
            if (unique.size() >= MAX_ITEMS) {
                break;
            }
        }
        return List.copyOf(unique);
    }
}
