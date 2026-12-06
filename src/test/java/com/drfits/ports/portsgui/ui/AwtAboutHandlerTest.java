package com.drfits.ports.portsgui.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure eligibility gate for the desktop About handler. The desktop classes are deliberately not
 * touched here: {@code AwtIsolationTest} keeps them inside the adapter, and the headless suite
 * cannot exercise a real registration.
 */
class AwtAboutHandlerTest {

    @Test
    void eligibleRequiresANonHeadlessDesktopWithTheAboutAction() {
        assertTrue(AwtAboutHandler.eligible(false, true, true));
        assertFalse(AwtAboutHandler.eligible(true, true, true));
        assertFalse(AwtAboutHandler.eligible(false, false, true));
        assertFalse(AwtAboutHandler.eligible(false, true, false));
        assertFalse(AwtAboutHandler.eligible(true, false, false));
    }
}
