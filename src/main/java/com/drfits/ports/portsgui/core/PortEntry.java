package com.drfits.ports.portsgui.core;

/**
 * One installed MacPorts entry: a port name, its full version string
 * ({@code 1.2.3_0+universal}) and whether that variant is currently active.
 *
 * <p>MacPorts can install several versions of the same port at once; exactly one of them is
 * <em>active</em>, meaning its files are linked into the MacPorts prefix and used by the system.
 * The other versions stay installed but <em>inactive</em> until {@code port activate} selects them.
 */
public record PortEntry(String name, String version, boolean active) {

    public PortEntry {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("version must not be blank");
        }
    }

    /** Version without build variants, for example {@code 3.14.0_1}. */
    public String baseVersion() {
        int plus = version.indexOf('+');
        return plus < 0 ? version : version.substring(0, plus);
    }

    /** Build variants with the leading {@code +}, for example {@code +nonfree+gpl3}; empty if none. */
    public String variants() {
        int plus = version.indexOf('+');
        return plus < 0 ? "" : version.substring(plus);
    }
}
