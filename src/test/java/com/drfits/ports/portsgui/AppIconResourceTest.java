package com.drfits.ports.portsgui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Both distributed app icons must be on the classpath. No toolkit required. */
class AppIconResourceTest {

    @Test
    void bothIconResourcesResolve() {
        assertNotNull(getClass().getResource(
                "/com/drfits/ports/portsgui/icons/app-icon.png"), "app-icon.png");
        assertNotNull(getClass().getResource(
                "/com/drfits/ports/portsgui/icons/app-icon-256.png"), "app-icon-256.png");
    }
}
