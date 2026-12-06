package com.drfits.ports.portsgui.core;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Bounded batch description lookup for installed rows.
 *
 * <p>Installed rows need one short description each, but a per-row {@code port info} call is not
 * acceptable. One anchored {@code port search --name --line --regex "^(a|b|…)$"} returns the same
 * data for every requested name in a single process. This class owns the two fragile parts – Tcl
 * regex escaping and the hard caps – so the service and the tests share one rule set.
 */
public final class PortDescriptions {

    /** Maximum names sent in one regex expression. */
    public static final int MAX_NAMES = 256;
    /** Maximum length of the composed expression, below the argv capture limit. */
    public static final int MAX_EXPRESSION = 8_000;

    private PortDescriptions() {
    }

    /**
     * Anchored alternation for {@code names}, or empty when there is nothing safe to ask for.
     * Names are deduplicated in encounter order and every non-alphanumeric character is escaped,
     * so {@code libc++} cannot turn into a regex quantifier. Exceeding either cap returns empty
     * instead of sending an unbounded command.
     */
    public static Optional<String> expression(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return Optional.empty();
        }
        Set<String> unique = new LinkedHashSet<>();
        StringBuilder expression = new StringBuilder(2 + names.size() * 12);
        expression.append("^(");
        for (String name : names) {
            if (unique.size() >= MAX_NAMES) {
                break;
            }
            if (name == null || name.isBlank() || !unique.add(name.strip())) {
                continue;
            }
            if (unique.size() > 1) {
                expression.append('|');
            }
            escape(name.strip(), expression);
            if (expression.length() > MAX_EXPRESSION) {
                return Optional.empty();
            }
        }
        if (unique.isEmpty()) {
            return Optional.empty();
        }
        expression.append(")$");
        return expression.length() > MAX_EXPRESSION
                ? Optional.empty()
                : Optional.of(expression.toString());
    }

    /**
     * Maps parsed hits back to {@code name → description}. Blank descriptions and names outside
     * the request are dropped; the result is insertion-ordered and capped at {@link #MAX_NAMES}.
     */
    public static Map<String, String> collect(List<PortSearchHit> hits, Set<String> names) {
        if (hits == null || hits.isEmpty() || names == null || names.isEmpty()) {
            return Map.of();
        }
        Map<String, String> descriptions = new LinkedHashMap<>();
        for (PortSearchHit hit : hits) {
            if (descriptions.size() >= MAX_NAMES) {
                break;
            }
            if (hit == null || !names.contains(hit.name()) || hit.description().isBlank()) {
                continue;
            }
            descriptions.putIfAbsent(hit.name(), hit.description());
        }
        return Map.copyOf(descriptions);
    }

    private static void escape(String name, StringBuilder target) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!Character.isLetterOrDigit(c)) {
                target.append('\\');
            }
            target.append(c);
        }
    }
}
