package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.PortEntry;

import java.time.Instant;
import java.util.Objects;

/**
 * One table row: the installed entry plus the newer version MacPorts reports, when any.
 * Presentation helpers live here so the controller stays binding-only and the rules are unit tested.
 *
 * <p>{@code installedAt} is the archive modification time resolved off the FX thread, or
 * {@code null} when the build has no readable archive; callers render the localized unknown value.
 */
public record PortRow(PortEntry port, String latestVersion, Instant installedAt) {

    private static final String DOT_ACTIVE_UPDATE = "#FF9F0A";
    private static final String DOT_ACTIVE_CURRENT = "#28CD41";
    private static final String DOT_INACTIVE = "#8E8E93";

    public PortRow {
        Objects.requireNonNull(port, "port");
    }

    /** Source-compatible constructor for callers that do not resolve an installation date. */
    public PortRow(PortEntry port, String latestVersion) {
        this(port, latestVersion, null);
    }

    public String name() {
        return port.name();
    }

    /** Lookup key shared with the outdated map and the prefetch set: {@code name@baseVersion}. */
    public String key() {
        return name() + "@" + port().baseVersion();
    }

    public boolean active() {
        return port.active();
    }

    public boolean outdated() {
        return latestVersion != null && !latestVersion.isBlank();
    }

    /** Installed version, or {@code installed → latest} when an update is waiting. */
    public String versionLabel() {
        return outdated() ? port.baseVersion() + " → " + latestVersion : port.baseVersion();
    }

    /** Short state label for the inspector badge. */
    public String statusLabel() {
        return statusLabel(Messages.english());
    }

    /** Localized short state label for the inspector badge. */
    public String statusLabel(Messages messages) {
        if (outdated()) {
            return messages.t("ports.status.outdated");
        }
        return active() ? messages.t("ports.status.active") : messages.t("ports.status.inactive");
    }

    /** {@code +nonfree+gpl3} or an empty string. */
    public String variantsLabel() {
        return port.variants();
    }

    /** Status dot colour: orange when an update is available, green when current, gray when inactive. */
    public String dotColor() {
        if (!active()) {
            return DOT_INACTIVE;
        }
        return outdated() ? DOT_ACTIVE_UPDATE : DOT_ACTIVE_CURRENT;
    }

    /** Tooltip for the status dot, stating the exact state. */
    public String dotTooltip() {
        return dotTooltip(Messages.english());
    }

    /** Localized status-dot tooltip; version text stays raw. */
    public String dotTooltip(Messages messages) {
        if (!active()) {
            return messages.t("ports.dot.inactive");
        }
        return outdated()
                ? messages.t("ports.dot.update", port.baseVersion(), latestVersion)
                : messages.t("ports.dot.active");
    }
}
