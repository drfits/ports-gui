package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OutdatedPortsParserTest {

    @Test
    void parsesPaddedRows() {
        List<OutdatedPort> ports = OutdatedPortsParser.parse(List.of(
                "expat                          2.10.0_0 < 2.11.0_0       ",
                "py314-meson                    1.12.1_0 < 1.12.1_1"));

        assertEquals(List.of(
                new OutdatedPort("expat", "2.10.0_0", "2.11.0_0"),
                new OutdatedPort("py314-meson", "1.12.1_0", "1.12.1_1")), ports);
        assertEquals("expat@2.10.0_0", ports.get(0).key());
    }

    @Test
    void skipsLinesWithoutComparison() {
        List<OutdatedPort> ports = OutdatedPortsParser.parse(List.of(
                "",
                "   ",
                "Warning: something happened",
                "zlib < 1.3.2_0",
                "zlib 1.3.1_0 < "
        ));

        assertTrue(ports.isEmpty());
    }

    @Test
    void emptyInputYieldsEmptyList() {
        assertTrue(OutdatedPortsParser.parse(List.of()).isEmpty());
        assertTrue(OutdatedPortsParser.parse(null).isEmpty());
    }
}
