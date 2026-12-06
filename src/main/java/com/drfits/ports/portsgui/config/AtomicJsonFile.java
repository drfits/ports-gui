package com.drfits.ports.portsgui.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/**
 * Same-directory temp file + fsync + atomic move, so a crash never leaves a
 * half-written JSON file. Reads are bounded to {@link #MAX_BYTES}. The move step
 * is injectable so tests can force a failure and assert target/temp invariants.
 */
public final class AtomicJsonFile {

    public static final int MAX_BYTES = 1024 * 1024;

    @FunctionalInterface
    public interface MoveOperation {

        void move(Path source, Path target) throws IOException;
    }

    private final MoveOperation move;

    public AtomicJsonFile() {
        this(AtomicJsonFile::moveAtomically);
    }

    public AtomicJsonFile(MoveOperation move) {
        this.move = move;
    }

    /** @return file content, or {@code null} when the file does not exist */
    public static String read(Path file) throws IOException {
        if (!Files.exists(file)) {
            return null;
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new IOException("File is larger than 1 MiB: " + file);
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    public void write(Path file, String content) throws IOException {
        Path absolute = file.toAbsolutePath();
        Path directory = absolute.getParent();
        if (directory == null) {
            throw new IOException("No parent directory for " + file);
        }
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, absolute.getFileName() + ".", ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temp,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                channel.write(StandardCharsets.UTF_8.encode(content));
                channel.force(true);
            }
            move.move(temp, absolute);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
    }
}
