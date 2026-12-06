package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstalledPortsParserTest {

    @Test
    void parsesActiveAndInactiveEntries() {
        List<PortEntry> ports = InstalledPortsParser.parse(List.of(
                "  aom @3.15.1_0",
                "  aom @3.15.3_0 (active)",
                "  bash @5.3.20_0 (active)"));

        assertEquals(3, ports.size());
        assertEquals(new PortEntry("aom", "3.15.1_0", false), ports.get(0));
        assertEquals(new PortEntry("aom", "3.15.3_0", true), ports.get(1));
        assertEquals(new PortEntry("bash", "5.3.20_0", true), ports.get(2));
    }

    @Test
    void keepsVariantSuffixInVersion() {
        List<PortEntry> ports = InstalledPortsParser.parse(List.of(
                "  python314 @3.14.0_1+universal (active)"));

        assertEquals(List.of(new PortEntry("python314", "3.14.0_1+universal", true)), ports);
    }

    @Test
    void skipsBlankAndMalformedLines() {
        List<PortEntry> ports = InstalledPortsParser.parse(List.of(
                "",
                "   ",
                "not a port line",
                "  broken @",
                "  zlib @1.3.1_0 (active)"));

        assertEquals(List.of(new PortEntry("zlib", "1.3.1_0", true)), ports);
    }

    @Test
    void emptyInputYieldsEmptyList() {
        assertTrue(InstalledPortsParser.parse(List.of()).isEmpty());
        assertTrue(InstalledPortsParser.parse(null).isEmpty());
    }
}
