package com.drfits.ports.portsgui.ui.ports;

/**
 * Compact-mode decision for the Installed toolbar (#109). Pure arithmetic so the hysteresis is
 * testable without a toolkit: the three update actions keep their icon + text layout only while
 * their measured expanded widths fit the row, and they return to text only after the row has
 * regained a slack margin, which prevents a per-pixel flicker at the breakpoint.
 */
public final class ToolbarFitPolicy {

    /** Extra width the row must regain before the text labels come back. */
    public static final double EXIT_SLACK = 28;

    private ToolbarFitPolicy() {
    }

    /**
     * @param requiredWidth sum of the three expanded (icon + text) widths
     * @param availableWidth width left for them after the other toolbar children and gaps
     * @param compact whether icon-only mode is currently applied
     * @param slack hysteresis margin used when leaving compact mode
     * @return {@code true} for icon-only mode
     */
    public static boolean compact(double requiredWidth, double availableWidth, boolean compact,
                                  double slack) {
        double margin = Math.max(0, slack);
        return compact
                ? availableWidth < requiredWidth + margin
                : availableWidth < requiredWidth;
    }
}
