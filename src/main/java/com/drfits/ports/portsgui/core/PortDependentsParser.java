package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Parses {@code port -q dependents <name>}: one port name per line, no other text. Names are
 * returned sorted and distinct. Warnings, errors, blank lines and prose are skipped.
 */
public final class PortDependentsParser {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.+-]+");

    private PortDependentsParser() {
    }

    public static List<String> parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        Set<String> names = new TreeSet<>();
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            String text = line.strip();
            if (NAME.matcher(text).matches()) {
                names.add(text);
            }
        }
        return List.copyOf(names);
    }
}
