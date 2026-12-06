package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregate shown by the port inspector. Lists are copied at construction so callers cannot
 * mutate a snapshot that was already rendered or cached.
 *
 * <p>{@code installedVersions} lists every installed build of the same port (active and inactive)
 * and is optional: a failed read leaves it empty instead of failing the whole inspector.
 */
public record PortDetails(PortInfo info, PortDependencies dependencies,
                          List<PortVariant> variants, List<String> dependents,
                          List<PortEntry> installedVersions) {

    /** One port rarely has more than a couple of builds; the cap keeps cached details small. */
    public static final int MAX_INSTALLED_VERSIONS = 100;

    public PortDetails {
        info = info == null ? new PortInfo("", "") : info;
        dependencies = dependencies == null
                ? new PortDependencies(List.of(), List.of())
                : dependencies;
        variants = variants == null ? List.of() : List.copyOf(variants);
        dependents = dependents == null ? List.of() : List.copyOf(dependents);
        installedVersions = boundedVersions(installedVersions);
    }

    /** Details without installed builds; kept so existing callers stay source compatible. */
    public PortDetails(PortInfo info, PortDependencies dependencies,
                       List<PortVariant> variants, List<String> dependents) {
        this(info, dependencies, variants, dependents, List.of());
    }

    /** Neutral placeholder used when nothing could be read, never a fake success. */
    public static PortDetails empty() {
        return new PortDetails(new PortInfo("", ""),
                new PortDependencies(List.of(), List.of()), List.of(), List.of(), List.of());
    }

    private static List<PortEntry> boundedVersions(List<PortEntry> versions) {
        if (versions == null || versions.isEmpty()) {
            return List.of();
        }
        List<PortEntry> copy = new ArrayList<>(Math.min(versions.size(), MAX_INSTALLED_VERSIONS));
        for (PortEntry version : versions) {
            if (copy.size() >= MAX_INSTALLED_VERSIONS) {
                break;
            }
            if (version != null) {
                copy.add(version);
            }
        }
        return List.copyOf(copy);
    }
}
