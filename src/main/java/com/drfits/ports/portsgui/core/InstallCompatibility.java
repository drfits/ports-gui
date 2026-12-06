package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Locale;

/**
 * Whether the port's {@code platforms} metadata matches the host. Missing metadata is unknown,
 * never a fake success: the UI hides the chip instead of claiming compatibility it cannot prove.
 */
public record InstallCompatibility(boolean known, boolean compatible) {

    public static InstallCompatibility analyze(List<String> platforms, OsPlatform platform) {
        if (platforms == null || platforms.isEmpty()) {
            return new InstallCompatibility(false, false);
        }
        OsPlatform host = platform == null ? OsPlatform.detect() : platform;
        for (String value : platforms) {
            if (value == null) {
                continue;
            }
            String token = value.strip().toLowerCase(Locale.ROOT);
            if (token.isEmpty()) {
                continue;
            }
            if (host == OsPlatform.MAC && token.equals("darwin")) {
                return new InstallCompatibility(true, true);
            }
            if (host == OsPlatform.LINUX && (token.equals("linux") || token.equals("freebsd"))) {
                return new InstallCompatibility(true, true);
            }
            if (host == OsPlatform.WINDOWS && token.equals("windows")) {
                return new InstallCompatibility(true, true);
            }
        }
        return new InstallCompatibility(true, false);
    }
}
