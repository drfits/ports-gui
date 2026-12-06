package com.drfits.ports.portsgui.config;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Bounded snapshot of the last Guard diagnostic run. Stored by {@link SettingsService} and read
 * at startup without running any CLI command; rendering belongs to the Guard view.
 */
public record GuardRun(Instant timestamp, boolean healthy, int brokenLinks,
                       List<String> affectedPorts) {

    /** Hard cap on affected port names, so a broken tree can never grow the preference. */
    public static final int MAX_PORTS = 20;
    private static final int MAX_PORT_LENGTH = 64;

    public GuardRun {
        Objects.requireNonNull(timestamp, "timestamp");
        brokenLinks = Math.max(0, brokenLinks);
        affectedPorts = bounded(affectedPorts);
    }

    private static List<String> bounded(List<String> ports) {
        if (ports == null || ports.isEmpty()) {
            return List.of();
        }
        List<String> copy = new ArrayList<>(Math.min(ports.size(), MAX_PORTS));
        for (String port : ports) {
            if (port == null || port.isBlank()) {
                continue;
            }
            String value = port.strip();
            copy.add(value.length() <= MAX_PORT_LENGTH
                    ? value
                    : value.substring(0, MAX_PORT_LENGTH));
            if (copy.size() == MAX_PORTS) {
                break;
            }
        }
        return List.copyOf(copy);
    }
}
