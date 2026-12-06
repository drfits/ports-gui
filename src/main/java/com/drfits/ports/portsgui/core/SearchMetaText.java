package com.drfits.ports.portsgui.core;

/**
 * Pure formatting for the search meta detail line: an optional hidden library-subport count and an
 * optional truncation note, joined with the shared separator. No JavaFX imports, so it is unit
 * tested without a toolkit.
 */
public final class SearchMetaText {

    private static final String SEPARATOR = " · ";

    private SearchMetaText() {
    }

    /**
     * Builds the detail line. The hidden segment is added only when rows were hidden, the
     * truncation segment only when the result cap was reached. A zero hidden count yields no
     * segment and leaves no blank slot.
     */
    public static String detail(Messages messages, int hidden, int limit, boolean truncated) {
        String line = "";
        if (hidden > 0) {
            line = append(line, messages.t("search.resultsHidden", hidden));
        }
        if (truncated) {
            line = append(line, messages.t("search.truncated", limit));
        }
        return line;
    }

    private static String append(String line, String segment) {
        if (segment == null || segment.isEmpty()) {
            return line;
        }
        return line.isEmpty() ? segment : line + SEPARATOR + segment;
    }
}
