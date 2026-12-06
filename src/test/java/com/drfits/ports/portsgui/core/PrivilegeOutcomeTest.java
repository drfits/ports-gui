package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrivilegeOutcomeTest {

    @Test
    void zeroExitSucceedsEvenWithCancellationText() {
        assertEquals(PrivilegeOutcome.SUCCEEDED,
                PrivilegeOutcome.classify(0, "execution error: User canceled. (-128)"));
        assertEquals(PrivilegeOutcome.SUCCEEDED, PrivilegeOutcome.classify(0, ""));
        assertEquals(PrivilegeOutcome.SUCCEEDED, PrivilegeOutcome.classify(0, null));
    }

    @Test
    void osascriptCancellationExitIsCanceled() {
        assertEquals(PrivilegeOutcome.CANCELED, PrivilegeOutcome.classify(-128, ""));
        assertEquals(PrivilegeOutcome.CANCELED, PrivilegeOutcome.classify(-128, null));
    }

    @Test
    void osascriptCancellationMessageIsCanceled() {
        assertEquals(PrivilegeOutcome.CANCELED,
                PrivilegeOutcome.classify(1, "execution error: User canceled. (-128)"));
        assertEquals(PrivilegeOutcome.CANCELED,
                PrivilegeOutcome.classify(1, "execution error: User cancelled. (-128)"));
    }

    @Test
    void localizedCancellationMessageIsCanceled() {
        assertEquals(PrivilegeOutcome.CANCELED, PrivilegeOutcome.classify(1,
                "erreur d'exécution : L'utilisateur a annulé. (-128)"));
    }

    @Test
    void localizedCancellationMarkerOutsideTheTailWindowIsIgnored() {
        String marker = "erreur d'exécution : L'utilisateur a annulé. (-128)\n";
        String filler = "x".repeat(PrivilegeOutcome.TAIL_WINDOW + 100);

        assertEquals(PrivilegeOutcome.FAILED,
                PrivilegeOutcome.classify(1, marker + filler));
    }

    @Test
    void cancellationMarkerIsCaseInsensitive() {
        assertEquals(PrivilegeOutcome.CANCELED,
                PrivilegeOutcome.classify(1, "EXECUTION ERROR: USER CANCELED. (-128)"));
        assertEquals(PrivilegeOutcome.CANCELED,
                PrivilegeOutcome.classify(1, "User Cancelled"));
    }

    @Test
    void blankAndNullTailFail() {
        assertEquals(PrivilegeOutcome.FAILED, PrivilegeOutcome.classify(1, ""));
        assertEquals(PrivilegeOutcome.FAILED, PrivilegeOutcome.classify(1, "   \n "));
        assertEquals(PrivilegeOutcome.FAILED, PrivilegeOutcome.classify(1, null));
    }

    @Test
    void realFailureIsFailed() {
        assertEquals(PrivilegeOutcome.FAILED,
                PrivilegeOutcome.classify(1, "Error: Failed to activate aom @3.15.1_0"));
        assertEquals(PrivilegeOutcome.FAILED,
                PrivilegeOutcome.classify(1, "Error: Port aom not found"));
    }

    @Test
    void cancellationTextOutsideTheTailWindowIsIgnored() {
        String marker = "execution error: User canceled. (-128)\n";
        String filler = "x".repeat(PrivilegeOutcome.TAIL_WINDOW + 100);

        assertEquals(PrivilegeOutcome.FAILED,
                PrivilegeOutcome.classify(1, marker + filler));
    }

    @Test
    void cancellationTextInsideTheTailWindowIsDetected() {
        String filler = "x".repeat(PrivilegeOutcome.TAIL_WINDOW + 100);
        String marker = "\nexecution error: User canceled. (-128)";

        assertEquals(PrivilegeOutcome.CANCELED,
                PrivilegeOutcome.classify(1, filler + marker));
    }
}
