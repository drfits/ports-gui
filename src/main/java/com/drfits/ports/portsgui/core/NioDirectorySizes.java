package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Portable fallback: sums <em>logical</em> file sizes with NIO, grouped by the directory at the
 * requested depth. Used when the {@code du} process is unavailable (for example Windows CI), so
 * the scan still returns numbers instead of failing. Allocated-size accounting lives in
 * {@code DuDirectorySizes}.
 */
public final class NioDirectorySizes implements DirectorySizes {

    @Override
    public Result measure(Path root, int depth, int maxEntries, Duration timeout) {
        Map<Path, long[]> sums = new LinkedHashMap<>();
        boolean[] complete = {true};
        boolean[] rootSeen = {false};
        int[] entries = {0};
        long start = System.nanoTime();
        long limit = timeout == null ? Long.MAX_VALUE : Math.max(0, timeout.toNanos());
        try {
            Files.walkFileTree(root, Set.of(), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (budgetHit(entries, maxEntries, complete, start, limit)) {
                        return FileVisitResult.TERMINATE;
                    }
                    if (dir.equals(root)) {
                        rootSeen[0] = true;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (budgetHit(entries, maxEntries, complete, start, limit)) {
                        return FileVisitResult.TERMINATE;
                    }
                    if (!attrs.isRegularFile()) {
                        return FileVisitResult.CONTINUE;
                    }
                    addToAncestors(root, file, depth, sums, attrs.size());
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    complete[0] = false;
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            complete[0] = false;
        }
        Map<Path, Long> bytes = new LinkedHashMap<>();
        sums.forEach((dir, sum) -> bytes.put(dir, sum[0]));
        if (rootSeen[0]) {
            // An empty tree still has a root line (du prints "0\troot"); never fake "unknown".
            bytes.putIfAbsent(root, 0L);
        }
        return new Result(bytes, complete[0]);
    }

    /**
     * Adds the size to every ancestor directory from the root down to {@code depth}, mirroring
     * {@code du -d}, so the root entry is the whole-tree total.
     */
    private static void addToAncestors(Path root, Path file, int depth, Map<Path, long[]> sums,
                                       long size) {
        Path relative = root.relativize(file);
        int levels = Math.min(depth, relative.getNameCount() - 1);
        for (int level = 0; level <= levels; level++) {
            Path key = level == 0 ? root : root.resolve(relative.subpath(0, level));
            sums.computeIfAbsent(key, ignored -> new long[1])[0] += size;
        }
    }

    private static boolean budgetHit(int[] entries, int maxEntries, boolean[] complete,
                                     long start, long limit) {
        if (++entries[0] > maxEntries || System.nanoTime() - start >= limit) {
            complete[0] = false;
            return true;
        }
        return false;
    }
}
