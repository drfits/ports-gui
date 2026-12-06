package com.drfits.ports.portsgui.core;

/**
 * Signals that the MacPorts tree exists but its disk usage cannot be measured, so the caller must
 * show an unknown state ({@code –}) instead of {@code 0 B}.
 */
public final class DiskUsageUnavailableException extends RuntimeException {

    public DiskUsageUnavailableException(String message) {
        super(message);
    }

    public DiskUsageUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
