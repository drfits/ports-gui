package com.drfits.ports.portsgui.core;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Parses the human text of {@code port diagnose} into a bounded {@link DiagnosticSummary} (#92).
 * MacPorts has no machine-readable output for diagnose, so matching is line based and
 * deliberately forgiving: warnings, progress lines and unknown text are skipped or counted, never
 * thrown, and one malformed row never discards the rest of the run.
 *
 * <pre>
 * Checking for Xcode Command Line Tools... [SUCCESS]
 * Warning: couldn't find file '...' for port 'openldap'. Please deactivate and reactivate ...
 * </pre>
 *
 * No raw line is retained, no process is started, no file is read and nothing touches JavaFX.
 */
public final class DiagnosticSummaryParser {

    private static final int MAX_NAME_LENGTH = 128;
    private static final Pattern CHECK_OK = Pattern.compile(
            "(?i)^checking for .+\\.\\.\\.\\s*\\[success]\\s*$");
    private static final Pattern CHECK_FAILED = Pattern.compile(
            "(?i)^checking for .+\\.\\.\\.\\s*\\[failed]\\s*$");
    private static final Pattern WARNING = Pattern.compile("(?i)^warning:");
    private static final Pattern ERROR = Pattern.compile("(?i)^error:");
    private static final Pattern PORT_NAME = Pattern.compile(
            "(?i)(?:for )?port '([a-z0-9+_.-]{1," + MAX_NAME_LENGTH + "})'");
    private static final Pattern MISSING_FILE = Pattern.compile(
            "(?i)couldn't find file|file not found|missing file");
    private static final Pattern PERMISSION = Pattern.compile(
            "(?i)insufficient privileges|permission denied|operation not permitted|not authorized");

    private DiagnosticSummaryParser() {
    }

    /** Never throws; null or empty input yields an honest {@code EMPTY} summary. */
    public static DiagnosticSummary parse(List<String> lines) {
        Scan scan = new Scan();
        if (lines != null) {
            for (String line : lines) {
                scan.accept(line);
            }
        }
        return scan.summary();
    }

    private static final class Scan {

        private final Set<String> ports = new LinkedHashSet<>();
        private int warnings;
        private int brokenLinks;
        private int successes;
        private boolean broken;
        private boolean permission;
        private boolean reactivate;
        private boolean truncated;
        private boolean sawContent;

        void accept(String line) {
            if (line == null) {
                return;
            }
            String text = line.strip();
            if (text.isEmpty()) {
                return;
            }
            sawContent = true;
            diagnose(text);
        }

        private void diagnose(String text) {
            if (CHECK_OK.matcher(text).matches()) {
                successes++;
                return;
            }
            if (CHECK_FAILED.matcher(text).matches()) {
                warnings++;
                return;
            }
            if (!WARNING.matcher(text).find() && !ERROR.matcher(text).find()) {
                return;
            }
            warnings++;
            if (PERMISSION.matcher(text).find()) {
                permission = true;
            }
            if (MISSING_FILE.matcher(text).find()) {
                brokenLinks++;
                broken = true;
                reactivate = true;
            }
            addPorts(text);
        }

        private void addPorts(String text) {
            var matcher = PORT_NAME.matcher(text);
            while (matcher.find()) {
                addPort(matcher.group(1));
            }
        }

        private void addPort(String name) {
            if (name == null || name.isBlank() || name.length() > MAX_NAME_LENGTH
                    || name.indexOf('/') >= 0) {
                return;
            }
            if (ports.contains(name)) {
                return;
            }
            if (ports.size() >= DiagnosticSummary.MAX_PORTS) {
                truncated = true;
                return;
            }
            ports.add(name);
        }

        private DiagnosticSummary summary() {
            DiagnosticSummary.Status status;
            if (permission) {
                status = DiagnosticSummary.Status.PERMISSION_DENIED;
            } else if (broken || brokenLinks > 0) {
                status = DiagnosticSummary.Status.BROKEN;
            } else if (warnings > 0) {
                status = DiagnosticSummary.Status.WARNINGS;
            } else if (successes > 0) {
                status = DiagnosticSummary.Status.HEALTHY;
            } else if (sawContent) {
                status = DiagnosticSummary.Status.UNKNOWN;
            } else {
                status = DiagnosticSummary.Status.EMPTY;
            }
            DiagnosticSummary.RepairHint hint;
            if (permission) {
                hint = DiagnosticSummary.RepairHint.PRIVILEGES;
            } else if (reactivate) {
                hint = DiagnosticSummary.RepairHint.REACTIVATE;
            } else {
                hint = DiagnosticSummary.RepairHint.NONE;
            }
            return new DiagnosticSummary(status, warnings, brokenLinks, List.copyOf(ports),
                    truncated, hint);
        }
    }
}
