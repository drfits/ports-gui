package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One variant selection: the added and removed names derived from the inspector checkboxes. Tokens
 * are stored without their sign, split into added and removed lists, deduplicated and bounded so a
 * long list can never grow argv or the confirmation dialog without limit.
 *
 * <p>The accepted grammar is {@code [A-Za-z0-9][A-Za-z0-9_.-]*}. Names that do not match are
 * dropped rather than passed to the CLI.
 */
public final class VariantTokens {

    public static final int MAX_TOKENS = 32;
    public static final int MAX_TOKEN_LENGTH = 48;

    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]*");

    private final List<String> added;
    private final List<String> removed;

    private VariantTokens(List<String> added, List<String> removed) {
        this.added = List.copyOf(added);
        this.removed = List.copyOf(removed);
    }

    public static VariantTokens empty() {
        return new VariantTokens(List.of(), List.of());
    }

    /**
     * Builds tokens from already-selected variant names (the inspector checkbox delta). Names that
     * would not survive {@link #selection} are dropped rather than passed to the CLI.
     */
    public static VariantTokens of(List<String> added, List<String> removed) {
        List<String> safeAdded = selection(added);
        List<String> safeRemoved = selection(removed);
        safeRemoved.removeAll(safeAdded);
        return new VariantTokens(safeAdded, safeRemoved);
    }

    /**
     * Sanitizes a full checked set for display: signs stripped, blanks and unsafe names dropped,
     * duplicates removed, capped at {@link #MAX_TOKENS}.
     */
    public static List<String> selection(List<String> names) {
        List<String> safe = new ArrayList<>();
        if (names == null) {
            return safe;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String raw : names) {
            if (raw == null) {
                continue;
            }
            String value = raw.strip();
            if (value.startsWith("+") || value.startsWith("-")) {
                value = value.substring(1);
            }
            if (value.isEmpty() || value.length() > MAX_TOKEN_LENGTH
                    || !TOKEN.matcher(value).matches() || !seen.add(value)) {
                continue;
            }
            if (safe.size() >= MAX_TOKENS) {
                break;
            }
            safe.add(value);
        }
        return safe;
    }

    public List<String> added() {
        return added;
    }

    public List<String> removed() {
        return removed;
    }

    public boolean isEmpty() {
        return added.isEmpty() && removed.isEmpty();
    }

    /** Canonical argv fragment: {@code +added -removed}, empty when nothing is selected. */
    public String text() {
        StringBuilder text = new StringBuilder();
        for (String name : added) {
            append(text, '+', name);
        }
        for (String name : removed) {
            append(text, '-', name);
        }
        return text.toString();
    }

    private static void append(StringBuilder text, char sign, String name) {
        if (!text.isEmpty()) {
            text.append(' ');
        }
        text.append(sign).append(name);
    }
}
