package com.drfits.ports.portsgui.ui.dock;

import com.drfits.ports.portsgui.core.OsPlatform;

/**
 * macOS activation-policy port: keep the Dock icon while the window is open, drop it while the app
 * lives in the menu bar. Every implementation is silent and never throws. FX thread only.
 */
public interface DockPolicy extends AutoCloseable {

    /** Hides the Dock icon after the window has been hidden. */
    void accessory();

    /** Restores the regular Dock presence before the window is shown again. */
    void regular();

    /**
     * Brings the process to the front after its window is shown. A window shown by an accessory
     * app stays behind the previously active app until the process is activated explicitly.
     */
    default void activate() {
    }

    @Override
    default void close() {
    }

    /** Safe no-op for non-macOS hosts and JVMs without the native bridge. */
    static DockPolicy noop() {
        return new DockPolicy() {
            @Override
            public void accessory() {
            }

            @Override
            public void regular() {
            }
        };
    }

    /** Native policy on macOS, no-op elsewhere or when the bridge cannot be loaded. */
    static DockPolicy system(OsPlatform platform) {
        if (platform != OsPlatform.MAC) {
            return noop();
        }
        return MacDockPolicy.open().orElseGet(DockPolicy::noop);
    }
}
