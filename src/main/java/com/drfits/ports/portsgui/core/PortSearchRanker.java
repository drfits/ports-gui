package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure ranking and filtering for search matches. Order is exact name, name prefix, name substring,
 * description, category; ties fall back to a case-insensitive name sort so repeated queries render
 * deterministically. Every method is bounded and allocates only result-sized lists.
 */
public final class PortSearchRanker {

    /** Distinct categories offered by one result set; MacPorts has far fewer in practice. */
    public static final int MAX_CATEGORIES = 64;
    private static final int UNRANKED = 5;

    private static final Comparator<Ranked> ORDER = Comparator
            .comparingInt((Ranked ranked) -> ranked.score())
            .thenComparing(ranked -> ranked.hit().name().toLowerCase(Locale.ROOT));

    private PortSearchRanker() {
    }

    /** Ranked, de-duplicated top {@code max} matches; {@code query} is stripped. */
    public static List<PortSearchHit> rank(List<PortSearchHit> hits, String query, int max) {
        if (hits == null || hits.isEmpty() || max <= 0) {
            return List.of();
        }
        String term = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) {
            return hits.stream().limit(max).toList();
        }
        List<Ranked> ranked = new ArrayList<>(hits.size());
        for (PortSearchHit hit : hits) {
            if (hit != null) {
                ranked.add(new Ranked(hit, score(hit, term)));
            }
        }
        ranked.sort(ORDER);
        return ranked.stream()
                .limit(Math.min(max, PortSearchParser.MAX_RESULTS))
                .map(Ranked::hit)
                .toList();
    }

    /** Removes language module subports when {@code hide} is set; order and identity are kept. */
    public static List<PortSearchHit> filterLibrary(List<PortSearchHit> hits, boolean hide) {
        if (hits == null || hits.isEmpty() || !hide) {
            return hits == null ? List.of() : hits;
        }
        return hits.stream().filter(hit -> !hit.librarySubport()).toList();
    }

    /** Number of rows the library filter would remove; never negative. */
    public static int hiddenLibraryCount(List<PortSearchHit> hits) {
        if (hits == null || hits.isEmpty()) {
            return 0;
        }
        return (int) hits.stream().filter(PortSearchHit::librarySubport).count();
    }

    /** Distinct categories in stable case-insensitive order, bounded. */
    public static List<String> categories(List<PortSearchHit> hits) {
        if (hits == null || hits.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (PortSearchHit hit : hits) {
            for (String category : hit.categories()) {
                if (!category.isBlank()) {
                    unique.add(category);
                }
            }
        }
        return unique.stream().limit(MAX_CATEGORIES).toList();
    }

    /** True when the hit carries the category, comparing without case. */
    public static boolean inCategory(PortSearchHit hit, String category) {
        if (hit == null || category == null || category.isBlank()) {
            return false;
        }
        for (String value : hit.categories()) {
            if (value.equalsIgnoreCase(category)) {
                return true;
            }
        }
        return false;
    }

    private static int score(PortSearchHit hit, String term) {
        String name = hit.name().toLowerCase(Locale.ROOT);
        if (name.equals(term)) {
            return 0;
        }
        if (name.startsWith(term)) {
            return 1;
        }
        if (name.contains(term)) {
            return 2;
        }
        if (hit.description().toLowerCase(Locale.ROOT).contains(term)) {
            return 3;
        }
        for (String category : hit.categories()) {
            if (category.toLowerCase(Locale.ROOT).contains(term)) {
                return 4;
            }
        }
        return UNRANKED;
    }

    private record Ranked(PortSearchHit hit, int score) {
    }
}
