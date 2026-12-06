package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Extracts the version from {@code port version}. The command prints
 * {@code Version: 2.12.7}; with {@code -q} some releases print the bare
 * {@code 2.12.7} instead, so both shapes are accepted.
 */
public final class MacPortsVersion {

    private static final String PREFIX = "Version:";
    private static final Pattern BARE_VERSION = Pattern.compile("[0-9][0-9A-Za-z._+-]*\\.[0-9A-Za-z._+-]+");

    private MacPortsVersion() {
    }

    public static Optional<String> parse(List<String> lines) {
        if (lines == null) {
            return Optional.empty();
        }
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            String text = line.strip();
            if (text.startsWith(PREFIX)) {
                Optional<String> version = accept(text.substring(PREFIX.length()).strip());
                if (version.isPresent()) {
                    return version;
                }
                continue;
            }
            Optional<String> bare = accept(text);
            if (bare.isPresent()) {
                return bare;
            }
        }
        return Optional.empty();
    }

    public static Optional<String> parse(String stdout) {
        return stdout == null ? Optional.empty() : parse(stdout.lines().toList());
    }

    private static Optional<String> accept(String candidate) {
        if (candidate.isEmpty() || candidate.indexOf(' ') >= 0) {
            return Optional.empty();
        }
        return BARE_VERSION.matcher(candidate).matches() ? Optional.of(candidate) : Optional.empty();
    }
}
