package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortInfoParserTest {

    @Test
    void readsPositionalHomepageAndDescription() {
        PortInfo info = PortInfoParser.parse(List.of(
                "https://www.zlib.net/",
                "zlib lossless data-compression library"));

        assertEquals("https://www.zlib.net/", info.homepage());
        assertEquals("zlib lossless data-compression library", info.description());
    }

    @Test
    void joinsExtraDescriptionLinesAndSkipsWarnings() {
        PortInfo info = PortInfoParser.parse(List.of(
                "Warning: something harmless",
                "",
                "first line",
                "   ",
                "http://example.org",
                "second line"));

        assertEquals("http://example.org", info.homepage());
        assertEquals("first line second line", info.description());
    }

    @Test
    void missingOrEmptyInputYieldsEmptyFields() {
        assertEquals(new PortInfo("", ""), PortInfoParser.parse(List.of()));
        assertEquals(new PortInfo("", ""), PortInfoParser.parse(null));
        assertEquals(new PortInfo("", ""), PortInfoParser.parse(List.of("", "   ")));
    }

    @Test
    void descriptionOnlyInputStillParses() {
        PortInfo info = PortInfoParser.parse(List.of("Error: no homepage", "just a summary"));

        assertEquals("", info.homepage());
        assertEquals("just a summary", info.description());
    }

    @Test
    void readsTheFirstUsableLicenseLine() {
        assertEquals("Curl", PortInfoParser.parseLicense(List.of(
                "Warning: something harmless", "", " Curl ")));
        assertEquals("", PortInfoParser.parseLicense(List.of("", "   ")));
        assertEquals("", PortInfoParser.parseLicense(null));
    }

    @Test
    void twoArgumentInfoDefaultsToAnEmptyLicense() {
        PortInfo info = new PortInfo("https://x", "summary");

        assertEquals(new PortInfo("https://x", "summary", ""), info);
        assertEquals("zlib", new PortInfo("", "", " zlib ").license());
    }

    @Test
    void maintainersAreSplitDeduplicatedAndCapped() {
        assertEquals(List.of("ryandesign", "openmaintainer"),
                PortInfoParser.parseMaintainers(List.of(
                        "Warning: index stale", "ryandesign, openmaintainer, ryandesign")));
        assertEquals(List.of(), PortInfoParser.parseMaintainers(List.of("Warning: x")));
        assertEquals(List.of(), PortInfoParser.parseMaintainers(null));

        String[] many = new String[PortInfo.MAX_MAINTAINERS + 4];
        for (int i = 0; i < many.length; i++) {
            many[i] = "m" + i;
        }
        assertEquals(PortInfo.MAX_MAINTAINERS,
                PortInfoParser.parseMaintainers(List.of(String.join(",", many))).size());
    }

    @Test
    void maintainersAndLicenseSurviveNormalization() {
        PortInfo info = new PortInfo(" https://x ", " summary ", " BSD ", List.of(" a ", "b", "a"));

        assertEquals("BSD", info.license());
        assertEquals(List.of("a", "b"), info.maintainers());
        assertEquals(List.of(), new PortInfo("", "").maintainers());
    }

    @Test
    void longDescriptionKeepsParagraphsAndSkipsWarnings() {
        String parsed = PortInfoParser.parseLongDescription(List.of(
                "Warning: index is stale",
                "First paragraph.",
                "",
                "Second paragraph spans",
                "two lines."));

        assertEquals("First paragraph.\n\nSecond paragraph spans\ntwo lines.", parsed);
        assertEquals("", PortInfoParser.parseLongDescription(null));
        assertEquals("", PortInfoParser.parseLongDescription(List.of()));
        assertEquals("", PortInfoParser.parseLongDescription(List.of("", "   ")));
        assertEquals("", PortInfoParser.parseLongDescription(List.of("Error: Port nope not found")));
    }

    @Test
    void longDescriptionNormalizesWhitespaceAndCollapsesBlankRuns() {
        PortInfo info = new PortInfo("", "short summary", "", List.of(),
                "  First\tline.  \r\n\r\n\r\n Second   paragraph  ");

        assertEquals("First line.\n\nSecond paragraph", info.longDescription());
        assertEquals("First line.\n\nSecond paragraph", info.displayDescription());
    }

    @Test
    void displayDescriptionFallsBackToTheShortSummary() {
        PortInfo summaryOnly = new PortInfo("", "short summary", "BSD", List.of(), "   ");

        assertEquals("", summaryOnly.longDescription());
        assertEquals("short summary", summaryOnly.displayDescription());
        assertEquals("", new PortInfo("", "").displayDescription());
    }

    @Test
    void longDescriptionIsCappedOnAWordBoundary() {
        String raw = "alpha ".repeat(PortInfo.MAX_LONG_DESCRIPTION / 6 + 100);
        String capped = new PortInfo("", "short", "", List.of(), raw).longDescription();

        assertTrue(capped.length() <= PortInfo.MAX_LONG_DESCRIPTION + 1);
        assertTrue(capped.endsWith("\u2026"));
        String withoutEllipsis = capped.substring(0, capped.length() - 1);
        assertTrue(withoutEllipsis.endsWith("alpha"), "cut must not split a word");
        assertFalse(withoutEllipsis.contains("\u2026"));

        String exactlyAtCap = "a".repeat(PortInfo.MAX_LONG_DESCRIPTION);
        assertEquals(exactlyAtCap,
                new PortInfo("", "", "", List.of(), exactlyAtCap).longDescription());
    }
}
