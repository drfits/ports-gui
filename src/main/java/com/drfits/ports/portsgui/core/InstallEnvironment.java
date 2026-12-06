package com.drfits.ports.portsgui.core;

import java.util.Properties;

/**
 * Host facts shown in the install banner. Values come from system properties so the class stays
 * testable without a real Mac, and the architecture is normalized to the labels MacPorts uses.
 */
public record InstallEnvironment(String osVersion, String arch) {

    public InstallEnvironment {
        osVersion = osVersion == null ? "" : osVersion.strip();
        arch = normalizeArch(arch);
    }

    public static InstallEnvironment capture() {
        return capture(System.getProperties());
    }

    public static InstallEnvironment capture(Properties properties) {
        if (properties == null) {
            return new InstallEnvironment("", "");
        }
        return new InstallEnvironment(
                properties.getProperty("os.version", ""),
                properties.getProperty("os.arch", ""));
    }

    /** {@code aarch64}/{@code arm64} become {@code arm64}; other values pass through. */
    public static String normalizeArch(String arch) {
        if (arch == null || arch.isBlank()) {
            return "";
        }
        String value = arch.strip().toLowerCase(java.util.Locale.ROOT);
        return switch (value) {
            case "aarch64", "arm64" -> "arm64";
            case "x86_64", "amd64" -> "x86_64";
            default -> value;
        };
    }
}
