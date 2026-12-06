package com.drfits.ports.portsgui.core;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Collects port names from {@code port fetch outdated} output. MacPorts streams human text, not
 * machine-readable events, so the parser matches the phase lines and ignores everything else:
 *
 * <pre>
 * ---&gt;  Fetching archive for zlib
 * ---&gt;  Fetching distfiles for python314
 * </pre>
 *
 * Unknown, blank and malformed lines are ignored. The set is capped so a long run can never grow
 * the session state without limit.
 */
public final class FetchLogParser {

    public static final int MAX_NAMES = 20_000;
    private static final int MAX_NAME_LENGTH = 128;
    private static final Pattern PHASE = Pattern.compile(
            "^\\s*--->\\s+Fetching\\s+(?:archive|distfiles?)\\s+for\\s+(\\S+).*$");

    private final Set<String> names = new LinkedHashSet<>();

    /** Total: never throws on unexpected input. */
    public void accept(String line) {
        if (line == null || line.isBlank() || names.size() >= MAX_NAMES) {
            return;
        }
        Matcher matcher = PHASE.matcher(line);
        if (!matcher.matches()) {
            return;
        }
        String name = normalize(matcher.group(1));
        if (name == null) {
            return;
        }
        if (names.size() < MAX_NAMES) {
            names.add(name);
        }
    }

    /** Immutable snapshot of the names seen so far, in first-seen order up to the cap. */
    public Set<String> names() {
        return Set.copyOf(names);
    }

    /**
     * Strips surrounding punctuation, truncates at {@code @} so {@code zlib@1.3.1_0+universal}
     * becomes {@code zlib}, then rejects empty, path-like and overlong tokens.
     */
    private static String normalize(String token) {
        int start = 0;
        int end = token.length();
        while (start < end && !isNameChar(token.charAt(start))) {
            start++;
        }
        while (end > start && !isNameChar(token.charAt(end - 1))) {
            end--;
        }
        if (start >= end) {
            return null;
        }
        String value = token.substring(start, end);
        int at = value.indexOf('@');
        if (at >= 0) {
            value = value.substring(0, at);
        }
        if (value.isBlank() || value.length() > MAX_NAME_LENGTH || value.indexOf('/') >= 0) {
            return null;
        }
        return value;
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.' || c == '+';
    }
}
