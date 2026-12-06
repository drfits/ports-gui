package com.drfits.ports.portsgui.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dock reopen guard, mirroring the About and Preferences adapters. */
class AwtReopenHandlerTest {

    @Test
    void eligibleRequiresANonHeadlessDesktopWithTheReopenAction() {
        assertTrue(AwtReopenHandler.eligible(false, true, true));
        assertFalse(AwtReopenHandler.eligible(true, true, true));
        assertFalse(AwtReopenHandler.eligible(false, false, true));
        assertFalse(AwtReopenHandler.eligible(false, true, false));
        assertFalse(AwtReopenHandler.eligible(true, false, false));
    }
}
