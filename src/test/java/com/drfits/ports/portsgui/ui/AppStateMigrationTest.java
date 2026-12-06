package com.drfits.ports.portsgui.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppStateMigrationTest {

    private final AppState state = new AppState();

    @Test
    void migrationGuardDefaultsToClear() {
        assertFalse(state.migrationRequired().get());
        assertEquals("", state.migrationReason().get());
        assertFalse(state.migrationSticky());
    }

    @Test
    void markSetsFlagAndCollapsedReason() {
        state.markMigrationRequired("Current platform\n  mismatch", false);

        assertTrue(state.migrationRequired().get());
        assertEquals("Current platform mismatch", state.migrationReason().get());
    }

    @Test
    void blankReasonStaysBlankForTheControllerDefault() {
        state.markMigrationRequired("  ", false);

        assertTrue(state.migrationRequired().get());
        assertEquals("", state.migrationReason().get(),
                "the state layer stays copy-free; the controller renders the default");
    }

    @Test
    void reasonIsCappedAtTwoHundredCharacters() {
        state.markMigrationRequired("x".repeat(500), false);

        String reason = state.migrationReason().get();
        assertEquals(200, reason.length());
        assertTrue(reason.endsWith("…"));
    }

    @Test
    void stickyOriginUpgradesANonStickyFlag() {
        state.markMigrationRequired("refresh mismatch", false);
        assertFalse(state.migrationSticky());

        state.markMigrationRequired("privileged mismatch", true);

        assertTrue(state.migrationRequired().get());
        assertTrue(state.migrationSticky());
    }

    @Test
    void nonStickyMarkNeverDowngradesAStickyFlag() {
        state.markMigrationRequired("privileged mismatch", true);

        state.markMigrationRequired("routine refresh mismatch", false);

        assertTrue(state.migrationRequired().get());
        assertTrue(state.migrationSticky());
        assertEquals("routine refresh mismatch", state.migrationReason().get());
    }

    @Test
    void clearResetsFlagReasonAndStickyBit() {
        state.markMigrationRequired("privileged mismatch", true);

        state.clearMigration();

        assertFalse(state.migrationRequired().get());
        assertEquals("", state.migrationReason().get());
        assertFalse(state.migrationSticky());
    }
}
