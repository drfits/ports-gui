package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BulkPortInfoParserTest {

    /** One real-shaped line: 18 tab-separated fields from the bulk info command. */
    private static String line() {
        return String.join("\t",
                "qt6-qtbase", "6.12.1", "0",
                "aqua", "macosx >= 23", "https://www.qt.io",
                "{LGPL-3 GPL-3 OpenSSLException}",
                "mcalhoun@macports.org MarcusCalhoun-Lopez,reneeotten@macports.org reneeotten",
                "Tools and Module(s) for Qt Tool Kit 6",
                "Tools and Module(s) for Qt Tool Kit 6: Qt Core, Qt GUI",
                "debug,examples,openssl",
                "", "xz", "", "cmake,ninja,pkgconfig", "brotli,dbus,zlib", "", "");
    }

    @Test
    void parsesEveryColumnAndFoldsDependencyRoles() {
        PortMetadata port = BulkPortInfoParser.parse(line()).orElseThrow();

        assertEquals("qt6-qtbase", port.name());
        assertEquals("6.12.1", port.version());
        assertEquals("0", port.revision());
        assertEquals(List.of("aqua"), port.categories());
        assertEquals(List.of("macosx >= 23"), port.platforms());
        assertEquals("https://www.qt.io", port.homepage());
        assertEquals("LGPL-3 GPL-3 OpenSSLException", port.license());
        assertEquals(List.of("mcalhoun@macports.org MarcusCalhoun-Lopez",
                "reneeotten@macports.org reneeotten"), port.maintainers());
        assertEquals(List.of("debug", "examples", "openssl"), port.variants());
        assertEquals(List.of("xz", "cmake", "ninja", "pkgconfig"), port.buildDependencies());
        assertEquals(List.of("brotli", "dbus", "zlib"), port.runtimeDependencies());
    }

    @Test
    void warningsAndShortLinesAreSkipped() {
        assertTrue(BulkPortInfoParser.parse("Warning: port index is stale").isEmpty());
        assertTrue(BulkPortInfoParser.parse("\t\t\t").isEmpty());
        assertTrue(BulkPortInfoParser.parse("").isEmpty());
        assertTrue(BulkPortInfoParser.parse(null).isEmpty());
    }

    @Test
    void aMissingTrailingFieldStillParsesTheKnownOnes() {
        String line = String.join("\t", "zlib", "1.3.1", "0", "devel", "darwin",
                "https://zlib.net", "Zlib", "nobody", "zlib is a compression library", "",
                "universal", "", "", "", "", "", "") + "\t\t";

        Optional<PortMetadata> port = BulkPortInfoParser.parse(line);

        assertTrue(port.isPresent());
        assertEquals(List.of("universal"), port.get().variants());
        assertTrue(port.get().buildDependencies().isEmpty());
    }

    @Test
    void longTextIsBounded() {
        String longText = "x".repeat(PortMetadata.MAX_LONG_DESCRIPTION * 2);
        String line = String.join("\t", "big", "1", "0", "", "", "", "", "", "",
                longText, "", "", "", "", "", "", "", "");

        PortMetadata port = BulkPortInfoParser.parse(line).orElseThrow();

        assertEquals(PortMetadata.MAX_LONG_DESCRIPTION, port.longDescription().length());
        assertTrue(port.description().length() <= PortMetadata.MAX_DESCRIPTION);
    }
}
