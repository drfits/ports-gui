package com.drfits.ports.portsgui.core;

import java.nio.file.Path;
import java.util.Optional;

/**
 * The resolved MacPorts installation (#8): what the locator detected, what the user configured
 * and what is actually used. Resolution is filesystem-only – a runnable override wins, any other
 * override falls back to detection so a bad preference can never block the app. Runtime
 * {@code --version} validation belongs to the Settings card, not startup.
 */
public record MacPortsInstallation(Optional<Path> detected, Optional<Path> configured,
                                   Optional<Path> effective) {

    public MacPortsInstallation {
        detected = detected == null ? Optional.empty() : detected;
        configured = configured == null ? Optional.empty() : configured;
        effective = effective == null ? Optional.empty() : effective;
    }

    public static MacPortsInstallation none() {
        return new MacPortsInstallation(Optional.empty(), Optional.empty(), Optional.empty());
    }

    public static MacPortsInstallation resolve(Optional<Path> detected, String rawOverride) {
        Optional<Path> configured = PortExecutables.configured(rawOverride);
        Optional<Path> effective = configured
                .filter(PortExecutables::isRunnableFile)
                .or(() -> detected);
        return new MacPortsInstallation(detected, configured, effective);
    }

    /** True when the user configured a path that startup did not use. */
    public boolean overrideRejected() {
        return configured.isPresent() && !configured.equals(effective);
    }
}
