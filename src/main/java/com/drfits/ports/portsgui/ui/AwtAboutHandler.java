package com.drfits.ports.portsgui.ui;

import java.awt.Desktop;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Guarded desktop adapter for the application-menu About item. Registers a handler for
 * {@code Desktop.Action.APP_ABOUT}; every failure is non-fatal, so a host that cannot render
 * the item simply keeps its default. The callback runs off the FX thread and must marshal.
 */
public final class AwtAboutHandler {

    private static final Logger LOG = Logger.getLogger(AwtAboutHandler.class.getName());

    private AwtAboutHandler() {
    }

    /** Pure gate: headless, unsupported desktop and unsupported action all mean no handler. */
    public static boolean eligible(boolean headless, boolean desktopSupported,
                                   boolean aboutSupported) {
        return !headless && desktopSupported && aboutSupported;
    }

    /**
     * Registers {@code callback} when this host supports the About action.
     *
     * @return {@code true} only when the handler was installed
     */
    public static boolean install(Runnable callback) {
        Objects.requireNonNull(callback, "callback");
        try {
            boolean headless = Boolean.getBoolean("java.awt.headless");
            boolean desktopSupported = Desktop.isDesktopSupported();
            boolean aboutSupported = desktopSupported
                    && Desktop.getDesktop().isSupported(Desktop.Action.APP_ABOUT);
            if (!eligible(headless, desktopSupported, aboutSupported)) {
                return false;
            }
            Desktop.getDesktop().setAboutHandler(event -> callback.run());
            return true;
        } catch (Throwable failure) {
            LOG.log(Level.INFO, "Could not register the About handler", failure);
            return false;
        }
    }
}
