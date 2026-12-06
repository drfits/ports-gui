package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortSearchRankerTest {

    private static PortSearchHit hit(String name, String description, String... categories) {
        return new PortSearchHit(name, "1.0", List.of(categories), description);
    }

    @Test
    void ranksExactPrefixSubstringDescriptionCategoryThenUnranked() {
        List<PortSearchHit> hits = List.of(
                hit("other", "no match here", "misc"),
                hit("xlibfoo", "anonymous", "misc"),
                hit("something", "description mentions lib", "misc"),
                hit("catx", "anonymous", "libs"),
                hit("libpng", "anonymous", "graphics"),
                hit("lib", "anonymous", "archivers"));

        assertEquals(List.of("lib", "libpng", "xlibfoo", "something", "catx", "other"),
                PortSearchRanker.rank(hits, " lib ", 100).stream()
                        .map(PortSearchHit::name).toList());
    }

    @Test
    void tiesBreakOnCaseInsensitiveName() {
        List<PortSearchHit> hits = List.of(
                hit("libZ", "", "x"), hit("liba", "", "x"), hit("LibB", "", "x"));

        assertEquals(List.of("liba", "LibB", "libZ"),
                PortSearchRanker.rank(hits, "lib", 100).stream()
                        .map(PortSearchHit::name).toList());
    }

    @Test
    void capsRankedResults() {
        List<PortSearchHit> hits = java.util.stream.IntStream.range(0, 120)
                .mapToObj(index -> hit("lib" + index, "", "x"))
                .toList();

        assertEquals(PortSearchParser.MAX_RESULTS,
                PortSearchRanker.rank(hits, "lib", 500).size());
    }

    @Test
    void hidesAllFourLibrarySubportFamiliesOnlyWhenAsked() {
        List<PortSearchHit> hits = List.of(
                hit("py310-requests", "", "python"),
                hit("p5.32-foo", "", "perl"),
                hit("rb32-bar", "", "ruby"),
                hit("perl5.32-baz", "", "perl"),
                hit("zlib", "", "archivers"));

        assertEquals(5, PortSearchRanker.filterLibrary(hits, false).size());
        assertEquals(List.of("zlib"),
                PortSearchRanker.filterLibrary(hits, true).stream()
                        .map(PortSearchHit::name).toList());
        assertEquals(4, PortSearchRanker.hiddenLibraryCount(hits));
        assertFalse(hits.get(4).librarySubport());
        assertTrue(hits.get(0).librarySubport());
    }

    @Test
    void extractsDistinctSortedCategoriesAndMatchesWithoutCase() {
        List<PortSearchHit> hits = List.of(
                hit("a", "", "net", "security"),
                hit("b", "", "Security", "archivers"));

        assertEquals(List.of("archivers", "net", "security"),
                PortSearchRanker.categories(hits));
        assertTrue(PortSearchRanker.inCategory(hits.get(0), "NET"));
        assertFalse(PortSearchRanker.inCategory(hits.get(0), "graphics"));
    }

    @Test
    void emptyInputsYieldNothing() {
        assertTrue(PortSearchRanker.rank(List.of(), "lib", 10).isEmpty());
        assertTrue(PortSearchRanker.rank(null, "lib", 10).isEmpty());
        assertTrue(PortSearchRanker.categories(null).isEmpty());
        assertEquals(0, PortSearchRanker.hiddenLibraryCount(null));
    }
}
