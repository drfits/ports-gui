package com.drfits.ports.portsgui.ui.tray;

/**
 * State shown by the menu-bar icon. Cosmetic only: the text is the authoritative
 * channel, the icon never encodes state alone.
 */
public enum TrayStatus {
    CHECKING,
    DOWNLOADING,
    UPDATES_AVAILABLE,
    UP_TO_DATE,
    UNKNOWN,
    UNAVAILABLE
}
