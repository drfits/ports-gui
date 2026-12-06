package com.drfits.ports.portsgui.core;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * MacPorts directory layout derived from the resolved {@code port} executable.
 *
 * <p>Shape only: this record never touches the filesystem. A {@code …/bin/port} path outside a
 * real MacPorts tree is rejected later by {@code MacPortsDiskUsage.resolveLayout}, which checks
 * that the MacPorts root exists. The prefix is never guessed as {@code /opt/local}.
 */
public record PrefixLayout(Path prefix, Path macPortsRoot, Path softwareDir, Path distfilesDir) {

    private static final String EXECUTABLE = "port";
    private static final String BIN = "bin";

    public PrefixLayout {
        prefix = requireNamed(prefix, "prefix");
        macPortsRoot = requireNamed(macPortsRoot, "macPortsRoot");
        softwareDir = requireNamed(softwareDir, "softwareDir");
        distfilesDir = requireNamed(distfilesDir, "distfilesDir");
    }

    /** Pure path arithmetic: {@code <prefix>/bin/port} → the four MacPorts directories. */
    public static Optional<PrefixLayout> fromExecutable(Path executable) {
        if (executable == null || !executable.isAbsolute()) {
            return Optional.empty();
        }
        Path fileName = executable.getFileName();
        if (fileName == null || !EXECUTABLE.equals(fileName.toString())) {
            return Optional.empty();
        }
        Path bin = executable.getParent();
        if (bin == null || bin.getFileName() == null
                || !BIN.equals(bin.getFileName().toString())) {
            return Optional.empty();
        }
        Path prefix = bin.getParent();
        if (prefix == null || prefix.getFileName() == null) {
            return Optional.empty();
        }
        Path root = prefix.resolve("var").resolve("macports");
        return Optional.of(new PrefixLayout(
                prefix, root, root.resolve("software"), root.resolve("distfiles")));
    }

    private static Path requireNamed(Path path, String name) {
        Objects.requireNonNull(path, name);
        Path fileName = path.getFileName();
        if (fileName == null || fileName.toString().isBlank()) {
            throw new IllegalArgumentException(name + " must name a directory");
        }
        return path;
    }
}
