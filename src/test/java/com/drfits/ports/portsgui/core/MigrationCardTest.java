package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Feature 76/126: state and copy mapping for the Guard compatibility section. */
class MigrationCardTest {

    private static final Path EXECUTABLE = Path.of("/opt/local/bin/port");

    @Test
    void availableWithoutMismatchMapsToTheInSyncExplanation() {
        MigrationCard card = MigrationCard.of(
                new MacPortsStatus.Available("2.12.7", EXECUTABLE),
                new InstallEnvironment("15.2", "arm64"), false);

        assertEquals(MigrationCard.State.OK, card.state());
        assertEquals("guard.migration.explanation.ok", card.explanationKey());
        assertEquals("2.12.7", card.macPortsVersion());
        assertEquals("15.2", card.hostOs());
        assertEquals("arm64", card.arch());
        assertEquals("/opt/local", card.prefix());
    }

    @Test
    void mismatchMapsToTheRequiredExplanation() {
        MigrationCard card = MigrationCard.of(
                new MacPortsStatus.Available("2.12.7", EXECUTABLE),
                new InstallEnvironment("26.0", "x86_64"), true);

        assertEquals(MigrationCard.State.REQUIRED, card.state());
        assertEquals("guard.migration.explanation.required", card.explanationKey());
    }

    @Test
    void missingMacPortsMapsToTheUnknownExplanation() {
        MigrationCard card = MigrationCard.of(new MacPortsStatus.NotFound(),
                new InstallEnvironment("15.2", ""), false);

        assertEquals(MigrationCard.State.UNKNOWN, card.state());
        assertEquals("guard.migration.explanation.unknown", card.explanationKey());
        assertEquals("", card.macPortsVersion());
        assertEquals("", card.prefix());
    }

    @Test
    void prefixHandlesShortAndBlankPaths() {
        assertEquals("/opt", MigrationCard.prefixOf(Path.of("/opt/bin/port")));
        assertEquals("/", MigrationCard.prefixOf(Path.of("/port")));
        assertEquals("", MigrationCard.prefixOf(Path.of("port")));
        assertEquals("", MigrationCard.prefixOf(null));
    }
}
