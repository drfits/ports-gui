package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parses {@code port search --name --description --line <term>}. Non-quiet line output is
 * tab-separated: {@code name, version, categories, description}. Warning and error lines are
 * ignored, as is any line that cannot start with a port name (names never contain whitespace).
 * Short rows degrade gracefully; duplicates collapse in MacPorts' own order.
 */
public final class PortSearchParser {

    /** Raw rows read from one command: bounded before ranking so a huge index cannot grow memory. */
    public static final int MAX_PARSED = 500;
    /** Hard cap on one ranked result set shown to the user. */
    public static final int MAX_RESULTS = 100;

    private PortSearchParser() {
    }

    /** Bounded, tolerant parse of detailed line output; {@code max} above the cap is clamped. */
    public static List<PortSearchHit> parseHits(List<String> lines, int max) {
        if (lines == null || lines.isEmpty() || max <= 0) {
            return List.of();
        }
        int limit = Math.min(max, MAX_PARSED);
        Set<String> seen = new LinkedHashSet<>();
        List<PortSearchHit> hits = new ArrayList<>(Math.min(limit, 64));
        for (String line : lines) {
            if (hits.size() >= limit) {
                break;
            }
            PortSearchHit hit = parseLine(line);
            if (hit == null || !seen.add(hit.name())) {
                continue;
            }
            hits.add(hit);
        }
        return List.copyOf(hits);
    }

    /** One tolerant line parse, shared with {@link CategoryBrowseParser}. */
    static PortSearchHit parseLine(String line) {
        if (line == null) {
            return null;
        }
        String text = line.strip();
        if (text.isEmpty()) {
            return null;
        }
        String[] cells = text.split("\t", -1);
        String name = cells[0].strip();
        if (name.isEmpty() || name.chars().anyMatch(Character::isWhitespace)) {
            return null;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith("warning:") || lower.startsWith("error:")) {
            return null;
        }
        String version = cells.length > 1 ? cells[1] : "";
        List<String> categories = cells.length > 2 ? splitCategories(cells[2]) : List.of();
        String description = "";
        if (cells.length > 3) {
            StringBuilder joined = new StringBuilder();
            for (int i = 3; i < cells.length; i++) {
                if (cells[i].isBlank()) {
                    continue;
                }
                if (!joined.isEmpty()) {
                    joined.append(' ');
                }
                joined.append(cells[i].strip());
            }
            description = joined.toString();
        }
        return new PortSearchHit(name, version, categories, description);
    }

    private static List<String> splitCategories(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        Set<String> categories = new LinkedHashSet<>();
        for (String part : value.strip().split("\\s+")) {
            if (!part.isBlank()) {
                categories.add(part);
            }
            if (categories.size() >= PortSearchHit.MAX_CATEGORIES) {
                break;
            }
        }
        return List.copyOf(categories);
    }
}
