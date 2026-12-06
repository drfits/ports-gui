package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacPortsSourcesTest {

    @Test
    void commentsBlanksAndInlineHashesAreIgnored() {
        MacPortsSources sources = MacPortsSources.parse(List.of(
                "# MacPorts sources",
                "",
                "rsync://rsync.macports.org/macports/release/tarballs/ports.tar [default]",
                "  # indented comment",
                "file:///Users/me/myports  # local overlay",
                "https://example.test/ports.tar"));

        assertTrue(sources.readable());
        assertEquals(3, sources.entries().size());
        assertEquals("rsync://rsync.macports.org/macports/release/tarballs/ports.tar",
                sources.entries().get(0).url());
        assertEquals("default", sources.entries().get(0).options());
        assertEquals("file:///Users/me/myports", sources.entries().get(1).url());
        assertEquals("", sources.entries().get(1).options());
        assertEquals("https://example.test/ports.tar", sources.entries().get(2).url());
    }

    @Test
    void displayAddsOptionsOnlyWhenPresent() {
        assertEquals("rsync://x/ports.tar [default]",
                new MacPortsSources.Entry("rsync://x/ports.tar", "default").display());
        assertEquals("rsync://x/ports.tar",
                new MacPortsSources.Entry("rsync://x/ports.tar", "").display());
    }

    @Test
    void entriesAreCappedAndUnreadableIsExplicit() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < MacPortsSources.MAX_ENTRIES + 10; i++) {
            lines.add("file:///ports/" + i);
        }
        MacPortsSources sources = MacPortsSources.parse(lines);
        assertEquals(MacPortsSources.MAX_ENTRIES, sources.entries().size());

        assertFalse(MacPortsSources.unreadable().readable());
        assertTrue(MacPortsSources.unreadable().entries().isEmpty());
        assertTrue(MacPortsSources.parse(null).readable());
    }
}
