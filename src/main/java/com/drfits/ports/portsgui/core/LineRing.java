package com.drfits.ports.portsgui.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Bounded output buffer: at most 5,000 lines and 1 MiB of characters; oldest
 * entries are dropped first. Thread-safe because a reader thread appends while
 * the FX thread snapshots.
 */
public final class LineRing {

    public static final int MAX_LINES = 5_000;
    public static final int MAX_CHARS = 1024 * 1024;
    public static final int MAX_LINE_CHARS = 8 * 1024;

    private final ArrayDeque<String> lines = new ArrayDeque<>();
    private long chars;
    private long totalAdded;

    public synchronized void add(String line) {
        String value = line == null ? "" : line;
        if (value.length() > MAX_LINE_CHARS) {
            value = value.substring(0, MAX_LINE_CHARS);
        }
        lines.addLast(value);
        chars += value.length();
        totalAdded++;
        while (!lines.isEmpty() && (lines.size() > MAX_LINES || chars > MAX_CHARS)) {
            chars -= lines.removeFirst().length();
        }
    }

    public synchronized List<String> snapshot() {
        return List.copyOf(lines);
    }

    /** Last {@code count} lines, oldest first; used for failure tails. */
    public synchronized List<String> last(int count) {
        int skip = Math.max(0, lines.size() - Math.max(0, count));
        List<String> result = new ArrayList<>(Math.min(count, lines.size()));
        int index = 0;
        for (String line : lines) {
            if (index++ >= skip) {
                result.add(line);
            }
        }
        return result;
    }

    public synchronized void clear() {
        lines.clear();
        chars = 0;
        totalAdded = 0;
    }

    public synchronized int size() {
        return lines.size();
    }

    public synchronized long chars() {
        return chars;
    }

    public synchronized long totalAdded() {
        return totalAdded;
    }
}
