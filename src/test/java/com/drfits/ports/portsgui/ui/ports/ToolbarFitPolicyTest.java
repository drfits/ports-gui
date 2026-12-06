package com.drfits.ports.portsgui.ui.ports;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Adaptive toolbar hysteresis (#109): pure arithmetic, no toolkit. */
class ToolbarFitPolicyTest {

    private static final double REQUIRED = 420;
    private static final double EXIT = ToolbarFitPolicy.EXIT_SLACK;

    @Test
    void expandedLabelsStayWhileTheyFit() {
        assertFalse(ToolbarFitPolicy.compact(REQUIRED, 520, false, EXIT));
        assertFalse(ToolbarFitPolicy.compact(REQUIRED, REQUIRED, false, EXIT),
                "exact fit is still text mode");
    }

    @Test
    void tightRowSwitchesToIcons() {
        assertTrue(ToolbarFitPolicy.compact(REQUIRED, 419.5, false, EXIT));
        assertTrue(ToolbarFitPolicy.compact(REQUIRED, 300, false, EXIT));
    }

    @Test
    void compactModeHoldsInsideTheHysteresisBand() {
        assertTrue(ToolbarFitPolicy.compact(REQUIRED, REQUIRED + EXIT - 1, true, EXIT),
                "gaining less than the slack keeps icon-only mode");
        assertTrue(ToolbarFitPolicy.compact(REQUIRED, REQUIRED, true, EXIT),
                "the exact required width is not enough to restore text");
    }

    @Test
    void compactModeReleasesOnceTheSlackIsAvailable() {
        assertFalse(ToolbarFitPolicy.compact(REQUIRED, REQUIRED + EXIT, true, EXIT));
        assertFalse(ToolbarFitPolicy.compact(REQUIRED, 900, true, EXIT));
    }

    @Test
    void labelsGrowingWhileCompactStayCompactAndShrinkingRestoresOnlyWithSlack() {
        double grown = REQUIRED + 60;
        assertTrue(ToolbarFitPolicy.compact(grown, REQUIRED + EXIT, true, EXIT),
                "a longer label inside the slack band keeps icons");
        double shrunk = REQUIRED - 40;
        assertFalse(ToolbarFitPolicy.compact(shrunk, REQUIRED + 1, true, EXIT),
                "shrinking the labels restores text as soon as the slack is met");
    }

    @Test
    void negativeSlackIsTreatedAsZero() {
        assertFalse(ToolbarFitPolicy.compact(REQUIRED, REQUIRED, true, -50));
        assertTrue(ToolbarFitPolicy.compact(REQUIRED, REQUIRED - 1, true, -50));
    }
}
