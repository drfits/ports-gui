package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Objects;

/**
 * Pure presentation model for the Guard Health checks section (#80, #126). Maps a running,
 * finished or failed diagnose to a section state and count; nothing here touches JavaFX, processes
 * or files, so the mapping is unit-testable without a toolkit.
 */
public record HealthPanel(Phase phase, DiagnosticSummary summary) {

    /** Hard cap on lines shown in the inline output area. */
    public static final int MAX_DISPLAY_LINES = 1_000;

    public enum Phase {
        RUNNING,
        RESULT,
        FAILED
    }

    /** Section-owned verdict; colour is secondary to the symbol and text rendered beside it. */
    public enum SectionState {
        RUNNING,
        HEALTHY,
        WARNINGS,
        BROKEN,
        FAILED,
        UNKNOWN
    }

    public HealthPanel {
        phase = phase == null ? Phase.FAILED : phase;
        if (phase == Phase.RESULT && summary == null) {
            phase = Phase.FAILED;
        }
    }

    public static HealthPanel started() {
        return new HealthPanel(Phase.RUNNING, null);
    }

    public static HealthPanel of(DiagnosticSummary summary) {
        Objects.requireNonNull(summary, "summary");
        return new HealthPanel(Phase.RESULT, summary);
    }

    public static HealthPanel failed() {
        return new HealthPanel(Phase.FAILED, null);
    }

    public boolean running() {
        return phase == Phase.RUNNING;
    }

    /** Panel title: the localized command name. */
    public String titleKey() {
        return "diagnostics.source.diagnose";
    }

    /** Section header state; permission, empty and unrecognised output stay honestly unknown. */
    public SectionState sectionState() {
        return switch (phase) {
            case RUNNING -> SectionState.RUNNING;
            case FAILED -> SectionState.FAILED;
            case RESULT -> switch (summary.status()) {
                case HEALTHY -> SectionState.HEALTHY;
                case WARNINGS -> SectionState.WARNINGS;
                case BROKEN -> SectionState.BROKEN;
                case PERMISSION_DENIED, EMPTY, UNKNOWN -> SectionState.UNKNOWN;
            };
        };
    }

    /** True magnitude for the section state: warnings count or broken-link count. */
    public int sectionCount() {
        if (phase != Phase.RESULT) {
            return 0;
        }
        return switch (summary.status()) {
            case WARNINGS -> summary.warnings();
            case BROKEN -> summary.brokenLinks();
            default -> 0;
        };
    }

    public List<String> affectedPorts() {
        return phase == Phase.RESULT ? summary.affectedPorts() : List.of();
    }

    public boolean portsTruncated() {
        return phase == Phase.RESULT && summary.truncated();
    }
}
