package com.drfits.ports.portsgui.core;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Estimates whether installing a port will use a prebuilt archive or compile from source.
 * A build is considered heavy when the selected variants differ from the defaults, when a
 * heavy toolchain is still missing, or when more than fifteen build dependencies are missing.
 */
public final class BuildCostAnalyzer {

    private static final Set<String> HEAVY_TOOLS = Set.of(
            "llvm", "clang", "rust", "cargo", "zig", "gcc", "cmake", "go");
    private static final Pattern GCC_VERSION = Pattern.compile("gcc\\d+");
    private static final int MISSING_DEPENDENCY_THRESHOLD = 15;

    private BuildCostAnalyzer() {
    }

    public static BuildCost analyze(PortDependencies dependencies,
                                    Collection<String> installedNames,
                                    Set<String> selectedVariants,
                                    Set<String> defaultVariants) {
        PortDependencies deps = dependencies == null
                ? new PortDependencies(List.of(), List.of())
                : dependencies;
        Set<String> installed = installedNames == null
                ? Set.of()
                : new HashSet<>(installedNames);
        List<String> missing = deps.build().stream()
                .filter(dependency -> !installed.contains(dependency))
                .toList();
        Set<String> heavyTools = new TreeSet<>();
        for (String dependency : missing) {
            if (isHeavyTool(dependency)) {
                heavyTools.add(dependency);
            }
        }
        Set<String> selected = selectedVariants == null ? Set.of() : selectedVariants;
        Set<String> defaults = defaultVariants == null ? Set.of() : defaultVariants;
        boolean customVariants = !selected.equals(defaults);
        boolean heavy = customVariants
                || !heavyTools.isEmpty()
                || missing.size() > MISSING_DEPENDENCY_THRESHOLD;
        return new BuildCost(heavy, customVariants, List.copyOf(heavyTools),
                missing.size(), deps.build().size());
    }

    private static boolean isHeavyTool(String name) {
        if (HEAVY_TOOLS.contains(name)) {
            return true;
        }
        if (name.startsWith("llvm-") || name.startsWith("clang-")) {
            return true;
        }
        return GCC_VERSION.matcher(name).matches();
    }
}
