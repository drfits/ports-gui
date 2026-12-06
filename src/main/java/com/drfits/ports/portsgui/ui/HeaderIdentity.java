package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.config.Theme;
import org.kordamp.ikonli.feather.Feather;

/**
 * Data for the header identity block (#53): glyph resource, version text and the theme toggle
 * mapping. Kept free of JavaFX state so the shell controller only wires nodes and the labels,
 * icons and tooltip keys stay unit-testable without a toolkit.
 */
final class HeaderIdentity {

    /** Existing raster asset; no 18/36 px file exists, so the 256 px image is scaled down. */
    static final String GLYPH_RESOURCE =
            "/com/drfits/ports/portsgui/icons/app-icon-256.png";
    static final int GLYPH_SIZE = 18;
    static final int GLYPH_SOURCE = 36;

    private static final String VERSION_PREFIX = "v";

    private HeaderIdentity() {
    }

    /** {@code v0.2.0} for a build version, empty when metadata is absent. */
    static String versionText(String version) {
        return version == null || version.isBlank() ? "" : VERSION_PREFIX + version.strip();
    }

    /** Sun while the active theme is dark, moon otherwise; the icon shows the target appearance. */
    static Feather themeIcon(Theme theme) {
        return theme == Theme.DARK ? Feather.SUN : Feather.MOON;
    }

    /** Tooltip and accessible key for the toggle's current action. */
    static String themeTooltipKey(Theme theme) {
        return theme == Theme.DARK ? "shell.themeLight" : "shell.themeDark";
    }
}
