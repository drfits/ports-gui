package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaseOutdatedDetectorTest {

    @Test
    void matchesBothMacPortsBaseMarkersCaseInsensitively() {
        assertTrue(new BaseOutdatedDetector().accept("Error: MacPorts base is outdated"));
        assertTrue(new BaseOutdatedDetector()
                .accept("Please run 'port selfupdate' to update the port tree"));
    }

    @Test
    void latchesAfterTheFirstMatch() {
        BaseOutdatedDetector detector = new BaseOutdatedDetector();

        assertTrue(detector.accept("MacPorts base is outdated"));
        assertFalse(detector.accept("MacPorts base is outdated"));
        assertTrue(detector.found());
    }

    @Test
    void ignoresUnrelatedAndOversizedLines() {
        BaseOutdatedDetector detector = new BaseOutdatedDetector();

        assertFalse(detector.accept("--->  Updating database of binaries"));
        assertFalse(detector.accept(null));
        assertFalse(detector.accept("x".repeat(BaseOutdatedDetector.MAX_LINE + 1)
                + " MacPorts base is outdated"));
        assertFalse(detector.found());
    }
}
