package com.drfits.ports.portsgui.ui;

import java.awt.Desktop;
import java.awt.desktop.AppReopenedListener;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Guarded desktop adapter for the Dock reopen event ({@code APP_EVENT_REOPENED}, the JDK counterpart
 * of {@code setOpenAppHandler}). The callback runs off the FX thread and must marshal; every failure
 * is non-fatal, so a host without the action simply keeps its default behaviour.
 */
public final class AwtReopenHandler {

    private static final Logger LOG = Logger.getLogger(AwtReopenHandler.class.getName());

    private AwtReopenHandler() {
    }

    /** Pure gate: headless, unsupported desktop and unsupported action all mean no handler. */
    public static boolean eligible(boolean headless, boolean desktopSupported, boolean reopenSupported) {
        return !headless && desktopSupported && reopenSupported;
    }

    /**
     * Registers {@code callback} for a Dock click when this host supports the action.
     *
     * @return {@code true} only when the listener was installed
     */
    public static boolean install(Runnable callback) {
        Objects.requireNonNull(callback, "callback");
        try {
            boolean headless = Boolean.getBoolean("java.awt.headless");
            boolean desktopSupported = Desktop.isDesktopSupported();
            boolean reopenSupported = desktopSupported
                    && Desktop.getDesktop().isSupported(Desktop.Action.APP_EVENT_REOPENED);
            if (!eligible(headless, desktopSupported, reopenSupported)) {
                return false;
            }
            Desktop.getDesktop().addAppEventListener((AppReopenedListener) event -> callback.run());
            return true;
        } catch (Throwable failure) {
            LOG.log(Level.INFO, "Could not register the Dock reopen handler", failure);
            return false;
        }
    }
}
