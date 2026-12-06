package com.drfits.ports.portsgui.ui.operation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Bounded, thread-safe retention for one operation. Output arrives on virtual threads and the
 * copy action reads it on the FX thread; the deque keeps only the newest {@link #CAPACITY} lines.
 */
public final class OperationLog {

    public static final int CAPACITY = 5_000;

    private final Deque<String> lines = new ArrayDeque<>(CAPACITY);

    public synchronized void append(String line) {
        if (line == null) {
            return;
        }
        while (lines.size() >= CAPACITY) {
            lines.removeFirst();
        }
        lines.addLast(line);
    }

    public synchronized List<String> snapshot() {
        return List.copyOf(new ArrayList<>(lines));
    }

    /** All retained lines joined with {@code \n}; empty when nothing was logged. */
    public synchronized String text() {
        return String.join("\n", lines);
    }

    public synchronized void clear() {
        lines.clear();
    }

    public synchronized int size() {
        return lines.size();
    }
}
