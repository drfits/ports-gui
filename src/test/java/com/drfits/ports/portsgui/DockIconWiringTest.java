package com.drfits.ports.portsgui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Startup order is a presentation contract: the Dock icon is installed last, after the first
 * paint and after the tray request, so AWT can never delay the window.
 */
class DockIconWiringTest {

    private static final Path SOURCE = Path.of(System.getProperty("user.dir"))
            .resolve("src/main/java/com/drfits/ports/portsgui/PortsGuiApplication.java");

    private final String source = read();

    @Test
    void dockIconIsInstalledAfterShowAndTray() {
        int show = source.indexOf("stage.show();");
        int trayInstall = source.indexOf("tray.install(");
        int dockCall = source.indexOf("installDockIcon();");
        int dockMethod = source.indexOf("private void installDockIcon()");

        assertTrue(show >= 0, "stage.show() is missing");
        assertTrue(trayInstall > show, "tray.install must follow stage.show()");
        assertTrue(dockCall > trayInstall, "installDockIcon must run last in start()");
        assertTrue(dockMethod > dockCall, "installDockIcon() call must precede its declaration");
    }

    @Test
    void dockIconIsMacOnlyAndUsesTheDetectedPlatform() {
        assertTrue(source.contains("OsPlatform.MAC"), "the macOS scope guard is missing");
        assertTrue(source.contains("DockIcon.ICON_RESOURCE"), "the bundled icon must be used");
        assertFalse(source.contains("/opt/local"), "no hard-coded MacPorts prefix in the shell");
    }

    private static String read() {
        try {
            return Files.readString(SOURCE, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + SOURCE, e);
        }
    }
}
