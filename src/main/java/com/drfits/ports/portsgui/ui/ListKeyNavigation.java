package com.drfits.ports.portsgui.ui;

import javafx.scene.input.KeyCode;

/**
 * Pure index mapping for list keyboard navigation (#89). Shared by the Installed table and the
 * Search results so both lists clamp at the ends and treat a missing selection the same way.
 * No state, no toolkit: the FX-thread callers own selection and scrolling.
 */
public final class ListKeyNavigation {

    private ListKeyNavigation() {
    }

    /**
     * Target row for a navigation key, or {@code -1} when the key is not navigation or the list is
     * empty. A missing selection maps {@code Up} to the last row and {@code Down}/{@code Home} to
     * the first, matching native list behaviour; indexes are clamped to the current size.
     */
    public static int target(int selected, int size, KeyCode code) {
        if (size <= 0 || code == null) {
            return -1;
        }
        int last = size - 1;
        int current = selected < 0 ? -1 : Math.min(selected, last);
        return switch (code) {
            case HOME -> 0;
            case END -> last;
            case DOWN -> current < 0 ? 0 : Math.min(last, current + 1);
            case UP -> current < 0 ? last : Math.max(0, current - 1);
            default -> -1;
        };
    }
}
