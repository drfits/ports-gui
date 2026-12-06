package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FetchLogParserTest {

    private final FetchLogParser parser = new FetchLogParser();

    @Test
    void collectsArchivePhaseNames() {
        parser.accept("--->  Fetching archive for zlib");
        parser.accept("--->  Fetching archive for aom");

        assertEquals(Set.of("zlib", "aom"), parser.names());
    }

    @Test
    void collectsDistfilesBothPluralAndSingular() {
        parser.accept("--->  Fetching distfiles for python314");
        parser.accept("--->  Fetching distfile for expat");

        assertEquals(Set.of("python314", "expat"), parser.names());
    }

    @Test
    void normalisesVersionAndVariantSuffixes() {
        parser.accept("--->  Fetching archive for zlib@1.3.1_0+universal");

        assertEquals(Set.of("zlib"), parser.names());
    }

    @Test
    void toleratesWhitespaceAndSurroundingPunctuation() {
        parser.accept("  --->   Fetching   archive   for   'zlib',  ");

        assertEquals(Set.of("zlib"), parser.names());
    }

    @Test
    void ignoresUnknownPhaseUrlErrorAndMalformedLines() {
        parser.accept("--->  Building zlib");
        parser.accept("--->  Fetching archive for");
        parser.accept("https://distfiles.macports.org/zlib/zlib-1.3.1.tar.gz");
        parser.accept("Error: fetch failed for zlib");
        parser.accept("--->  Fetching archive for a/b");
        parser.accept("");

        assertTrue(parser.names().isEmpty());
    }

    @Test
    void nullAndBlankInputIsIgnored() {
        parser.accept(null);
        parser.accept("   ");
        parser.accept("\t");

        assertTrue(parser.names().isEmpty());
    }

    @Test
    void duplicateNamesAppearOnce() {
        parser.accept("--->  Fetching archive for zlib");
        parser.accept("--->  Fetching distfiles for zlib");

        assertEquals(Set.of("zlib"), parser.names());
    }

    @Test
    void capsAtTwentyThousandUniqueNames() {
        for (int i = 0; i < FetchLogParser.MAX_NAMES + 1; i++) {
            parser.accept("--->  Fetching archive for port" + i);
        }

        assertEquals(FetchLogParser.MAX_NAMES, parser.names().size());
        assertFalse(parser.names().contains("port" + FetchLogParser.MAX_NAMES));
    }

    @Test
    void namesSnapshotIsImmutable() {
        parser.accept("--->  Fetching archive for zlib");
        Set<String> names = parser.names();

        assertThrows(UnsupportedOperationException.class, () -> names.add("aom"));
    }

    @Test
    void namesLongerThanTheLimitAreRejected() {
        parser.accept("--->  Fetching archive for " + "a".repeat(129));

        assertTrue(parser.names().isEmpty());
    }
}
