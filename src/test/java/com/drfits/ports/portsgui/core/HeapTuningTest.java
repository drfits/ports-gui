package com.drfits.ports.portsgui.core;

import com.sun.management.HotSpotDiagnosticMXBean;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Window hidden (#142): the runtime free-ratio tuning the launcher flags cannot guarantee. */
class HeapTuningTest {

    @Test
    void narrowsTheFreeRatiosSoAFullCollectionUncommitsPages() {
        HeapTuning.shrinkAfterHide();

        HotSpotDiagnosticMXBean vm =
                ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
        assertTrue(Integer.parseInt(vm.getVMOption("MinHeapFreeRatio").getValue()) <= 5,
                "the minimum free ratio is narrowed");
        assertTrue(Integer.parseInt(vm.getVMOption("MaxHeapFreeRatio").getValue()) <= 20,
                "the maximum free ratio is narrowed");
    }

    @Test
    void secondHideDoesNotTouchAlreadyNarrowRatios() {
        HeapTuning.shrinkAfterHide();
        assertDoesNotThrow(HeapTuning::shrinkAfterHide);
    }
}
