package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Read-only PortIndex freshness probe. Prefers the rsync {@code tarballs/ports/PortIndex}
 * candidates and otherwise walks the sources tree to a fixed depth. Nothing here opens the
 * registry, follows directory symlinks, spawns a process or needs root.
 */
public final class PortIndexScanner {

    static final int MAX_DEPTH = 5;
    static final int MAX_VISITED = 4096;
    private static final String FILE_NAME = "PortIndex";
    private static final Path PREFERRED_SUFFIX = Path.of("tarballs", "ports", FILE_NAME);
    private static final List<Path> RSYNC_CANDIDATES = List.of(
            Path.of("rsync.macports.org", "macports", "release", "tarballs", "ports", FILE_NAME),
            Path.of("rsync.macports.org", "release", "tarballs", "ports", FILE_NAME),
            Path.of("rsync.macports.org", "macports", "release", "tarballs", FILE_NAME),
            Path.of("rsync.macports.org", "release", "tarballs", FILE_NAME));

    private final Path sourcesRoot;

    public PortIndexScanner(Path sourcesRoot) {
        this.sourcesRoot = sourcesRoot;
    }

    /** Newest preferred mtime, else newest discovered {@code PortIndex}; empty when none is readable. */
    public Optional<Instant> newest() {
        return newestStamp().map(PortIndexStamp::modified);
    }

    /**
     * Same scan as {@link #newest()}, plus the kind of file that won: an rsync tarball candidate
     * or a file discovered by the bounded sources walk.
     */
    public Optional<PortIndexStamp> newestStamp() {
        if (sourcesRoot == null || !Files.isDirectory(sourcesRoot)) {
            return Optional.empty();
        }
        Path direct = directCandidate();
        if (direct != null) {
            return Optional.of(new PortIndexStamp(modified(direct), PortIndexStamp.Source.RSYNC_TARBALL));
        }
        return walk();
    }

    /** The winning index file itself, for the cache fingerprint digest. */
    public Optional<Path> newestFile() {
        if (sourcesRoot == null || !Files.isDirectory(sourcesRoot)) {
            return Optional.empty();
        }
        Path direct = directCandidate();
        if (direct != null) {
            return Optional.of(direct);
        }
        return walkFile();
    }

    private Path directCandidate() {
        Path best = null;
        for (Path relative : RSYNC_CANDIDATES) {
            best = newer(best, sourcesRoot.resolve(relative));
        }
        return best;
    }

    private Optional<PortIndexStamp> walk() {
        return walkFile().map(path -> new PortIndexStamp(modified(path),
                path.endsWith(PREFERRED_SUFFIX)
                        ? PortIndexStamp.Source.RSYNC_TARBALL
                        : PortIndexStamp.Source.SOURCES_TREE));
    }

    private Optional<Path> walkFile() {
        Path preferred = null;
        Path newest = null;
        try (Stream<Path> walk = Files.walk(sourcesRoot, MAX_DEPTH)) {
            Iterator<Path> paths = walk.iterator();
            int visited = 0;
            while (paths.hasNext() && visited < MAX_VISITED) {
                Path candidate = paths.next();
                visited++;
                if (!isPortIndex(candidate)) {
                    continue;
                }
                if (candidate.endsWith(PREFERRED_SUFFIX)) {
                    preferred = newer(preferred, candidate);
                }
                newest = newer(newest, candidate);
            }
        } catch (IOException | UncheckedIOException | SecurityException unreadable) {
            // A partially walked tree is still honest: use whatever was readable.
        }
        return preferred != null ? Optional.of(preferred)
                : newest == null ? Optional.empty() : Optional.of(newest);
    }

    private static boolean isPortIndex(Path candidate) {
        Path name = candidate.getFileName();
        return name != null && FILE_NAME.equals(name.toString()) && Files.isRegularFile(candidate);
    }

    private static Instant modified(Path candidate) {
        if (candidate == null || !Files.isRegularFile(candidate)) {
            return null;
        }
        try {
            FileTime time = Files.getLastModifiedTime(candidate);
            return Instant.ofEpochMilli(time.toMillis());
        } catch (IOException | SecurityException unreadable) {
            return null;
        }
    }

    private static Path newer(Path best, Path candidate) {
        Instant candidateTime = modified(candidate);
        if (candidateTime == null) {
            return best;
        }
        Instant bestTime = modified(best);
        return bestTime != null && !candidateTime.isAfter(bestTime) ? best : candidate;
    }
}
