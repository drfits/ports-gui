package com.drfits.ports.portsgui.ui.tray;

import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.Messages;

/**
 * Immutable menu-bar snapshot. Built on the FX thread from {@code AppState}, read on the
 * tray executor; never mutated in place.
 */
public record TrayModel(String title, String text, TrayStatus status, Labels labels,
                        boolean showLog, Summary summary) {

    static final String TITLE = "Ports GUI";

    public TrayModel {
        title = title == null || title.isBlank() ? TITLE : title;
        text = text == null ? "" : text;
        status = status == null ? TrayStatus.UNAVAILABLE : status;
        labels = labels == null ? Labels.english() : labels;
        summary = summary == null ? Summary.hidden() : summary;
    }

    /** Compatibility constructor for callers and tests that only carry text. */
    public TrayModel(String title, String text, TrayStatus status) {
        this(title, text, status, Labels.english(), false, Summary.hidden());
    }

    /** Compatibility constructor for a menu without the live count block. */
    public TrayModel(String title, String text, TrayStatus status, Labels labels, boolean showLog) {
        this(title, text, status, labels, showLog, Summary.hidden());
    }

    /** Tooltip text; the title alone when there is no status text. */
    public String tooltip() {
        return text.isBlank() ? title : title + " – " + text;
    }

    /** Six menu labels, localized together with the tooltip. */
    public record Labels(String open, String check, String prefetch, String quit, String showLog,
                         String search) {

        public Labels {
            open = blankTo(open, "Open Ports GUI");
            check = blankTo(check, "Check for Updates");
            prefetch = blankTo(prefetch, "Download Updates…");
            quit = blankTo(quit, "Quit Ports GUI");
            showLog = blankTo(showLog, "Show Log");
            search = blankTo(search, "Search Ports…");
        }

        /** Compatibility constructor for a menu without the operation log entry. */
        public Labels(String open, String check, String prefetch, String quit) {
            this(open, check, prefetch, quit, "Show Log", "Search Ports…");
        }

        /** Compatibility constructor for a menu without the search entry. */
        public Labels(String open, String check, String prefetch, String quit, String showLog) {
            this(open, check, prefetch, quit, showLog, "Search Ports…");
        }

        public static Labels english() {
            return new Labels("Open Ports GUI", "Check for Updates",
                    "Download Updates…", "Quit Ports GUI", "Show Log", "Search Ports…");
        }

        public static Labels of(Messages messages) {
            if (messages == null) {
                return english();
            }
            return new Labels(messages.t("tray.open"), messages.t("tray.check"),
                    messages.t("tray.prefetch"), messages.t("tray.quit"),
                    messages.t("tray.showLog"), messages.t("tray.search"));
        }

        private static String blankTo(String value, String fallback) {
            return value == null || value.isBlank() ? fallback : value;
        }
    }

    /**
     * Live count block and action state rendered for the popup menu. Lines are pre-formatted on
     * the FX thread so the adapter never formats text. An empty conflict line hides the item.
     */
    public record Summary(String statusLine, String conflictLine, String updateAllLine,
                          boolean statusVisible, boolean actionsEnabled,
                          boolean updateAllEnabled) {

        public Summary {
            statusLine = statusLine == null ? "" : statusLine;
            conflictLine = conflictLine == null ? "" : conflictLine;
            updateAllLine = updateAllLine == null ? "" : updateAllLine;
        }

        /** No counts yet: every optional item stays hidden and every CLI action stays off. */
        public static Summary hidden() {
            return new Summary("", "", "", false, false, false);
        }

        public boolean conflictVisible() {
            return !conflictLine.isBlank();
        }
    }

    /**
     * Folds the state into one honest line. Order is fixed: a running pre-fetch outranks
     * a refresh, which outranks an unavailable MacPorts, which outranks a failed update
     * check, which outranks the update count.
     */
    public static TrayModel of(boolean prefetching, boolean loading, MacPortsStatus status,
                               boolean updateCheckFailed, int outdatedTotal) {
        return of(prefetching, loading, status, updateCheckFailed, outdatedTotal,
                Messages.english());
    }

    public static TrayModel of(boolean prefetching, boolean loading, MacPortsStatus status,
                               boolean updateCheckFailed, int outdatedTotal, Messages messages) {
        return of(prefetching, loading, status, updateCheckFailed, outdatedTotal, false, "",
                messages);
    }

    /**
     * Same precedence, plus the hidden privileged operation. A hidden operation outranks every
     * other line so the menu bar keeps showing what is still running.
     */
    public static TrayModel of(boolean prefetching, boolean loading, MacPortsStatus status,
                               boolean updateCheckFailed, int outdatedTotal,
                               boolean operationHidden, String operationTitle,
                               Messages messages) {
        return of(prefetching, loading, status, updateCheckFailed, outdatedTotal,
                0, 0, false, operationHidden, operationTitle, messages);
    }

    /**
     * Full snapshot: tooltip line, live counts, conflict count and the hidden-operation entry.
     * {@code countsKnown} is false before the first completed refresh, so no zero is shown for
     * a list that was never read.
     */
    public static TrayModel of(boolean prefetching, boolean loading, MacPortsStatus status,
                               boolean updateCheckFailed, int outdatedTotal, int installedTotal,
                               int conflictCount, boolean countsKnown, boolean operationHidden,
                               String operationTitle, Messages messages) {
        Messages text = messages == null ? Messages.english() : messages;
        Labels labels = Labels.of(text);
        int installed = Math.max(0, installedTotal);
        int outdated = Math.max(0, outdatedTotal);
        int conflicts = Math.max(0, conflictCount);
        Summary summary = summary(installed, outdated, conflicts, countsKnown, loading,
                prefetching, operationHidden, operationTitle, status, updateCheckFailed, text);
        if (operationHidden) {
            String title = operationTitle == null ? "" : operationTitle;
            return new TrayModel(TITLE, text.t("tray.operationRunning", title),
                    TrayStatus.CHECKING, labels, true, summary);
        }
        if (prefetching) {
            return new TrayModel(TITLE, text.t("tray.downloading"), TrayStatus.DOWNLOADING,
                    labels, false, summary);
        }
        if (loading || status instanceof MacPortsStatus.Checking) {
            return new TrayModel(TITLE, text.t("tray.checking"), TrayStatus.CHECKING, labels,
                    false, summary);
        }
        if (status == null || status instanceof MacPortsStatus.NotFound
                || status instanceof MacPortsStatus.Failed) {
            return new TrayModel(TITLE, text.t("tray.unavailable"), TrayStatus.UNAVAILABLE,
                    labels, false, summary);
        }
        if (updateCheckFailed) {
            return new TrayModel(TITLE, text.t("tray.checkFailed"), TrayStatus.UNKNOWN, labels,
                    false, summary);
        }
        if (outdated > 0) {
            return new TrayModel(TITLE, text.t("tray.updatesAvailable", outdated),
                    TrayStatus.UPDATES_AVAILABLE, labels, false, summary);
        }
        return new TrayModel(TITLE, text.t("tray.upToDate"), TrayStatus.UP_TO_DATE, labels, false,
                summary);
    }

    /**
     * Status row, conflict row, update count and the enable flags. The status row names the
     * current state, so it is visible whenever that state has a label; before the first
     * completed refresh it stays hidden. Conflicts need MacPorts and a non-zero count. A
     * failed update check keeps the CLI actions on, because Check is the retry.
     */
    private static Summary summary(int installed, int outdated, int conflicts,
                                   boolean countsKnown, boolean loading, boolean prefetching,
                                   boolean operationHidden, String operationTitle,
                                   MacPortsStatus status, boolean updateCheckFailed,
                                   Messages messages) {
        boolean available = status instanceof MacPortsStatus.Available;
        boolean idle = available && !loading && !prefetching && !operationHidden;
        String statusLine;
        if (operationHidden) {
            statusLine = messages.t("tray.operationRunning",
                    operationTitle == null ? "" : operationTitle);
        } else if (prefetching) {
            statusLine = messages.t("tray.downloading");
        } else if (loading || status instanceof MacPortsStatus.Checking) {
            statusLine = messages.t("tray.checking");
        } else if (!available) {
            statusLine = messages.t("tray.unavailable");
        } else if (updateCheckFailed) {
            statusLine = messages.t("tray.checkFailed");
        } else if (!countsKnown) {
            statusLine = "";
        } else if (outdated > 0) {
            statusLine = messages.t("tray.summary", installed, outdated);
        } else {
            statusLine = messages.t("tray.summaryUpToDate", installed);
        }
        String conflictLine = available && conflicts > 0
                ? messages.t("tray.conflicts", conflicts) : "";
        boolean actionsEnabled = idle && (countsKnown || updateCheckFailed);
        boolean updateAllEnabled = actionsEnabled && !updateCheckFailed && outdated > 0;
        return new Summary(statusLine, conflictLine, messages.t("ports.updateAllCount", outdated),
                !statusLine.isBlank(), actionsEnabled, updateAllEnabled);
    }
}
