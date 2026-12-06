package com.drfits.ports.portsgui.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AwtPreferencesHandlerTest {

    @Test
    void eligibleRequiresANonHeadlessDesktopWithThePreferencesAction() {
        assertTrue(AwtPreferencesHandler.eligible(false, true, true));
        assertFalse(AwtPreferencesHandler.eligible(true, true, true));
        assertFalse(AwtPreferencesHandler.eligible(false, false, true));
        assertFalse(AwtPreferencesHandler.eligible(false, true, false));
        assertFalse(AwtPreferencesHandler.eligible(true, false, false));
    }
}
