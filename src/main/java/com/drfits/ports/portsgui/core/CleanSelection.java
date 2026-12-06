package com.drfits.ports.portsgui.core;

/**
 * What the Clean dialog has selected, independent of JavaFX: the three cards map one-to-one to the
 * booleans. MacPorts {@code -N reclaim} removes inactive builds and distfiles in one atomic run, so
 * either reclaim card means reclaim; leaves are a separate {@code -N uninstall leaves} step that
 * only runs when the leaf card is checked. Totals come from the in-memory section sizes, never a
 * rescan.
 */
public record CleanSelection(boolean inactiveBuilds, boolean distfiles, boolean leaves) {

    /** True when at least one card is checked; the confirm action needs a non-empty selection. */
    public boolean anySelected() {
        return inactiveBuilds || distfiles || leaves;
    }

    /** {@code port -N reclaim} is atomic, so it is requested once for either reclaim card. */
    public boolean reclaim() {
        return inactiveBuilds || distfiles;
    }

    /** Sum of the checked sections; unchecked sections contribute nothing. */
    public long totalBytes(long inactiveArchiveBytes, long distfilesBytes, long leavesBytes) {
        long total = 0;
        if (inactiveBuilds) {
            total += Math.max(0, inactiveArchiveBytes);
        }
        if (distfiles) {
            total += Math.max(0, distfilesBytes);
        }
        if (leaves) {
            total += Math.max(0, leavesBytes);
        }
        return total;
    }
}
