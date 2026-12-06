package com.drfits.ports.portsgui.ui.dock;

import java.net.URL;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Pure Dock-icon guard: no AWT types, so it is unit-testable on a headless host. The guard
 * decides whether an installer may run, runs it exactly once, and swallows every failure so
 * startup is never affected.
 */
public final class DockIcon {

    /** Classpath location of the icon handed to the platform installer. */
    public static final String ICON_RESOURCE =
            "/com/drfits/ports/portsgui/icons/app-icon-256.png";

    private static final Logger LOG = Logger.getLogger(DockIcon.class.getName());

    private DockIcon() {
    }

    /**
     * Installs the Dock icon when in scope, supported and the icon resolves.
     *
     * @return {@code true} only when the installer ran without throwing
     */
    public static boolean install(boolean inScope, BooleanSupplier supported,
                                  Supplier<URL> icon, Consumer<URL> installer) {
        Objects.requireNonNull(supported, "supported");
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(installer, "installer");
        if (!inScope) {
            return false;
        }
        boolean usable;
        try {
            usable = supported.getAsBoolean();
        } catch (Throwable failure) {
            LOG.log(Level.INFO, "Could not query Dock icon support", failure);
            return false;
        }
        if (!usable) {
            return false;
        }
        URL resource;
        try {
            resource = icon.get();
        } catch (Throwable failure) {
            LOG.log(Level.INFO, "Could not resolve the Dock icon", failure);
            return false;
        }
        if (resource == null) {
            LOG.info("Dock icon resource is missing; keeping the platform icon");
            return false;
        }
        try {
            installer.accept(resource);
            return true;
        } catch (Throwable failure) {
            LOG.log(Level.INFO, "Could not register the Dock icon", failure);
            return false;
        }
    }
}
