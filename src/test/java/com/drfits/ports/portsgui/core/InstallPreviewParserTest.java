package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallPreviewParserTest {

    @Test
    void parsesTheSingleTabSeparatedInfoRow() {
        InstallPreviewParser.Fields fields = InstallPreviewParser.parseInfo(List.of(
                "Warning: index is stale",
                "1.4\tarchivers\tryandesign@macports.org ryandesign,openmaintainer"
                        + "\tdarwin,freebsd\thttps://www.zlib.net/\tzlib\tzlib library"));

        assertEquals("1.4", fields.version());
        assertEquals(List.of("archivers"), fields.categories());
        assertEquals(List.of("ryandesign@macports.org ryandesign", "openmaintainer"),
                fields.maintainers());
        assertEquals(List.of("darwin", "freebsd"), fields.platforms());
        assertEquals("https://www.zlib.net/", fields.homepage());
        assertEquals("zlib", fields.license());
        assertEquals("zlib library", fields.description());
        assertEquals("zlib", fields.info().license());
    }

    @Test
    void missingOrMalformedRowsStayEmpty() {
        assertEquals(InstallPreviewParser.Fields.empty(),
                InstallPreviewParser.parseInfo(null));
        assertEquals(InstallPreviewParser.Fields.empty(),
                InstallPreviewParser.parseInfo(List.of("", "Error: no such port")));
        InstallPreviewParser.Fields shortRow = InstallPreviewParser.parseInfo(List.of("1.0\tdevel"));
        assertEquals("1.0", shortRow.version());
        assertEquals(List.of("devel"), shortRow.categories());
        assertEquals("", shortRow.homepage());
    }

    @Test
    void contentsSizesAreSummedAndMalformedLinesIgnored() {
        String size = InstallPreviewParser.parseContentsSize(List.of(
                "1024 /opt/local/bin/tool",
                "garbage line",
                "2048 /opt/local/lib/libx.dylib"));

        assertEquals("3.0 KB", size);
    }

    @Test
    void emptyContentsOutputHasNoSize() {
        assertEquals("", InstallPreviewParser.parseContentsSize(null));
        assertEquals("", InstallPreviewParser.parseContentsSize(List.of()));
        assertEquals("", InstallPreviewParser.parseContentsSize(List.of("Warning: no files")));
    }

    @Test
    void listsAndMaintainersAreBoundedAndDeduplicated() {
        String raw = "a@x a,b@x b,a@x a";
        InstallPreviewParser.Fields fields = InstallPreviewParser.parseInfo(List.of(
                "1\tc1,c2\t" + raw + "\tdarwin\th\tMIT\td"));

        assertEquals(2, fields.maintainers().size());
        assertTrue(fields.maintainers().contains("a@x a"));
        assertTrue(fields.maintainers().contains("b@x b"));
        assertEquals(List.of("c1", "c2"), fields.categories());
    }
}
