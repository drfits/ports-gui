package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortVariantsParserTest {

    @Test
    void parsesMarkersDescriptionsAndContinuations() {
        List<PortVariant> variants = PortVariantsParser.parse(List.of(
                "   darwinssl: Enable https support using Apple built-in TLS library",
                "[+]gpl2: Enable GPL code, license will be GPL-2+",
                "     * requires gpl2",
                "[-]jack: JACK audio",
                "Variants:",
                "support: optional helper"));

        assertEquals(List.of(
                new PortVariant("darwinssl",
                        "Enable https support using Apple built-in TLS library", false),
                new PortVariant("gpl2", "Enable GPL code, license will be GPL-2+", true),
                new PortVariant("jack", "JACK audio", false),
                new PortVariant("support", "optional helper", false)), variants);
    }

    @Test
    void deduplicatesByKeepingTheFirstOccurrence() {
        List<PortVariant> variants = PortVariantsParser.parse(List.of(
                "gpl2: first",
                "[+]gpl2: second"));

        assertEquals(List.of(new PortVariant("gpl2", "first", false)), variants);
    }

    @Test
    void skipsHeadersContinuationsAndMalformedLines() {
        List<PortVariant> variants = PortVariantsParser.parse(List.of(
                "Variants:",
                "     * continuation",
                "no marker line without colon",
                "   ",
                "x11: X11 backend"));

        assertEquals(List.of(new PortVariant("x11", "X11 backend", false)), variants);
    }

    @Test
    void emptyInputYieldsEmptyList() {
        assertTrue(PortVariantsParser.parse(List.of()).isEmpty());
        assertTrue(PortVariantsParser.parse(null).isEmpty());
    }

    @Test
    void extractsInstalledVariantsInOrder() {
        Set<String> variants = PortVariantsParser.parseInstalledVariants("+gpl2+vmaf");

        assertEquals(List.of("gpl2", "vmaf"), List.copyOf(variants));
    }

    @Test
    void installedVariantsIgnoreDisabledAndBlankSuffixes() {
        assertTrue(PortVariantsParser.parseInstalledVariants(null).isEmpty());
        assertTrue(PortVariantsParser.parseInstalledVariants("  ").isEmpty());
        assertTrue(PortVariantsParser.parseInstalledVariants("1.3.1_0").isEmpty());
        assertEquals(List.of("universal"),
                List.copyOf(PortVariantsParser.parseInstalledVariants("-jack+universal")));
    }
}
