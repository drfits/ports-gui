package com.drfits.ports.portsgui.core;

/** One {@code port outdated} row: the installed version and the newer one available. */
public record OutdatedPort(String name, String installed, String latest) {

    /** Lookup key used to match an installed entry: {@code name@baseVersion}. */
    public String key() {
        return name + "@" + installed;
    }
}
