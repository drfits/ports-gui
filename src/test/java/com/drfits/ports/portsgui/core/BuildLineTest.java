package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BuildLineTest {

    @Test
    void baseVersionIgnoresAnInstalledVariantSuffixOrARevisionDash() {
        assertEquals("5.3.0_1", BuildLine.baseVersion("5.3.0_1+webui"));
        assertEquals("1.2_0", BuildLine.baseVersion("1.2_0-gui"));
        assertEquals("1.2.3-rc1", BuildLine.baseVersion("1.2.3-rc1"),
                "a dash in the version part is not a variant suffix");
    }

    @Test
    void ofNamesThePortAndItsBaseVersionOnce() {
        assertEquals("ffmpeg @9.0.2_3", BuildLine.of(" ffmpeg ", "9.0.2_3+gpl2+nonfree"));
        assertEquals("ffmpeg @9.0.2_3", BuildLine.of("ffmpeg", "9.0.2_3"));
        assertEquals("ffmpeg", BuildLine.of("ffmpeg", ""));
        assertEquals("", BuildLine.of(null, null));
    }
}
