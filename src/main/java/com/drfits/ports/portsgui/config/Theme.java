package com.drfits.ports.portsgui.config;

/**
 * Persisted appearance preference. {@link #SYSTEM} follows the macOS appearance resolved once at
 * startup; unknown stored values fall back to {@link #LIGHT}.
 */
public enum Theme {
    SYSTEM,
    LIGHT,
    DARK
}
