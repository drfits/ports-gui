package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Parses {@code port -q select --summary}. Quiet output has no header; non-quiet output starts
 * with {@code Name Selected Options}. Rows are space-padded columns:
 *
 * <pre>
 * python    python314  python314 none
 * clang     none       mp-clang-23 none
 * </pre>
 *
 * <p>Malformed rows are skipped, options are deduplicated, the current selection and {@code none}
 * are ensured so the UI can always show the truth and clear a group. Both lists are bounded.
 */
public final class SelectGroupParser {

    /** Hard cap on retained groups; the host has a handful, the bound only guards bad input. */
    public static final int MAX_GROUPS = 200;

    private SelectGroupParser() {
    }

    public static List<SelectGroup> parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        List<SelectGroup> groups = new ArrayList<>();
        for (String line : lines) {
            if (groups.size() >= MAX_GROUPS) {
                break;
            }
            SelectGroup group = parseLine(line);
            if (group != null) {
                groups.add(group);
            }
        }
        return List.copyOf(groups);
    }

    private static SelectGroup parseLine(String line) {
        if (line == null || line.isBlank()) {
            return null;
        }
        String[] tokens = line.strip().split("\\s+");
        if (tokens.length < 2) {
            return null;
        }
        if (tokens[0].equalsIgnoreCase("Name") && tokens[1].equalsIgnoreCase("Selected")) {
            return null;
        }
        String name = tokens[0];
        String selected = tokens[1];
        List<String> options = new ArrayList<>(Math.min(tokens.length, SelectGroup.MAX_OPTIONS));
        for (int i = 2; i < tokens.length; i++) {
            appendOption(options, tokens[i]);
        }
        if (!SelectGroup.NONE.equals(selected)) {
            appendOption(options, selected);
        }
        appendOption(options, SelectGroup.NONE);
        return new SelectGroup(name, selected, options);
    }

    private static void appendOption(List<String> options, String option) {
        if (options.size() >= SelectGroup.MAX_OPTIONS || options.contains(option)) {
            return;
        }
        options.add(option);
    }
}
