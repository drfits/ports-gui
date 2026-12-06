package com.drfits.ports.portsgui.core;

/**
 * One inactive installed build that {@code port reclaim} may remove. JavaFX-free so the preview
 * text can be unit tested without JavaFX.
 */
public record InactiveBuild(String port, String version, long bytes) {

    public InactiveBuild {
        if (port == null || port.isBlank()) {
            throw new IllegalArgumentException("port must not be blank");
        }
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("version must not be blank");
        }
        if (bytes < 0) {
            throw new IllegalArgumentException("bytes must not be negative");
        }
    }
}
