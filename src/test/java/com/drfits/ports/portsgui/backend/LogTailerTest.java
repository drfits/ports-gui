package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.LineRing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogTailerTest {

    @TempDir
    Path dir;

    @Test
    void completeLinesAreEmittedOnceInFileOrder() throws IOException {
        Path log = dir.resolve("run.log");
        Files.writeString(log, "one\ntwo\n");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.pollOnce();
        tailer.pollOnce();

        assertEquals(List.of("one", "two"), lines);

        Files.writeString(log, "three\n", StandardOpenOption.APPEND);
        tailer.pollOnce();

        assertEquals(List.of("one", "two", "three"), lines);
    }

    @Test
    void partialLineWaitsForItsNewline() throws IOException {
        Path log = dir.resolve("run.log");
        Files.writeString(log, "half");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.pollOnce();
        assertTrue(lines.isEmpty(), "no line before the newline");

        Files.writeString(log, "-done\n", StandardOpenOption.APPEND);
        tailer.pollOnce();

        assertEquals(List.of("half-done"), lines);
    }

    @Test
    void multibyteCharacterSplitAcrossWritesIsDecodedOnce() throws IOException {
        Path log = dir.resolve("run.log");
        byte[] bytes = "héllo\n".getBytes(StandardCharsets.UTF_8);
        Files.write(log, java.util.Arrays.copyOf(bytes, 2));
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.pollOnce();
        assertTrue(lines.isEmpty(), "a half-written code point must not be emitted");

        Files.write(log, java.util.Arrays.copyOfRange(bytes, 2, bytes.length),
                StandardOpenOption.APPEND);
        tailer.pollOnce();

        assertEquals(List.of("héllo"), lines);
    }

    @Test
    void longLineIsTruncatedToTheBoundedLineLength() throws IOException {
        Path log = dir.resolve("run.log");
        Files.writeString(log, "x".repeat(10_000) + "\n");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.pollOnce();

        assertEquals(1, lines.size());
        assertEquals(LineRing.MAX_LINE_CHARS, lines.get(0).length());
    }

    @Test
    void drainFlushesTheFinalFragmentOnce() throws IOException {
        Path log = dir.resolve("run.log");
        Files.writeString(log, "head\ntail");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.pollOnce();
        assertEquals(List.of("head"), lines);

        tailer.drain();
        tailer.drain();

        assertEquals(List.of("head", "tail"), lines);
    }

    @Test
    void drainReadsTheWholeBacklogBeyondOneChunk() throws IOException {
        Path log = dir.resolve("run.log");
        List<String> expected = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (int i = 0; text.length() < 200 * 1024; i++) {
            String line = "line-" + i + "-" + "x".repeat(64);
            expected.add(line);
            text.append(line).append('\n');
        }
        Files.writeString(log, text);
        assertTrue(Files.size(log) > LogTailer.CHUNK_BYTES * 3, "backlog spans several reads");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.drain();

        assertEquals(expected, lines, "every complete line is emitted once, in order");
    }

    @Test
    void lineBeyondTheRemainderBufferIsDroppedWhole() throws IOException {
        Path log = dir.resolve("run.log");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        Files.writeString(log, "x".repeat(40 * 1024));
        tailer.pollOnce();
        assertTrue(lines.isEmpty(), "an over-long line must not be split into the sink");

        Files.writeString(log, "\nnext\n", StandardOpenOption.APPEND);
        tailer.drain();

        assertEquals(List.of("next"), lines, "only the following normal line survives");
    }

    @Test
    void blankLinesReachTheSinkLikeTheSudoPath() throws IOException {
        Path log = dir.resolve("run.log");
        Files.writeString(log, "a\n\nb\n");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.pollOnce();

        assertEquals(List.of("a", "", "b"), lines);
    }

    @Test
    void missingFileEmitsNothing() {
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(dir.resolve("absent.log"), lines::add);

        tailer.pollOnce();
        tailer.drain();

        assertTrue(lines.isEmpty());
        assertEquals(OptionalInt.empty(), tailer.exitCode());
    }

    @Test
    void exitMarkerIsParsedAndKeptOutOfTheSink() throws IOException {
        Path log = dir.resolve("run.log");
        Files.writeString(log, "out\n" + PrivilegedCommand.RC_MARKER + "=64\n");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.pollOnce();

        assertEquals(List.of("out"), lines);
        assertEquals(OptionalInt.of(64), tailer.exitCode());
    }

    @Test
    void shrunkenFileRestartsFromTheBeginning() throws IOException {
        Path log = dir.resolve("run.log");
        Files.writeString(log, "one\ntwo\n");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);
        tailer.pollOnce();

        Files.writeString(log, "thr\n", StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING);
        tailer.pollOnce();

        assertEquals(List.of("one", "two", "thr"), lines);
    }

    @Test
    void stoppedThreadLeavesNoFurtherCallbacks() throws IOException {
        Path log = dir.resolve("run.log");
        Files.writeString(log, "done\n");
        List<String> lines = new ArrayList<>();
        LogTailer tailer = new LogTailer(log, lines::add);

        tailer.start();
        tailer.stopAndDrain();

        assertFalse(tailer.isRunning(), "tail thread must be gone after stopAndDrain");
        assertEquals(List.of("done"), lines);

        Files.writeString(log, "late\n", StandardOpenOption.APPEND);
        tailer.pollOnce();

        assertEquals(List.of("done"), lines, "no callback may follow drain");
        assertFalse(tailer.isRunning(), "tail thread must stay stopped");
    }
}
