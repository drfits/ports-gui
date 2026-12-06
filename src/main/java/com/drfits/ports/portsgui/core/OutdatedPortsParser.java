package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Optional;

/**
 * Parses {@code port outdated} output. Lines look like:
 *
 * <pre>
 *   expat                    2.10.0_0 < 2.11.0_0
 *   py314-meson              1.12.1_0 < 1.12.1_1
 * </pre>
 *
 * Malformed lines are skipped instead of failing the whole list.
 */
public final class OutdatedPortsParser {

    private OutdatedPortsParser() {
    }

    public static List<OutdatedPort> parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        return lines.stream()
                .map(OutdatedPortsParser::parseLine)
                .flatMap(Optional::stream)
                .toList();
    }

    static Optional<OutdatedPort> parseLine(String line) {
        if (line == null || line.isBlank()) {
            return Optional.empty();
        }
        String text = line.strip();
        int space = text.indexOf(' ');
        if (space <= 0) {
            return Optional.empty();
        }
        String name = text.substring(0, space);
        String rest = text.substring(space + 1).strip();
        int less = rest.indexOf('<');
        if (less < 0) {
            return Optional.empty();
        }
        String installed = rest.substring(0, less).strip();
        String latest = rest.substring(less + 1).strip();
        if (name.isBlank() || installed.isBlank() || latest.isBlank()
                || installed.contains(" ") || latest.contains(" ")
                || name.contains("/")) {
            return Optional.empty();
        }
        return Optional.of(new OutdatedPort(name, installed, latest));
    }
}
