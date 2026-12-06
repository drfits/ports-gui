package com.drfits.ports.portsgui.ui;

import java.awt.Desktop;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Guarded desktop adapter for the application-menu Settings… item. Registers a handler for
 * {@code Desktop.Action.APP_PREFERENCES}; every failure is non-fatal, so a host that cannot render
 * the item simply keeps its default. The callback runs off the FX thread and must marshal.
 */
public final class AwtPreferencesHandler {

    private static final Logger LOG = Logger.getLogger(AwtPreferencesHandler.class.getName());

    private AwtPreferencesHandler() {
    }

    /** Pure gate: headless, unsupported desktop and unsupported action all mean no handler. */
    public static boolean eligible(boolean headless, boolean desktopSupported,
                                   boolean preferencesSupported) {
        return !headless && desktopSupported && preferencesSupported;
    }

    /**
     * Registers {@code callback} when this host supports the Preferences action.
     *
     * @return {@code true} only when the handler was installed
     */
    public static boolean install(Runnable callback) {
        Objects.requireNonNull(callback, "callback");
        try {
            boolean headless = Boolean.getBoolean("java.awt.headless");
            boolean desktopSupported = Desktop.isDesktopSupported();
            boolean preferencesSupported = desktopSupported
                    && Desktop.getDesktop().isSupported(Desktop.Action.APP_PREFERENCES);
            if (!eligible(headless, desktopSupported, preferencesSupported)) {
                return false;
            }
            Desktop.getDesktop().setPreferencesHandler(event -> callback.run());
            return true;
        } catch (Throwable failure) {
            LOG.log(Level.INFO, "Could not register the Settings handler", failure);
            return false;
        }
    }
}
