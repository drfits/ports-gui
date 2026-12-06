package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Optional;

/**
 * Parses {@code port installed} output. Lines look like:
 *
 * <pre>
 *   aom @3.15.1_0
 *   aom @3.15.3_0 (active)
 *   python314 @3.14.0_1+universal (active)
 * </pre>
 *
 * Unknown or malformed lines are skipped instead of failing the whole list.
 */
public final class InstalledPortsParser {

    private InstalledPortsParser() {
    }

    public static List<PortEntry> parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        return lines.stream()
                .map(InstalledPortsParser::parseLine)
                .flatMap(Optional::stream)
                .toList();
    }

    static Optional<PortEntry> parseLine(String line) {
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
        if (!rest.startsWith("@")) {
            return Optional.empty();
        }
        boolean active = rest.endsWith("(active)");
        String withoutFlag = active ? rest.substring(0, rest.length() - "(active)".length()).strip() : rest;
        String version = withoutFlag.substring(1).strip();
        if (name.isBlank() || version.isBlank() || version.contains(" ")) {
            return Optional.empty();
        }
        try {
            return Optional.of(new PortEntry(name, version, active));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
