package com.drfits.ports.portsgui.ui.tray;

import java.util.Objects;

/**
 * Menu actions passed to {@link TrayPort}. Implementations run on the AWT event thread,
 * so {@link TrayManager} wraps every one of them in the FX dispatcher.
 */
public record TrayCallbacks(Runnable open, Runnable checkForUpdates, Runnable prefetch,
                            Runnable quit, Runnable showLog, Runnable search, Runnable updateAll) {

    public TrayCallbacks {
        Objects.requireNonNull(open, "open");
        Objects.requireNonNull(checkForUpdates, "checkForUpdates");
        Objects.requireNonNull(prefetch, "prefetch");
        Objects.requireNonNull(quit, "quit");
        Objects.requireNonNull(showLog, "showLog");
        Objects.requireNonNull(search, "search");
        Objects.requireNonNull(updateAll, "updateAll");
    }

    /** Compatibility constructor for menus without an operation log entry. */
    public TrayCallbacks(Runnable open, Runnable checkForUpdates, Runnable prefetch,
                         Runnable quit) {
        this(open, checkForUpdates, prefetch, quit, () -> { }, () -> { }, () -> { });
    }

    /** Compatibility constructor for menus without search and Update All. */
    public TrayCallbacks(Runnable open, Runnable checkForUpdates, Runnable prefetch,
                         Runnable quit, Runnable showLog) {
        this(open, checkForUpdates, prefetch, quit, showLog, () -> { }, () -> { });
    }
}
