package com.drfits.ports.portsgui.ui.nav;

import com.drfits.ports.portsgui.ui.badges.Badge;
import com.drfits.ports.portsgui.ui.badges.ShortcutChip;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.feather.Feather;

/**
 * Static sidebar metadata (#54): destination id, localized key pair, shortcut chip and the optional
 * live counter tone. Pure data, no toolkit: the JUnit metadata test reads it without starting
 * JavaFX.
 */
public enum NavDestination {

    INSTALLED("portsButton", "nav.installed", "shell.portsAccessible", null, Feather.BOX,
            null),
    SEARCH("searchButton", "nav.search", "shell.searchAccessible", ShortcutChip.CMD_2,
            Feather.SEARCH, null),
    GUARD("guardButton", "nav.guard", "shell.guardAccessible", ShortcutChip.CMD_3,
            Feather.SHIELD, Badge.Tone.WARNING),
    SETTINGS("settingsButton", "nav.settings", "shell.settingsAccessible",
            ShortcutChip.CMD_COMMA, Feather.SETTINGS, null);

    private final String id;
    private final String titleKey;
    private final String accessibleKey;
    private final String chip;
    private final Ikon icon;
    private final Badge.Tone countTone;

    NavDestination(String id, String titleKey, String accessibleKey, String chip, Ikon icon,
                   Badge.Tone countTone) {
        this.id = id;
        this.titleKey = titleKey;
        this.accessibleKey = accessibleKey;
        this.chip = chip;
        this.icon = icon;
        this.countTone = countTone;
    }

    /** FXML id of the nav button; tests and the shell look nodes up by it. */
    public String id() {
        return id;
    }

    /** Localized title key in {@code locales/messages.tsv}. */
    public String titleKey() {
        return titleKey;
    }

    /** Localized tooltip and accessible-text key. */
    public String accessibleKey() {
        return accessibleKey;
    }

    /** Shortcut chip text, or {@code null} when the item shows a counter only (prototype). */
    public String chip() {
        return chip;
    }

    public Ikon icon() {
        return icon;
    }

    /** Counter tone, or {@code null} when the item has no live counter. */
    public Badge.Tone countTone() {
        return countTone;
    }
}
