package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Bounded failure summary shown with a failed privileged run. Only the last few non-blank lines
 * survive, whitespace is collapsed and the result is capped, so a noisy build log cannot flood
 * the status bar or the progress banner.
 */
public final class FailureTail {

    public static final int MAX_LINES = 3;
    public static final int MAX_CHARS = 300;
    public static final int LOOKBACK = 20;

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private FailureTail() {
    }

    /** Tail of the most recent lines; null or blank input yields an empty string. */
    public static String from(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        int start = Math.max(0, lines.size() - LOOKBACK);
        List<String> kept = new ArrayList<>(MAX_LINES);
        for (int i = lines.size() - 1; i >= start && kept.size() < MAX_LINES; i--) {
            String value = collapse(lines.get(i));
            if (!value.isEmpty()) {
                kept.add(0, value);
            }
        }
        String text = String.join(" ", kept);
        return text.length() <= MAX_CHARS
                ? text
                : text.substring(0, MAX_CHARS - 1) + "\u2026";
    }

    private static String collapse(String line) {
        return line == null ? "" : WHITESPACE.matcher(line).replaceAll(" ").strip();
    }
}
