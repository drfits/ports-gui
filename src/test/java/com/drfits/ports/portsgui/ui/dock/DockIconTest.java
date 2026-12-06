package com.drfits.ports.portsgui.ui.dock;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.net.URL;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guard logic of the Dock installer. No toolkit, no real taskbar. */
class DockIconTest {

    private static final URL ICON = DockIconTest.class.getResource(DockIcon.ICON_RESOURCE);

    @Test
    void outOfScopeNeverTouchesTheInstaller() {
        AtomicInteger calls = new AtomicInteger();
        boolean installed = DockIcon.install(false, () -> true, () -> ICON,
                url -> calls.incrementAndGet());
        assertFalse(installed);
        assertEquals(0, calls.get());
    }

    @Test
    void unsupportedPlatformNeverTouchesTheInstaller() {
        AtomicInteger calls = new AtomicInteger();
        boolean installed = DockIcon.install(true, () -> false, () -> ICON,
                url -> calls.incrementAndGet());
        assertFalse(installed);
        assertEquals(0, calls.get());
    }

    @Test
    void missingIconSkipsTheInstaller() {
        AtomicInteger calls = new AtomicInteger();
        boolean installed = DockIcon.install(true, () -> true, () -> null,
                url -> calls.incrementAndGet());
        assertFalse(installed);
        assertEquals(0, calls.get());
    }

    @Test
    void supportedHostInstallsTheBundledIconExactlyOnce() throws Exception {
        assertNotNull(ICON, "app-icon-256.png must be on the classpath");
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<URL> seen = new AtomicReference<>();
        boolean installed = DockIcon.install(true, () -> true, () -> ICON, url -> {
            calls.incrementAndGet();
            seen.set(url);
        });

        assertTrue(installed);
        assertEquals(1, calls.get());
        assertSame(ICON, seen.get());
        var image = ImageIO.read(ICON);
        assertEquals(256, image.getWidth(null));
        assertEquals(256, image.getHeight(null));
    }

    @Test
    void throwingInstallerIsSwallowed() {
        boolean installed = DockIcon.install(true, () -> true, () -> ICON,
                url -> {
                    throw new IllegalStateException("taskbar exploded");
                });
        assertFalse(installed);
    }

    @Test
    void throwingSupportProbeIsSwallowed() {
        AtomicInteger calls = new AtomicInteger();
        boolean installed = DockIcon.install(true,
                () -> {
                    throw new UnsupportedOperationException("no taskbar");
                },
                () -> ICON, url -> calls.incrementAndGet());
        assertFalse(installed);
        assertEquals(0, calls.get());
    }
}
