package com.drfits.ports.portsgui.ui.tray;

/**
 * Tray port for headless or unsupported hosts: reports unavailable and does nothing.
 * Callbacks are never stored, so no menu item can ever fire.
 */
public final class NoopTrayPort implements TrayPort {

    @Override
    public boolean available() {
        return false;
    }

    @Override
    public void install(TrayModel model, TrayCallbacks callbacks) {
        // No tray: nothing to install.
    }

    @Override
    public void update(TrayModel model) {
        // No tray: nothing to update.
    }

    @Override
    public void dispose() {
        // No tray: nothing to remove.
    }
}
