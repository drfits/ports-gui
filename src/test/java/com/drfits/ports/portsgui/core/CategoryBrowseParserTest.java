package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryBrowseParserTest {

    @Test
    void distinctNamesGiveTheExactTotalAcrossRepeatedRows() {
        List<String> lines = List.of(
                "git\t2.47\tdevel\tVersion control",
                "git\t2.47\tdevel\tVersion control",
                "python313\t3.13\tlang\tInterpreter",
                "Warning: some index warning",
                "not a port row",
                "");

        CategoryBrowse browse = CategoryBrowseParser.parse(lines);

        assertEquals(2, browse.total());
        assertEquals(2, browse.hits().size());
        assertEquals(List.of("git", "python313"),
                browse.hits().stream().map(PortSearchHit::name).toList());
        assertTrue(browse.names().containsAll(List.of("git", "python313")));
        assertEquals("Version control", browse.hits().get(0).description());
    }

    @Test
    void hitsAreCappedButNamesAndTotalAreNot() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < PortSearchParser.MAX_RESULTS + 25; i++) {
            lines.add("port" + i + "\t1.0\tdevel\tRow " + i);
        }

        CategoryBrowse browse = CategoryBrowseParser.parse(lines);

        assertEquals(PortSearchParser.MAX_RESULTS, browse.hits().size());
        assertEquals(PortSearchParser.MAX_RESULTS + 25, browse.total());
        assertEquals(PortSearchParser.MAX_RESULTS + 25, browse.names().size());
        assertEquals("port0", browse.hits().get(0).name());
    }

    @Test
    void emptyOrUnreadableOutputNeverFakesAZeroPortDatabase() {
        assertEquals(CategoryBrowse.empty(), CategoryBrowseParser.parse(null));
        assertEquals(CategoryBrowse.empty(), CategoryBrowseParser.parse(List.of()));
        assertEquals(0, CategoryBrowseParser.parse(List.of("warning: no index", "\t\t")).total());
    }
}
