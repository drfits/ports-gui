package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortCacheFingerprintTest {

    @TempDir
    Path temp;

    @Test
    void theDigestFollowsTheIndexAndTheToolVersion() throws IOException {
        Path index = temp.resolve("PortIndex");
        Files.writeString(index, "first");

        String base = PortCacheFingerprint.of(index, "2.12.7", 1).orElseThrow();

        Files.writeString(index, "second");
        String changed = PortCacheFingerprint.of(index, "2.12.7", 1).orElseThrow();
        String newerTool = PortCacheFingerprint.of(index, "2.13.0", 1).orElseThrow();
        String newerSchema = PortCacheFingerprint.of(index, "2.12.7", 2).orElseThrow();

        assertNotEquals(base, changed);
        assertNotEquals(changed, newerTool);
        assertNotEquals(changed, newerSchema);
        assertTrue(PortCacheFingerprint.of(temp.resolve("missing"), "2.12.7", 1).isEmpty());
        assertTrue(PortCacheFingerprint.of(null, "2.12.7", 1).isEmpty());
    }

    @Test
    void aLargeIndexIsDigestedThroughItsHeadAndTail() throws IOException {
        Path index = temp.resolve("big");
        Files.writeString(index, "a".repeat(200_000));

        String first = PortCacheFingerprint.of(index, "2.12.7", 1).orElseThrow();

        // Only the tail changes; the head/tail windows must still notice.
        String content = Files.readString(index);
        Files.writeString(index, content.substring(0, content.length() - 1) + "b");

        assertNotEquals(first, PortCacheFingerprint.of(index, "2.12.7", 1).orElseThrow());
    }
}
