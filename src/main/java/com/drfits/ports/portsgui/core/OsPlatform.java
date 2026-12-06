package com.drfits.ports.portsgui.core;

import java.util.Locale;

/** Host platform; the single place where OS-name strings are interpreted. */
public enum OsPlatform {

    MAC,
    LINUX,
    WINDOWS;

    public static OsPlatform detect() {
        return fromOsName(System.getProperty("os.name", ""));
    }

    public static OsPlatform fromOsName(String osName) {
        String normalized = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("mac") || normalized.contains("darwin")) {
            return MAC;
        }
        if (normalized.startsWith("windows")) {
            return WINDOWS;
        }
        return LINUX;
    }

    /** Executable suffix used by tool lookup. */
    public String exeSuffix() {
        return this == WINDOWS ? ".exe" : "";
    }
}
