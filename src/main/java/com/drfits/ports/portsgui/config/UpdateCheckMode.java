package com.drfits.ports.portsgui.config;

/**
 * Strategy used by an explicit update check: {@link #SYNC} refreshes only the PortIndex,
 * {@link #SELFUPDATE} also updates the MacPorts base. Persisted only; no command runs from here.
 *
 * <p>The command label and the description key let Settings (#72) render both radio cards from
 * one source of truth. Command names are literal MacPorts argv, never localized.</p>
 */
public enum UpdateCheckMode {
    SYNC("port sync", "settings.update.sync.description"),
    SELFUPDATE("port selfupdate", "settings.update.selfupdate.description");

    private final String command;
    private final String descriptionKey;

    UpdateCheckMode(String command, String descriptionKey) {
        this.command = command;
        this.descriptionKey = descriptionKey;
    }

    /** Literal command shown on the radio card; not localized. */
    public String command() {
        return command;
    }

    /** Message key for the card description in {@code locales/messages.tsv}. */
    public String descriptionKey() {
        return descriptionKey;
    }

    /** The recommended mode, marked with the {@code Default} badge. */
    public boolean isDefault() {
        return this == SYNC;
    }
}
