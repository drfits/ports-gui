package com.drfits.ports.portsgui.core;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Read-only view of MacPorts' software archive folder for one port. Used by the context menu's
 * reveal action and its build-specifier copy text; no file is opened, moved or deleted.
 */
public final class SoftwareFolders {

    private static final Path ROOT = Path.of("/opt/local/var/macports/software");

    private SoftwareFolders() {
    }

    /**
     * {@code /opt/local/var/macports/software/<name>}, or empty when the name is not one safe
     * path segment. A rejected name can never escape the software root.
     */
    public static Optional<Path> folderFor(String name) {
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\")
                || name.equals(".") || name.equals("..")) {
            return Optional.empty();
        }
        return Optional.of(ROOT.resolve(name.strip()));
    }

    /** Clipboard text for one build: {@code name @version} with one space before the at-sign. */
    public static String specifier(String name, String version) {
        return (name == null ? "" : name.strip()) + " @" + (version == null ? "" : version.strip());
    }
}
