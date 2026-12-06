package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * Resolves when an installed MacPorts build was installed from the modification time of its
 * binary archive under {@code <prefix>/var/macports/software/<name>/}. Read-only metadata only:
 * the registry database is never opened, no process runs and the directory listing is bounded.
 *
 * <p>Lookup order: archive named {@code <name>-<version><variants>} → archive with the base
 * version (variants ignored) → the port's software directory mtime. A missing, unreadable or
 * escaped directory yields an empty result, never a fabricated date.
 */
public final class InstallDateResolver {

    private static final int MAX_DIRECTORY_ENTRIES = 200;
    private static final String[] ARCHIVE_SUFFIXES = {".tbz2", ".txz", ".tgz"};

    /** How the installed build left its archive: a readable binary archive or none at all. */
    public enum Origin {
        /** A binary archive file exists for this build in the software folder. */
        ARCHIVE,
        /** The port's software folder exists but holds no archive for this build. */
        SOURCE
    }

    private final Path softwareDir;

    private InstallDateResolver(Path softwareDir) {
        this.softwareDir = softwareDir;
    }

    /** No software root (MacPorts not located, fake gateway or non-macOS): every date unknown. */
    public static InstallDateResolver unavailable() {
        return new InstallDateResolver(null);
    }

    public static InstallDateResolver of(Path softwareDir) {
        if (softwareDir == null) {
            return unavailable();
        }
        return new InstallDateResolver(softwareDir.toAbsolutePath().normalize());
    }

    public boolean available() {
        return softwareDir != null;
    }

    public Optional<Instant> installedAt(String portName, String version) {
        if (softwareDir == null || !validName(portName) || version == null || version.isBlank()) {
            return Optional.empty();
        }
        Path portDir = softwareDir.resolve(portName).normalize();
        if (!portDir.startsWith(softwareDir) || portDir.equals(softwareDir)) {
            return Optional.empty();
        }
        String full = version.strip();
        Optional<Instant> exact = newestArchiveMtime(portDir, portName + "-" + full);
        if (exact.isPresent()) {
            return exact;
        }
        String base = baseVersion(full);
        if (!base.equals(full)) {
            Optional<Instant> baseMatch = newestArchiveMtime(portDir, portName + "-" + base);
            if (baseMatch.isPresent()) {
                return baseMatch;
            }
        }
        return directoryMtime(portDir);
    }

    private static Optional<Instant> newestArchiveMtime(Path portDir, String prefix) {
        if (!Files.isDirectory(portDir)) {
            return Optional.empty();
        }
        Instant newest = null;
        int seen = 0;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(portDir)) {
            for (Path entry : entries) {
                if (++seen > MAX_DIRECTORY_ENTRIES) {
                    break;
                }
                Path fileName = entry.getFileName();
                String name = fileName == null ? "" : fileName.toString();
                if (!name.startsWith(prefix) || !isArchive(name)) {
                    continue;
                }
                Instant mtime = mtime(entry);
                if (mtime != null && (newest == null || mtime.isAfter(newest))) {
                    newest = mtime;
                }
            }
        } catch (IOException | SecurityException unreadable) {
            return Optional.empty();
        }
        return Optional.ofNullable(newest);
    }

    /**
     * Whether the build was left as a binary archive or only as an installed folder. Uses the same
     * archive naming rules as the date lookup; the registry is never touched.
     */
    public Optional<Origin> origin(String portName, String version) {
        if (softwareDir == null || !validName(portName) || version == null || version.isBlank()) {
            return Optional.empty();
        }
        Path portDir = softwareDir.resolve(portName).normalize();
        if (!portDir.startsWith(softwareDir) || portDir.equals(softwareDir)) {
            return Optional.empty();
        }
        String full = version.strip();
        if (hasArchive(portDir, portName + "-" + full)
                || hasArchive(portDir, portName + "-" + baseVersion(full))) {
            return Optional.of(Origin.ARCHIVE);
        }
        return Files.isDirectory(portDir) ? Optional.of(Origin.SOURCE) : Optional.empty();
    }

    private static boolean hasArchive(Path portDir, String prefix) {
        if (!Files.isDirectory(portDir)) {
            return false;
        }
        int seen = 0;
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(portDir)) {
            for (Path entry : entries) {
                if (++seen > MAX_DIRECTORY_ENTRIES) {
                    return false;
                }
                Path fileName = entry.getFileName();
                String name = fileName == null ? "" : fileName.toString();
                if (name.startsWith(prefix) && isArchive(name)) {
                    return true;
                }
            }
        } catch (IOException | SecurityException unreadable) {
            return false;
        }
        return false;
    }

    private static Optional<Instant> directoryMtime(Path portDir) {
        if (!Files.isDirectory(portDir)) {
            return Optional.empty();
        }
        return Optional.ofNullable(mtime(portDir));
    }

    private static Instant mtime(Path path) {
        try {
            return Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS).toInstant();
        } catch (IOException | SecurityException unreadable) {
            return null;
        }
    }

    private static boolean isArchive(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        for (String suffix : ARCHIVE_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    /** A port name is one path segment: separators and dot names would escape the software root. */
    private static boolean validName(String name) {
        return name != null && !name.isBlank() && !name.contains("/") && !name.contains("\\")
                && !name.equals(".") && !name.equals("..");
    }

    private static String baseVersion(String version) {
        int plus = version.indexOf('+');
        return plus < 0 ? version : version.substring(0, plus);
    }
}
