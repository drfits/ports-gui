package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Cache identity: the PortIndex file's size and modification time, a digest of its first and last
 * 64 KB, the MacPorts tool version and the cache schema. A changed index, a MacPorts update or a
 * schema bump all produce a new fingerprint and therefore a new generation.
 */
public final class PortCacheFingerprint {

    static final int WINDOW = 64 * 1024;

    private PortCacheFingerprint() {
    }

    /** Fingerprint for one index file, or empty when the file cannot be read. */
    public static Optional<String> of(Path index, String portVersion, int schema) {
        if (index == null || !Files.isRegularFile(index)) {
            return Optional.empty();
        }
        try {
            long size = Files.size(index);
            long modified = Files.getLastModifiedTime(index).toMillis();
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            update(digest, schema);
            update(digest, portVersion);
            update(digest, size);
            update(digest, modified);
            try (FileChannel channel = FileChannel.open(index, StandardOpenOption.READ)) {
                digest.update(read(channel, 0, WINDOW));
                long tail = Math.max(0, size - WINDOW);
                if (tail > 0) {
                    digest.update(read(channel, tail, WINDOW));
                }
            }
            return Optional.of(HexFormat.of().formatHex(digest.digest()));
        } catch (IOException | NoSuchAlgorithmException | SecurityException unreadable) {
            return Optional.empty();
        }
    }

    private static byte[] read(FileChannel channel, long position, int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        int read = 0;
        while (read < length) {
            int count = channel.read(buffer, position + read);
            if (count <= 0) {
                break;
            }
            read += count;
        }
        buffer.flip();
        byte[] bytes = new byte[buffer.remaining()];
        buffer.get(bytes);
        return bytes;
    }

    private static void update(MessageDigest digest, Object value) {
        digest.update(String.valueOf(value).getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
    }
}
