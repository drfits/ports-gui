package com.drfits.ports.portsgui.ui;

/**
 * A controller that can release disposable UI state while the window is hidden (tray, Dock
 * minimised) and rebuild the current screen when it comes back. Every callback runs on the JavaFX
 * application thread; implementations never run a CLI command while hidden beyond what they need
 * to restore the screen on return.
 */
public interface WindowLifecycle {

    /** Releases caches, timers and transient lists; the window is already hidden. */
    default void windowHidden() {
    }

    /** Rebuilds the visible state that {@link #windowHidden()} dropped. */
    default void windowShown() {
    }
}
