package com.drfits.ports.portsgui.ui;

import javafx.stage.Window;

import java.util.Objects;

/**
 * Window geometry captured before the window hides, re-applied when it is reopened. Malformed values
 * (a stage that never painted, a platform that reports {@code NaN}) are ignored instead of crashing.
 * FX thread only.
 */
public record WindowBounds(double x, double y, double width, double height) {

    /** Captures the current geometry of a shown window. */
    public static WindowBounds of(Window window) {
        Objects.requireNonNull(window, "window");
        return new WindowBounds(window.getX(), window.getY(), window.getWidth(), window.getHeight());
    }

    /** Restores this geometry, or leaves the window untouched when the record is not usable. */
    public void applyTo(Window window) {
        Objects.requireNonNull(window, "window");
        if (!usable()) {
            return;
        }
        window.setX(x);
        window.setY(y);
        window.setWidth(width);
        window.setHeight(height);
    }

    private boolean usable() {
        return Double.isFinite(x) && Double.isFinite(y)
                && Double.isFinite(width) && Double.isFinite(height)
                && width > 0 && height > 0;
    }
}
