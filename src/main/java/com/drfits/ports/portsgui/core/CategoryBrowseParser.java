package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Parses the output of one {@code port search --category … --name --description --line} browse.
 *
 * <p>One pass over the captured lines: distinct names give the exact total, the first
 * {@link PortSearchParser#MAX_RESULTS} hits are kept for the table, and the full distinct name set
 * is returned so installed counts do not stop at the row cap. Malformed and warning lines are
 * ignored, never fatal.</p>
 */
public final class CategoryBrowseParser {

    private CategoryBrowseParser() {
    }

    /** Deterministic parse of one browse output; never throws on a bad row. */
    public static CategoryBrowse parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return CategoryBrowse.empty();
        }
        Set<String> names = new LinkedHashSet<>();
        List<PortSearchHit> hits = new ArrayList<>(Math.min(PortSearchParser.MAX_RESULTS, 64));
        for (String line : lines) {
            PortSearchHit hit = PortSearchParser.parseLine(line);
            if (hit == null || !names.add(hit.name())) {
                continue;
            }
            if (hits.size() < PortSearchParser.MAX_RESULTS) {
                hits.add(hit);
            }
        }
        return new CategoryBrowse(hits, names.size(), names);
    }
}
