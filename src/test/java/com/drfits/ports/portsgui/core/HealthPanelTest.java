package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Health section state mapping (#126): section verdict and true magnitude per diagnose result. */
class HealthPanelTest {

    @Test
    void runningPanelShowsTheRunningStateWithoutACount() {
        HealthPanel panel = HealthPanel.started();

        assertTrue(panel.running());
        assertEquals("diagnostics.source.diagnose", panel.titleKey());
        assertEquals(HealthPanel.SectionState.RUNNING, panel.sectionState());
        assertEquals(0, panel.sectionCount());
        assertTrue(panel.affectedPorts().isEmpty());
    }

    @Test
    void healthyResultIsHealthy() {
        HealthPanel panel = HealthPanel.of(summary(DiagnosticSummary.Status.HEALTHY,
                0, 0, List.of()));

        assertEquals(HealthPanel.SectionState.HEALTHY, panel.sectionState());
        assertEquals(0, panel.sectionCount());
    }

    @Test
    void warningsCarryTheWarningCount() {
        HealthPanel panel = HealthPanel.of(summary(DiagnosticSummary.Status.WARNINGS,
                3, 0, List.of("openldap")));

        assertEquals(HealthPanel.SectionState.WARNINGS, panel.sectionState());
        assertEquals(3, panel.sectionCount());
        assertEquals(List.of("openldap"), panel.affectedPorts());
    }

    @Test
    void brokenLinksCarryTheLinkCountAndPorts() {
        HealthPanel panel = HealthPanel.of(summary(DiagnosticSummary.Status.BROKEN,
                2, 4, List.of("git", "zlib")));

        assertEquals(HealthPanel.SectionState.BROKEN, panel.sectionState());
        assertEquals(4, panel.sectionCount());
        assertEquals(List.of("git", "zlib"), panel.affectedPorts());
        assertFalse(panel.portsTruncated());
    }

    @Test
    void permissionEmptyAndUnknownStayUnknown() {
        assertEquals(HealthPanel.SectionState.UNKNOWN,
                HealthPanel.of(summary(DiagnosticSummary.Status.PERMISSION_DENIED, 1, 0,
                        List.of())).sectionState());
        assertEquals(HealthPanel.SectionState.UNKNOWN,
                HealthPanel.of(summary(DiagnosticSummary.Status.EMPTY, 0, 0,
                        List.of())).sectionState());
        assertEquals(HealthPanel.SectionState.UNKNOWN,
                HealthPanel.of(summary(DiagnosticSummary.Status.UNKNOWN, 0, 0,
                        List.of())).sectionState());
    }

    @Test
    void failedPanelIsFailed() {
        HealthPanel panel = HealthPanel.failed();

        assertEquals(HealthPanel.Phase.FAILED, panel.phase());
        assertEquals(HealthPanel.SectionState.FAILED, panel.sectionState());
        assertEquals(0, panel.sectionCount());
    }

    private static DiagnosticSummary summary(DiagnosticSummary.Status status, int warnings,
                                             int brokenLinks, List<String> ports) {
        return new DiagnosticSummary(status, warnings, brokenLinks, ports, false,
                DiagnosticSummary.RepairHint.NONE);
    }
}
