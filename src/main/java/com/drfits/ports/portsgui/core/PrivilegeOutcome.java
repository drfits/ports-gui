package com.drfits.ports.portsgui.core;

import java.util.Locale;

/**
 * Result of a privileged command: success, a user cancellation of the macOS authorization
 * prompt, or a genuine failure. Cancellation is not an error and must not be reported as one.
 */
public enum PrivilegeOutcome {
    SUCCEEDED,
    CANCELED,
    FAILED;

    /** Only the last characters of the output are inspected; text matching stays bounded. */
    public static final int TAIL_WINDOW = 4096;

    /**
     * Classifies a completed privileged run. Exit code {@code 0} wins over any text, the
     * osascript cancellation code {@code -128} is honored directly, and the merged output tail
     * is matched case-insensitively against the English phrases macOS prints when the user
     * cancels or the language-independent {@code (-128)} token of a localized message.
     */
    public static PrivilegeOutcome classify(int exitCode, String outputTail) {
        if (exitCode == 0) {
            return SUCCEEDED;
        }
        if (exitCode == -128) {
            return CANCELED;
        }
        return mentionsCancellation(outputTail) ? CANCELED : FAILED;
    }

    private static boolean mentionsCancellation(String outputTail) {
        if (outputTail == null || outputTail.isBlank()) {
            return false;
        }
        int end = outputTail.length();
        String window = outputTail.substring(Math.max(0, end - TAIL_WINDOW), end)
                .toLowerCase(Locale.ROOT);
        return window.contains("user canceled")
                || window.contains("user cancelled")
                // macOS localizes the osascript message; the numeric code survives translation.
                || window.contains("(-128)");
    }
}
