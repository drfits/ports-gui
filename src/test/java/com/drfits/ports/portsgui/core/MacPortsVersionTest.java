package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacPortsVersionTest {

    @Test
    void parsesVersionLine() {
        assertEquals(Optional.of("2.12.7"), MacPortsVersion.parse("Version: 2.12.7\n"));
    }

    @Test
    void parsesBareVersionFromQuietMode() {
        assertEquals(Optional.of("2.12.7"), MacPortsVersion.parse("2.12.7\n"));
    }

    @Test
    void skipsLeadingWarnings() {
        assertEquals(Optional.of("2.12.7"), MacPortsVersion.parse(List.of(
                "Warning: something",
                "Version: 2.12.7")));
    }

    @Test
    void rejectsMissingOrMalformedVersion() {
        assertTrue(MacPortsVersion.parse("").isEmpty());
        assertTrue(MacPortsVersion.parse("Version:").isEmpty());
        assertTrue(MacPortsVersion.parse("Version: 2 12").isEmpty());
        assertTrue(MacPortsVersion.parse("Warning: port database is locked").isEmpty());
        assertTrue(MacPortsVersion.parse((String) null).isEmpty());
    }
}
