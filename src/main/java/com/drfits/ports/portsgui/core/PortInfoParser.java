package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Parses {@code port -q info --homepage --description <name>}. Quiet mode prints positional
 * values, not labelled lines:
 *
 * <pre>
 * https://www.zlib.net/
 * zlib lossless data-compression library
 * </pre>
 *
 * The first {@code http://} or {@code https://} line is the homepage; every other non-blank
 * line is joined into the description. Warning lines are ignored.
 */
public final class PortInfoParser {

    private static final Pattern WARNING = Pattern.compile("^(?:Warning|Error)\\s*:", Pattern.CASE_INSENSITIVE);
    /** Maximum stored license length; MacPorts licenses are short identifiers. */
    private static final int MAX_LICENSE = 120;

    private PortInfoParser() {
    }

    public static PortInfo parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return new PortInfo("", "");
        }
        String homepage = "";
        List<String> description = new ArrayList<>();
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            String text = line.strip();
            if (WARNING.matcher(text).find()) {
                continue;
            }
            if (homepage.isEmpty() && isUrl(text)) {
                homepage = text;
            } else {
                description.add(text);
            }
        }
        return new PortInfo(homepage, String.join(" ", description));
    }

    private static boolean isUrl(String text) {
        return text.startsWith("http://") || text.startsWith("https://");
    }

    /**
     * Parses {@code port -q info --long_description <name>}: quiet mode prints the value itself,
     * which spans several lines and contains blank lines between paragraphs. Lines are kept as
     * written (stripped); warning lines are dropped and blank lines survive so the record can
     * preserve paragraph breaks before it caps the text. No usable line yields an empty string.
     */
    public static String parseLongDescription(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        List<String> kept = new ArrayList<>();
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            String text = line.strip();
            if (!text.isEmpty() && WARNING.matcher(text).find()) {
                continue;
            }
            kept.add(text);
        }
        return String.join("\n", kept).strip();
    }

    /**
     * Parses {@code port -q info --maintainers <name>}: quiet mode prints the handles as one
     * comma-separated line, possibly preceded by warnings. Values are deduplicated and capped;
     * no usable line yields an empty list.
     */
    public static List<String> parseMaintainers(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            String text = line.strip();
            if (WARNING.matcher(text).find()) {
                continue;
            }
            List<String> values = new ArrayList<>();
            for (String part : text.split(",")) {
                String value = part == null ? "" : part.strip();
                if (value.isEmpty() || values.contains(value)) {
                    continue;
                }
                values.add(value);
                if (values.size() >= PortInfo.MAX_MAINTAINERS) {
                    break;
                }
            }
            return List.copyOf(values);
        }
        return List.of();
    }

    /**
     * Parses {@code port -q info --license <name>}: quiet mode prints the bare license value,
     * possibly preceded by warnings. The first usable line wins; no line yields an empty string.
     */
    public static String parseLicense(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            String text = line.strip();
            if (WARNING.matcher(text).find()) {
                continue;
            }
            return text.length() > MAX_LICENSE ? text.substring(0, MAX_LICENSE) : text;
        }
        return "";
    }
}
