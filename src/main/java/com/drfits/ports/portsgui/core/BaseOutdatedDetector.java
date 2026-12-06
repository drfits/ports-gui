package com.drfits.ports.portsgui.core;

import java.util.Locale;

/**
 * One-shot matcher for MacPorts' stale-base messages in privileged command output. Bounded: a
 * line longer than {@link #MAX_LINE} is ignored, and the first match latches so a streaming
 * caller never queues the same notice twice.
 */
public final class BaseOutdatedDetector {

    static final int MAX_LINE = 512;
    private static final String BASE_MARKER = "macports base is outdated";
    private static final String PLEASE_RUN = "please run";
    private static final String SELFUPDATE = "port selfupdate";

    private boolean found;

    /** Returns true exactly once, on the line that first proves the base is outdated. */
    public boolean accept(String line) {
        if (found || line == null || line.length() > MAX_LINE) {
            return false;
        }
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.contains(BASE_MARKER)
                || (lower.contains(PLEASE_RUN) && lower.contains(SELFUPDATE))) {
            found = true;
            return true;
        }
        return false;
    }

    public boolean found() {
        return found;
    }
}
