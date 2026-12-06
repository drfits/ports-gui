package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortSearchParserTest {

    @Test
    void parsesNameVersionCategoriesAndDescription() {
        List<PortSearchHit> hits = PortSearchParser.parseHits(List.of(
                "cl-salza2\t2.1\tlisp devel\tZLIB compression in Common Lisp",
                "zlib\t1.3.1\tarchivers\tzlib lossless data-compression library"), 10);

        assertEquals(2, hits.size());
        assertEquals("cl-salza2", hits.get(0).name());
        assertEquals("2.1", hits.get(0).version());
        assertEquals(List.of("lisp", "devel"), hits.get(0).categories());
        assertEquals("ZLIB compression in Common Lisp", hits.get(0).description());
        assertEquals("zlib lossless data-compression library", hits.get(1).description());
    }

    @Test
    void toleratesShortRowsAndJoinsExtraDescriptionColumns() {
        List<PortSearchHit> hits = PortSearchParser.parseHits(List.of(
                "zlib",
                "libpng\t1.6.43",
                "curl\t8.0\tnet\tTransfer\tURLs"), 10);

        assertEquals(3, hits.size());
        assertEquals("", hits.get(0).version());
        assertEquals(List.of(), hits.get(0).categories());
        assertEquals(List.of("net"), hits.get(2).categories());
        assertEquals("Transfer URLs", hits.get(2).description());
    }

    @Test
    void dropsWarningsBlankLinesAndSentences() {
        List<PortSearchHit> hits = PortSearchParser.parseHits(List.of(
                "Warning: port search may be slow",
                "",
                "   ",
                "Error: something failed",
                "zlib \t 1.0 \tarchivers\t   ",
                "  libpng\t1.6\tgraphics\tPNG"), 10);

        assertEquals(2, hits.size());
        assertEquals("zlib", hits.get(0).name());
        assertEquals("", hits.get(0).description());
        assertEquals("libpng", hits.get(1).name());
    }

    @Test
    void removesDuplicatesInMacPortsOrder() {
        List<PortSearchHit> hits = PortSearchParser.parseHits(List.of(
                "zlib\t1\tarchivers\tdesc", "zlib\t9\tother\tduplicate"), 10);

        assertEquals(List.of("zlib"), hits.stream().map(PortSearchHit::name).toList());
        assertEquals("1", hits.get(0).version());
    }

    @Test
    void capsAtTheRequestedLimitAndTheHardMaximum() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < PortSearchParser.MAX_PARSED + 25; i++) {
            many.add("port" + i + "\t1\tcat\tdesc");
        }

        assertEquals(5, PortSearchParser.parseHits(many, 5).size());
        assertEquals(PortSearchParser.MAX_PARSED,
                PortSearchParser.parseHits(many, PortSearchParser.MAX_PARSED + 100).size());
    }

    @Test
    void emptyInputAndNonPositiveLimitYieldNothing() {
        assertTrue(PortSearchParser.parseHits(null, 10).isEmpty());
        assertTrue(PortSearchParser.parseHits(List.of(), 10).isEmpty());
        assertTrue(PortSearchParser.parseHits(List.of("zlib\t1\tcat\tdesc"), 0).isEmpty());
    }
}
