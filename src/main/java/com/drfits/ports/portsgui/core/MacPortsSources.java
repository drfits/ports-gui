package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Read-only model of {@code <prefix>/etc/macports/sources.conf} (#8). One entry per enabled
 * source; comments (full-line and inline), blank lines and bracket decorations are tolerated, and
 * the list is capped so a pathological file can never grow memory. Parsing never throws.
 */
public record MacPortsSources(List<Entry> entries, boolean readable) {

    public static final int MAX_ENTRIES = 32;

    public record Entry(String url, String options) {

        public Entry {
            url = url == null ? "" : url.strip();
            options = options == null ? "" : options.strip();
        }

        /** Human-readable single row, e.g. {@code rsync://…/ports.tar [default]}. */
        public String display() {
            return options.isEmpty() ? url : url + " [" + options + "]";
        }
    }

    public MacPortsSources {
        entries = entries == null ? List.of() : List.copyOf(entries);
    }

    public static MacPortsSources unreadable() {
        return new MacPortsSources(List.of(), false);
    }

    public static MacPortsSources parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return new MacPortsSources(List.of(), true);
        }
        List<Entry> entries = new ArrayList<>(MAX_ENTRIES);
        for (String line : lines) {
            String text = stripComment(line).strip();
            if (text.isEmpty()) {
                continue;
            }
            entries.add(entry(text));
            if (entries.size() == MAX_ENTRIES) {
                break;
            }
        }
        return new MacPortsSources(entries, true);
    }

    private static String stripComment(String line) {
        if (line == null) {
            return "";
        }
        int hash = line.indexOf('#');
        return hash < 0 ? line : line.substring(0, hash);
    }

    private static Entry entry(String text) {
        int space = firstSpace(text);
        if (space < 0) {
            return new Entry(text, "");
        }
        return new Entry(text.substring(0, space), options(text.substring(space)));
    }

    private static int firstSpace(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static String options(String raw) {
        String trimmed = Objects.requireNonNullElse(raw, "").strip();
        if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length() >= 2) {
            return trimmed.substring(1, trimmed.length() - 1).strip();
        }
        return trimmed;
    }
}
