package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses {@code port -q deps <name>}. Output uses labelled lines with comma-separated names:
 *
 * <pre>
 * Extract Dependencies: xz
 * Build Dependencies:   cctools, gmake, pkgconfig
 * Library Dependencies: bzip2, cairo
 * Runtime Dependencies: foo
 * </pre>
 *
 * Unknown labels, warnings and blank lines are skipped; one odd line never fails the list.
 */
public final class PortDependencyParser {

    private static final Pattern LINE = Pattern.compile(
            "^(Extract|Build|Library|Runtime) Dependencies:\\s*(.*)$",
            Pattern.CASE_INSENSITIVE);

    private PortDependencyParser() {
    }

    public static PortDependencies parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return new PortDependencies(List.of(), List.of());
        }
        List<String> build = new ArrayList<>();
        List<String> extract = new ArrayList<>();
        List<String> library = new ArrayList<>();
        List<String> runtime = new ArrayList<>();
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            Matcher matcher = LINE.matcher(line.strip());
            if (!matcher.matches()) {
                continue;
            }
            List<String> target = switch (matcher.group(1).toLowerCase(Locale.ROOT)) {
                case "build" -> build;
                case "extract" -> extract;
                case "library" -> library;
                default -> runtime;
            };
            addTokens(target, matcher.group(2));
        }
        List<String> combinedBuild = new ArrayList<>(build);
        combinedBuild.addAll(extract);
        List<String> combinedRuntime = new ArrayList<>(library);
        combinedRuntime.addAll(runtime);
        return new PortDependencies(combinedBuild, combinedRuntime);
    }

    private static void addTokens(List<String> target, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        for (String token : value.split(",")) {
            String dependency = token.strip();
            if (!dependency.isEmpty()) {
                target.add(dependency);
            }
        }
    }
}
