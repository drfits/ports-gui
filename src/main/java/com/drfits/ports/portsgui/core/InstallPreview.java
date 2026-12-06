package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything the install preview needs for one port. It composes the existing {@link PortDetails}
 * (homepage, description, license, dependencies, variants and installed builds) with the metadata
 * the install flow adds: latest version, categories, maintainers, supported platforms and a
 * human-readable install size.
 *
 * <p>Lists are copied and bounded at construction, and every missing value is normalized to an
 * empty string or list, so callers never handle {@code null}.
 */
public record InstallPreview(String name, String version, List<String> categories,
                             List<String> maintainers, List<String> platforms,
                             String installSize, PortDetails details) {

    /** A port has only a handful of categories; the cap keeps one snapshot tiny. */
    public static final int MAX_ITEMS = 20;

    public InstallPreview {
        name = name == null ? "" : name.strip();
        version = version == null ? "" : version.strip();
        categories = bounded(categories);
        maintainers = bounded(maintainers);
        platforms = bounded(platforms);
        installSize = installSize == null ? "" : installSize.strip();
        details = details == null ? PortDetails.empty() : details;
    }

    /** Convenience access to the descriptive fields already parsed by the details read. */
    public PortInfo info() {
        return details.info();
    }

    public List<PortVariant> variants() {
        return details.variants();
    }

    public PortDependencies dependencies() {
        return details.dependencies();
    }

    public List<PortEntry> installedVersions() {
        return details.installedVersions();
    }

    /** True when MacPorts reports at least one installed build of this port. */
    public boolean installed() {
        return !details.installedVersions().isEmpty();
    }

    /** Active build when one exists, otherwise the first installed build. */
    public PortEntry activeEntry() {
        for (PortEntry entry : details.installedVersions()) {
            if (entry.active()) {
                return entry;
            }
        }
        return details.installedVersions().isEmpty() ? null : details.installedVersions().get(0);
    }

    /** Active installed version, or an empty string when the port is not installed. */
    public String installedVersion() {
        PortEntry entry = activeEntry();
        return entry == null ? "" : entry.version();
    }

    /** Neutral placeholder; the UI renders it as not installed. */
    public static InstallPreview empty(String name) {
        return new InstallPreview(name, "", List.of(), List.of(), List.of(), "",
                PortDetails.empty());
    }

    private static List<String> bounded(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> copy = new ArrayList<>(Math.min(values.size(), MAX_ITEMS));
        for (String value : values) {
            if (copy.size() >= MAX_ITEMS) {
                break;
            }
            if (value != null && !value.isBlank()) {
                copy.add(value.strip());
            }
        }
        return List.copyOf(copy);
    }
}
