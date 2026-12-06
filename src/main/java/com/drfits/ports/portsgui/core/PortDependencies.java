package com.drfits.ports.portsgui.core;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Dependencies split by the role MacPorts reports for them. {@code build} combines
 * {@code Build Dependencies} and {@code Extract Dependencies}; {@code runtime} combines
 * {@code Library Dependencies} and {@code Runtime Dependencies}. Both lists are copied,
 * de-duplicated and keep their original order.
 */
public record PortDependencies(List<String> build, List<String> runtime) {

    public PortDependencies {
        build = normalized(build);
        runtime = normalized(runtime);
    }

    /** Every dependency, build first, without duplicates. */
    public List<String> all() {
        Set<String> all = new LinkedHashSet<>(build);
        all.addAll(runtime);
        return List.copyOf(all);
    }

    private static List<String> normalized(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                unique.add(value.strip());
            }
        }
        return List.copyOf(unique);
    }
}
