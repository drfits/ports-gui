package com.drfits.ports.portsgui.core;

/**
 * One installed build as the confirmation card states it: the port name and the version without
 * any variant suffix already carried by the CLI. Shared by the install and uninstall confirmations
 * so both name the same build the same way. No JavaFX types.
 */
public final class BuildLine {

    private BuildLine() {
    }

    /** {@code name @baseVersion}, or the bare name when no version is known. */
    public static String of(String name, String version) {
        String safeName = name == null ? "" : name.strip();
        String base = baseVersion(version == null ? "" : version.strip());
        return base.isEmpty() ? safeName : safeName + " @" + base;
    }

    /** Version without any {@code +variant}/{@code -variant} suffix already carried by the CLI. */
    public static String baseVersion(String version) {
        String safe = version == null ? "" : version;
        int plus = safe.indexOf('+');
        if (plus >= 0) {
            return safe.substring(0, plus);
        }
        // A variant suffix follows the numeric revision part, so a dash before it stays in the
        // version (for example 1.2.3-rc1).
        int revision = safe.lastIndexOf('_');
        if (revision >= 0 && revision + 1 < safe.length()
                && Character.isDigit(safe.charAt(revision + 1))) {
            int dash = safe.indexOf('-', revision + 1);
            if (dash > revision + 1) {
                return safe.substring(0, dash);
            }
        }
        return safe;
    }
}
