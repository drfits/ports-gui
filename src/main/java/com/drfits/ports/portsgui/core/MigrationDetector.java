package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Detects the MacPorts platform-mismatch message that appears after a major macOS upgrade or an
 * architecture move. Pure, bounded and toolkit-free: callers pass command output, never UI text.
 */
public final class MigrationDetector {

    /** Only the tail is scanned: the marker is at the end of a failed command's output. */
    public static final int MAX_INPUT = 4096;
    public static final int MAX_REASON = 200;
    private static final int BEFORE = 60;
    private static final int AFTER = 200;
    private static final List<String> MARKERS = List.of(
            "does not match expected platform",
            "does not match the expected platform");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private MigrationDetector() {
    }

    /**
     * Returns a short, human-readable reason when the output contains the platform-mismatch
     * marker. The {@code port migrate} hint is intentionally not required: refresh errors carry
     * only the first stderr line, and requiring it would fire on {@code port migrate --help} text.
     */
    public static Optional<String> detect(String output) {
        String normalized = normalize(output);
        if (normalized.isEmpty()) {
            return Optional.empty();
        }
        String lower = normalized.toLowerCase(Locale.ROOT);
        int index = -1;
        int length = 0;
        for (String marker : MARKERS) {
            int found = lower.indexOf(marker);
            if (found >= 0 && (index < 0 || found < index)) {
                index = found;
                length = marker.length();
            }
        }
        if (index < 0) {
            return Optional.empty();
        }
        int start = Math.max(0, index - BEFORE);
        int end = Math.min(normalized.length(), index + length + AFTER);
        return Optional.of(capped(normalized.substring(start, end).strip()));
    }

    /** Tail slice, whitespace collapsed, stripped and lowercased so matching is locale-free. */
    static String normalize(String output) {
        if (output == null) {
            return "";
        }
        String value = output.length() > MAX_INPUT
                ? output.substring(output.length() - MAX_INPUT)
                : output;
        return WHITESPACE.matcher(value).replaceAll(" ").strip();
    }

    /** Caps a reason at {@link #MAX_REASON} characters including the ellipsis. */
    static String capped(String text) {
        if (text.length() <= MAX_REASON) {
            return text;
        }
        return text.substring(0, MAX_REASON - 1) + "…";
    }
}
