package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallCompatibilityTest {

    @Test
    void darwinMetadataIsCompatibleOnMac() {
        InstallCompatibility result = InstallCompatibility.analyze(
                List.of("darwin", "freebsd"), OsPlatform.MAC);

        assertTrue(result.known());
        assertTrue(result.compatible());
    }

    @Test
    void foreignPlatformsAreKnownButIncompatible() {
        InstallCompatibility result = InstallCompatibility.analyze(
                List.of("freebsd"), OsPlatform.MAC);

        assertTrue(result.known());
        assertFalse(result.compatible());
    }

    @Test
    void missingMetadataIsUnknownNeverCompatible() {
        InstallCompatibility result = InstallCompatibility.analyze(List.of(), OsPlatform.MAC);

        assertFalse(result.known());
        assertFalse(result.compatible());
    }

    @Test
    void linuxHostMatchesLinuxMetadata() {
        InstallCompatibility result = InstallCompatibility.analyze(
                List.of("linux"), OsPlatform.LINUX);

        assertTrue(result.known());
        assertTrue(result.compatible());
    }
}
