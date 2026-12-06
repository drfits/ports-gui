package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.config.Theme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SystemThemeTest {

    @Test
    void darkOutputMapsToDarkAndEverythingElseToLight() {
        assertEquals(Theme.DARK, SystemTheme.parse("Dark\n"));
        assertEquals(Theme.DARK, SystemTheme.parse("dark"));
        assertEquals(Theme.LIGHT, SystemTheme.parse("Light"));
        assertEquals(Theme.LIGHT, SystemTheme.parse(""));
        assertEquals(Theme.LIGHT, SystemTheme.parse(null));
    }
}
