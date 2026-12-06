package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Parses the install-preview reads:
 *
 * <ul>
 *   <li>{@code port -q info --index --line --version --categories --maintainers --platforms
 *       --homepage --license --description <name>} – one tab-separated row.</li>
 *   <li>{@code port -q contents --size --units B <name>} – one size/line pair per installed
 *       file; sizes are summed for the install preview.</li>
 * </ul>
 *
 * Warning lines are ignored, missing fields become empty, and a malformed row never throws.
 */
public final class InstallPreviewParser {

    public static final int MAX_LINES = 5_000;
    public static final int MAX_MAINTAINERS = 10;
    public static final int MAX_CATEGORIES = 20;
    public static final int MAX_PLATFORMS = 20;

    private static final Pattern WARNING =
            Pattern.compile("^(?:Warning|Error)\\s*:", Pattern.CASE_INSENSITIVE);

    private InstallPreviewParser() {
    }

    /** Parsed fields from the single info row; empty fields when the row cannot be read. */
    public record Fields(String version, List<String> categories, List<String> maintainers,
                         List<String> platforms, String homepage, String license,
                         String description) {

        public Fields {
            version = version == null ? "" : version.strip();
            categories = bounded(categories, MAX_CATEGORIES);
            maintainers = bounded(maintainers, MAX_MAINTAINERS);
            platforms = bounded(platforms, MAX_PLATFORMS);
            homepage = homepage == null ? "" : homepage.strip();
            license = license == null ? "" : license.strip();
            description = description == null ? "" : description.strip();
        }

        public static Fields empty() {
            return new Fields("", List.of(), List.of(), List.of(), "", "", "");
        }

        public PortInfo info() {
            return new PortInfo(homepage, description, license);
        }
    }

    public static Fields parseInfo(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return Fields.empty();
        }
        for (String line : lines) {
            if (line == null || line.isBlank() || WARNING.matcher(line.strip()).find()) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            if (cells.length < 2) {
                continue;
            }
            return new Fields(
                    cell(cells, 0),
                    split(cells, 1, MAX_CATEGORIES),
                    maintainers(cell(cells, 2)),
                    split(cells, 3, MAX_PLATFORMS),
                    cell(cells, 4),
                    cell(cells, 5),
                    cell(cells, 6));
        }
        return Fields.empty();
    }

    /**
     * Sums the leading byte count of every {@code contents --size --units B} line. Lines without a
     * numeric first token are skipped. Returns a formatted size, or an empty string when nothing
     * usable was found.
     */
    public static String parseContentsSize(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        long total = 0;
        int counted = 0;
        int seen = 0;
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            if (++seen > MAX_LINES) {
                break;
            }
            String text = line.strip();
            int space = text.indexOf(' ');
            String token = space < 0 ? text : text.substring(0, space);
            try {
                long bytes = Long.parseLong(token);
                if (bytes >= 0) {
                    total = saturatingAdd(total, bytes);
                    counted++;
                }
            } catch (NumberFormatException ignored) {
                // Header or warning line: not a size.
            }
        }
        return counted == 0 ? "" : ByteSizes.format(total, 1);
    }

    private static long saturatingAdd(long left, long right) {
        if (Long.MAX_VALUE - left < right) {
            return Long.MAX_VALUE;
        }
        return left + right;
    }

    private static String cell(String[] cells, int index) {
        return index < cells.length && cells[index] != null ? cells[index].strip() : "";
    }

    /** Comma-separated MacPorts field; duplicates keep their first occurrence. */
    private static List<String> split(String[] cells, int index, int limit) {
        String raw = cell(cells, index);
        if (raw.isBlank()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String part : raw.split(",")) {
            String value = part == null ? "" : part.strip();
            if (value.isEmpty() || values.contains(value)) {
                continue;
            }
            values.add(value);
            if (values.size() >= limit) {
                break;
            }
        }
        return List.copyOf(values);
    }

    /**
     * MacPorts prints maintainers as {@code email handle,email handle,openmaintainer}; splitting on
     * commas keeps the entries readable without trying to invent structure.
     */
    private static List<String> maintainers(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String part : raw.split(",")) {
            String value = part == null ? "" : part.strip();
            if (value.isEmpty() || values.contains(value)) {
                continue;
            }
            values.add(value);
            if (values.size() >= MAX_MAINTAINERS) {
                break;
            }
        }
        return List.copyOf(values);
    }

    private static List<String> bounded(List<String> values, int limit) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> copy = new ArrayList<>(Math.min(values.size(), limit));
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            copy.add(value.strip());
            if (copy.size() >= limit) {
                break;
            }
        }
        return List.copyOf(copy);
    }
}
