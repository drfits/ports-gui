package com.drfits.ports.portsgui.ui.tray;

/**
 * Menu-bar adapter contract. Every method runs on the single tray executor, never on the
 * FX thread; implementations keep their own state and never call back into JavaFX.
 */
public interface TrayPort {

    /**
     * Support probe: true only when a real system tray can hold an icon. Never throws and
     * never called on the FX thread.
     */
    boolean available();

    /**
     * Installs the icon and its popup menu. Idempotent: a previous icon is removed first.
     *
     * @throws IllegalStateException when the icon cannot be added
     */
    void install(TrayModel model, TrayCallbacks callbacks);

    /**
     * Applies a new snapshot: tooltip, labels, action state and the optional status items.
     * No-op when nothing is installed.
     */
    void update(TrayModel model);

    /** Removes the icon. Idempotent and never throws. */
    void dispose();
}
