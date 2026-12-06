package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.config.Theme;
import org.junit.jupiter.api.Test;
import org.kordamp.ikonli.feather.Feather;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Header identity data (#53): version text and the theme toggle mapping, no toolkit. */
class HeaderIdentityTest {

    @Test
    void versionTextPrefixesAndTrimsBuildMetadata() {
        assertEquals("v0.2.0", HeaderIdentity.versionText(" 0.2.0 "));
        assertEquals("vdev", HeaderIdentity.versionText("dev"));
    }

    @Test
    void blankVersionNeverRendersAnEmptyPill() {
        assertEquals("", HeaderIdentity.versionText(null));
        assertEquals("", HeaderIdentity.versionText("  "));
    }

    @Test
    void toggleShowsTheTargetAppearanceAndLocalizedKey() {
        assertEquals(Feather.SUN, HeaderIdentity.themeIcon(Theme.DARK));
        assertEquals(Feather.MOON, HeaderIdentity.themeIcon(Theme.LIGHT));
        assertEquals("shell.themeLight", HeaderIdentity.themeTooltipKey(Theme.DARK));
        assertEquals("shell.themeDark", HeaderIdentity.themeTooltipKey(Theme.LIGHT));
    }
}
