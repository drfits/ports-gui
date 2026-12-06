package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Turns the gateway's {@code name@installedVersion -> latestVersion} outdated map back into
 * ordered rows for the Updates view. Pure Java with no UI dependency, bounded, and malformed
 * keys are skipped.
 */
public final class OutdatedPorts {

    /** Hard cap shared by every list the UI renders. */
    public static final int MAX_ROWS = 20_000;

    private OutdatedPorts() {
    }

    public static List<OutdatedPort> fromUpdates(Map<String, String> updates) {
        if (updates == null || updates.isEmpty()) {
            return List.of();
        }
        List<OutdatedPort> rows = new ArrayList<>();
        for (Map.Entry<String, String> entry : updates.entrySet()) {
            if (rows.size() >= MAX_ROWS) {
                break;
            }
            String key = entry.getKey();
            String latest = entry.getValue();
            if (key == null || latest == null || latest.isBlank()) {
                continue;
            }
            int at = key.indexOf('@');
            if (at <= 0) {
                continue;
            }
            String name = key.substring(0, at);
            String installed = key.substring(at + 1);
            if (name.isBlank() || installed.isBlank()) {
                continue;
            }
            rows.add(new OutdatedPort(name, installed, latest.strip()));
        }
        rows.sort(Comparator.comparing(OutdatedPort::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(OutdatedPort::name)
                .thenComparing(OutdatedPort::installed, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(rows);
    }
}
