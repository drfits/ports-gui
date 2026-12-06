package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.LineRing;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tails one privileged run's redirect log. Reads only new bytes from a byte offset, holds a
 * partial line until its newline arrives, and filters the {@code __PORTSGUI_RC__=<n>} marker
 * into an exit code. The sink is called from the tail thread (never on the FX thread); the
 * consumer marshals to the toolkit itself.
 *
 * <p>Lines are emitted exactly as the sudo path delivers them, empty lines included. A line
 * longer than the bounded remainder is dropped whole up to its newline instead of being split
 * into synthetic lines, so a UTF-8 sequence is never cut; a held line is truncated to
 * {@link LineRing#MAX_LINE_CHARS} chars on emission.
 */
final class LogTailer {

    static final int CHUNK_BYTES = 64 * 1024;
    static final int REMAINDER_BYTES = 32 * 1024;
    private static final long POLL_MILLIS = 150L;
    private static final long JOIN_MILLIS = 2_000L;
    private static final Pattern MARKER = Pattern.compile(
            "^" + Pattern.quote(PrivilegedCommand.RC_MARKER) + "=(-?\\d+)$");
    private static final Logger LOG = Logger.getLogger(LogTailer.class.getName());

    private final Path log;
    private final Consumer<String> sink;
    private final byte[] chunk = new byte[CHUNK_BYTES];

    private byte[] partial = new byte[256];
    private int partialLength;
    private boolean discarding;
    private long offset;
    private int exitCode = -1;
    private boolean hasExitCode;
    private Thread thread;
    private volatile boolean stopped;

    LogTailer(Path log, Consumer<String> sink) {
        if (log == null) {
            throw new IllegalArgumentException("log path is required");
        }
        this.log = log;
        this.sink = sink == null ? line -> { } : sink;
    }

    /** Reads at most {@link #CHUNK_BYTES} new bytes and emits every complete line. */
    synchronized void pollOnce() {
        if (stopped) {
            return;
        }
        readNewBytes();
    }

    /** Final read of the whole backlog plus the unterminated tail fragment, emitted once. */
    synchronized void drain() {
        while (readNewBytes() > 0) {
            // One read is capped at CHUNK_BYTES; a stopped tail must still consume its backlog.
        }
        if (partialLength > 0) {
            emitPartial();
        }
    }

    /** Starts the single tail thread; a second call has no effect. */
    synchronized void start() {
        if (thread != null || stopped) {
            return;
        }
        thread = Thread.ofVirtual().name("ports-gui-tail").start(this::loop);
    }

    /** Stops the tail thread, waits up to 2 s, then drains; no sink call happens afterwards. */
    void stopAndDrain() {
        stopped = true;
        Thread tail;
        synchronized (this) {
            tail = thread;
        }
        if (tail != null) {
            try {
                tail.join(JOIN_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        drain();
    }

    synchronized boolean isRunning() {
        return thread != null && thread.isAlive();
    }

    synchronized OptionalInt exitCode() {
        return hasExitCode ? OptionalInt.of(exitCode) : OptionalInt.empty();
    }

    private void loop() {
        while (!stopped) {
            try {
                pollOnce();
            } catch (RuntimeException e) {
                LOG.log(Level.FINE, "Ignoring a failed tail poll", e);
            }
            if (stopped) {
                return;
            }
            try {
                Thread.sleep(POLL_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** One bounded read; returns the bytes consumed (0 when there is nothing new). */
    private int readNewBytes() {
        if (!Files.isRegularFile(log)) {
            return 0;
        }
        try (FileChannel channel = FileChannel.open(log, StandardOpenOption.READ)) {
            long size = channel.size();
            if (size < offset) {
                // Recreated or truncated file: read it from the beginning.
                offset = 0;
                partialLength = 0;
                discarding = false;
            }
            if (size <= offset) {
                return 0;
            }
            channel.position(offset);
            int read = 0;
            while (read < CHUNK_BYTES) {
                int count = channel.read(ByteBuffer.wrap(chunk, read, CHUNK_BYTES - read));
                if (count <= 0) {
                    break;
                }
                read += count;
            }
            offset += read;
            consume(chunk, read);
            return read;
        } catch (IOException e) {
            LOG.log(Level.FINE, "Could not read " + log, e);
            return 0;
        }
    }

    private void consume(byte[] bytes, int count) {
        int start = 0;
        for (int i = 0; i < count; i++) {
            if (bytes[i] != '\n') {
                continue;
            }
            completeLine(bytes, start, i - start);
            start = i + 1;
        }
        if (start == count || discarding) {
            return;
        }
        if (!append(bytes, start, count - start)) {
            // Too long for the remainder: drop the rest of this line up to its newline.
            partialLength = 0;
            discarding = true;
        }
    }

    private void completeLine(byte[] bytes, int from, int length) {
        if (discarding) {
            discarding = false;
            return;
        }
        if (append(bytes, from, length)) {
            emitPartial();
            return;
        }
        // Over-long line: dropped whole, never split into synthetic lines or broken UTF-8.
        partialLength = 0;
    }

    /** Appends one line's bytes; false when they do not fit the bounded remainder. */
    private boolean append(byte[] bytes, int from, int length) {
        if (length > REMAINDER_BYTES - partialLength) {
            return false;
        }
        ensureCapacity(partialLength + length);
        System.arraycopy(bytes, from, partial, partialLength, length);
        partialLength += length;
        return true;
    }

    private void ensureCapacity(int needed) {
        if (needed <= partial.length) {
            return;
        }
        int capacity = Math.min(REMAINDER_BYTES, Math.max(needed, partial.length * 2));
        byte[] grown = new byte[capacity];
        System.arraycopy(partial, 0, grown, 0, partialLength);
        partial = grown;
    }

    /** Emits the held line, empty lines included for parity with the sudo path. */
    private void emitPartial() {
        String line = new String(partial, 0, partialLength, StandardCharsets.UTF_8);
        partialLength = 0;
        if (line.endsWith("\r")) {
            line = line.substring(0, line.length() - 1);
        }
        Matcher marker = MARKER.matcher(line);
        if (marker.matches()) {
            try {
                exitCode = Integer.parseInt(marker.group(1));
                hasExitCode = true;
            } catch (NumberFormatException ignored) {
                // out-of-range value: fall back to the process exit code
            }
            return;
        }
        if (line.length() > LineRing.MAX_LINE_CHARS) {
            line = line.substring(0, LineRing.MAX_LINE_CHARS);
        }
        try {
            sink.accept(line);
        } catch (RuntimeException ignored) {
            // a broken consumer must not kill the tail
        }
    }
}
