package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Descriptive metadata for one port: its homepage, a one-line summary, its license, its
 * maintainers and the full MacPorts description. Missing fields are normalized to empty values so
 * callers never handle {@code null}.
 *
 * <p>The long text is normalized and bounded here: whitespace is collapsed, paragraph breaks are
 * preserved (at most one blank line between paragraphs) and the text is capped on a word boundary,
 * so no inspector label can grow past {@link #MAX_LONG_DESCRIPTION}.</p>
 *
 * @param homepage        the port homepage, empty when unknown
 * @param description     the one-line summary used by tables, result rows and the catalog
 * @param license         the short license identifier
 * @param maintainers     bounded, deduplicated handles
 * @param longDescription the full MacPorts {@code long_description}, empty when absent
 */
public record PortInfo(String homepage, String description, String license,
                       List<String> maintainers, String longDescription) {

    /** MacPorts ports rarely list more than a handful of maintainers; the cap keeps details small. */
    public static final int MAX_MAINTAINERS = 8;

    /** Inspector body cap: long enough for a real port, short enough to bound one label. */
    public static final int MAX_LONG_DESCRIPTION = 8_000;

    private static final Pattern BLANK_RUN = Pattern.compile("\\n[ \\t]*\\n+");
    private static final Pattern INLINE_SPACE = Pattern.compile("[ \\t\\f\\u00a0]+");

    /** Compatibility constructor for callers that only have homepage and summary. */
    public PortInfo(String homepage, String description) {
        this(homepage, description, "", List.of());
    }

    /** Compatibility constructor for callers that have a license but no maintainers. */
    public PortInfo(String homepage, String description, String license) {
        this(homepage, description, license, List.of());
    }

    /** Compatibility constructor for callers without a long description. */
    public PortInfo(String homepage, String description, String license,
                    List<String> maintainers) {
        this(homepage, description, license, maintainers, "");
    }

    public PortInfo {
        homepage = homepage == null ? "" : homepage.strip();
        description = description == null ? "" : description.strip();
        license = license == null ? "" : license.strip();
        maintainers = bounded(maintainers);
        longDescription = normalizeLongDescription(longDescription);
    }

    /**
     * What the inspector shows: the full text when the port has one, otherwise the short summary.
     * Empty when neither exists, so callers can render their own honest placeholder.
     */
    public String displayDescription() {
        return longDescription.isBlank() ? description : longDescription;
    }

    /**
     * Collapses CRLF and inline whitespace, keeps paragraph breaks (max one blank line), trims the
     * edges and caps the text on a word boundary. Never returns {@code null}.
     */
    private static String normalizeLongDescription(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String text = raw.replace("\r\n", "\n").replace('\r', '\n').strip();
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\n", -1)) {
            lines.add(INLINE_SPACE.matcher(line.strip()).replaceAll(" "));
        }
        String normalized = BLANK_RUN.matcher(String.join("\n", lines)).replaceAll("\n\n").strip();
        return cap(normalized);
    }

    private static String cap(String text) {
        if (text.length() <= MAX_LONG_DESCRIPTION) {
            return text;
        }
        int cut = text.lastIndexOf(' ', MAX_LONG_DESCRIPTION);
        if (cut < MAX_LONG_DESCRIPTION / 2) {
            cut = MAX_LONG_DESCRIPTION;
        }
        return text.substring(0, cut).strip() + "\u2026";
    }

    private static List<String> bounded(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> copy = new ArrayList<>(Math.min(values.size(), MAX_MAINTAINERS));
        for (String value : values) {
            if (copy.size() >= MAX_MAINTAINERS) {
                break;
            }
            if (value == null || value.isBlank()) {
                continue;
            }
            String entry = value.strip();
            if (!copy.contains(entry)) {
                copy.add(entry);
            }
        }
        return List.copyOf(copy);
    }
}
