package com.drfits.ports.portsgui.ui;

/**
 * Scene-width breakpoints for the responsive shell (#94). The scene width is the window content
 * width, so the acceptance sizes (1000, 760, 600) map to wide, compact and narrow without a hard
 * window minimum. Pure arithmetic: no toolkit needed to test the table.
 */
public enum LayoutBreakpoint {

    NARROW,
    COMPACT,
    WIDE;

    /** Below this scene width the sidebar auto-hides and the Installed view sheds Status. */
    public static final double COMPACT_MIN_WIDTH = 720;
    /** At or above this scene width the Installed view keeps every column and the inspector pane. */
    public static final double WIDE_MIN_WIDTH = 900;

    public static LayoutBreakpoint of(double sceneWidth) {
        if (sceneWidth >= WIDE_MIN_WIDTH) {
            return WIDE;
        }
        if (sceneWidth >= COMPACT_MIN_WIDTH) {
            return COMPACT;
        }
        return NARROW;
    }

    /** True for compact and narrow: the inspector collapses to the #62 rail. */
    public boolean collapsed() {
        return this != WIDE;
    }
}
