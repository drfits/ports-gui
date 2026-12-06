package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Bounded, locale-independent result of one read-only {@code port diagnose} health check (#92).
 * The parser fills it from diagnose text; nothing here owns raw output, starts a process or
 * touches the FX thread. Counts and port names are capped so a corrupt or hostile run can never
 * grow Guard state without limit, and every enum exposes the message key the UI resolves instead
 * of embedding English text in core.
 */
public record DiagnosticSummary(Status status, int warnings, int brokenLinks,
                                List<String> affectedPorts, boolean truncated,
                                RepairHint repairHint) {

    /** Hard cap on retained port names; the declared count still reflects the whole run. */
    public static final int MAX_PORTS = 50;
    /** Hard cap for every counter, mirroring the Guard badge clamp. */
    public static final int MAX_COUNT = 9_999;

    public enum Status {
        HEALTHY("diagnostics.status.healthy"),
        WARNINGS("diagnostics.status.warnings"),
        BROKEN("diagnostics.status.broken"),
        PERMISSION_DENIED("diagnostics.status.permission"),
        EMPTY("diagnostics.status.empty"),
        UNKNOWN("diagnostics.status.unknown");

        private final String messageKey;

        Status(String messageKey) {
            this.messageKey = messageKey;
        }

        public String messageKey() {
            return messageKey;
        }
    }

    /** Suggested repair, derived from the failure kind; {@link #NONE} has no message key. */
    public enum RepairHint {
        NONE(""),
        REACTIVATE("diagnostics.hint.reactivate"),
        PRIVILEGES("diagnostics.hint.privileges");

        private final String messageKey;

        RepairHint(String messageKey) {
            this.messageKey = messageKey;
        }

        public String messageKey() {
            return messageKey;
        }
    }

    public DiagnosticSummary {
        Objects.requireNonNull(status, "status");
        warnings = clamp(warnings);
        brokenLinks = clamp(brokenLinks);
        affectedPorts = bounded(affectedPorts);
        repairHint = repairHint == null ? RepairHint.NONE : repairHint;
    }

    /** True only for a genuinely clean run; empty and unrecognised output are never healthy. */
    public boolean healthy() {
        return status == Status.HEALTHY;
    }

    /** Message key for the summary line; the UI resolves it in the current locale. */
    public String messageKey() {
        return status.messageKey();
    }

    /** Repair hint key, or an empty string when no repair is suggested. */
    public String repairMessageKey() {
        return repairHint.messageKey();
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(MAX_COUNT, value));
    }

    private static List<String> bounded(List<String> ports) {
        if (ports == null || ports.isEmpty()) {
            return List.of();
        }
        List<String> copy = new ArrayList<>(Math.min(MAX_PORTS, ports.size()));
        for (String port : ports) {
            if (copy.size() >= MAX_PORTS) {
                break;
            }
            if (port != null && !port.isBlank() && !copy.contains(port)) {
                copy.add(port);
            }
        }
        return List.copyOf(copy);
    }
}
