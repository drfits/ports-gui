package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OperationExitTest {

    @Test
    void zeroIsSuccessEvenWithCancelText() {
        OperationExit exit = OperationExit.of(0, "User canceled. (-128)", false);

        assertEquals(0, exit.code());
        assertEquals(PrivilegeOutcome.SUCCEEDED, exit.outcome());
        assertFalse(exit.failed());
    }

    @Test
    void authorizationCancelIsNeutral() {
        OperationExit exit = OperationExit.of(-128, "", false);

        assertEquals(-128, exit.code());
        assertEquals(PrivilegeOutcome.CANCELED, exit.outcome());
        assertFalse(exit.failed());
    }

    @Test
    void localizedCancellationTextIsNeutralWithItsCode() {
        OperationExit exit = OperationExit.of(1, "L'utilisateur a annulé. (-128)", false);

        assertEquals(1, exit.code());
        assertEquals(PrivilegeOutcome.CANCELED, exit.outcome());
    }

    @Test
    void nonZeroIsFailureWithTheRawCode() {
        OperationExit exit = OperationExit.of(70, "Error: checksum mismatch", false);

        assertEquals(70, exit.code());
        assertEquals(PrivilegeOutcome.FAILED, exit.outcome());
        assertTrue(exit.failed());
    }

    @Test
    void missingCodeAndStartFailureUseOne() {
        assertEquals(1, OperationExit.of(null, "", false).code());
        assertEquals(PrivilegeOutcome.FAILED, OperationExit.of(null, "", false).outcome());
        assertEquals(1, OperationExit.of(0, "", true).code());
        assertEquals(PrivilegeOutcome.FAILED, OperationExit.of(0, "", true).outcome());
    }
}
