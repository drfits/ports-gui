package com.drfits.ports.portsgui.core;

import com.sun.management.HotSpotDiagnosticMXBean;

import java.lang.management.ManagementFactory;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Hands committed heap pages back to macOS when the window is hidden. The narrow free ratios are
 * also set as launcher flags, but the app can be started from an IDE where those flags never
 * arrive, so the same values are applied at runtime before the full collection. Must not run on
 * the JavaFX application thread.
 */
public final class HeapTuning {

    private static final Logger LOG = Logger.getLogger(HeapTuning.class.getName());
    private static final String MIN_FREE_RATIO = "MinHeapFreeRatio";
    private static final String MAX_FREE_RATIO = "MaxHeapFreeRatio";
    private static final String MIN_VALUE = "5";
    private static final String MAX_VALUE = "20";

    private HeapTuning() {
    }

    /** Narrows the free ratios, then runs one full collection so the collector uncommits pages. */
    public static void shrinkAfterHide() {
        applyRatios();
        System.gc();
    }

    private static void applyRatios() {
        try {
            HotSpotDiagnosticMXBean vm =
                    ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
            if (vm == null) {
                return;
            }
            // Order matters: the maximum may never sit below the minimum.
            setIfLower(vm, MIN_FREE_RATIO, MIN_VALUE);
            setIfLower(vm, MAX_FREE_RATIO, MAX_VALUE);
        } catch (RuntimeException unsupported) {
            LOG.log(Level.FINE, "HotSpot free-ratio tuning is unavailable", unsupported);
        }
    }

    private static void setIfLower(HotSpotDiagnosticMXBean vm, String name, String wanted) {
        String current = vm.getVMOption(name).getValue();
        if (Integer.parseInt(current) > Integer.parseInt(wanted)) {
            vm.setVMOption(name, wanted);
        }
    }
}
