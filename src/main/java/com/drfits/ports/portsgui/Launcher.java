package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.config.AppPaths;
import javafx.application.Application;
import javafx.application.Platform;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Plain launcher. A class without {@code extends Application} starts reliably
 * from shaded/fat launchers; keep it as the only entry point.
 */
public final class Launcher {

    /** AWT reads this once, so it must be set before any AWT class is touched. */
    static final String TEMPLATE_IMAGES_PROPERTY = "apple.awt.enableTemplateImages";

    /** Prism reads this when the toolkit starts; gray smoothing suits Retina text (#103). */
    static final String LCD_TEXT_PROPERTY = "prism.lcdtext";

    private Launcher() {
    }

    public static void main(String[] args) {
        enableTemplateImages();
        preferGrayText();
        // One process per user: a later launch wakes the running window and exits. The lock and
        // socket live with the settings, not in Caches, so clearing the cache cannot split the app.
        Path appDir = AppPaths.system().configDir();
        Optional<SingleInstance> instance = SingleInstance.claim(appDir, Platform::runLater);
        if (instance.isEmpty()) {
            SingleInstance.signal(appDir);
            return;
        }
        Application.launch(PortsGuiApplication.class, args);
    }

    /** Idempotent; a {@code -Dprism.lcdtext} value supplied by the user always wins. */
    static void preferGrayText() {
        if (System.getProperty(LCD_TEXT_PROPERTY) == null) {
            System.setProperty(LCD_TEXT_PROPERTY, "false");
        }
    }

    /** Idempotent; only ever sets the property to {@code true}. */
    static void enableTemplateImages() {
        System.setProperty(TEMPLATE_IMAGES_PROPERTY, "true");
    }
}
