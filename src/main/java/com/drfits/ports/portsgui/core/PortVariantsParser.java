package com.drfits.ports.portsgui.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses {@code port -q variants <name>}. Quiet mode prints no header, only variant lines:
 *
 * <pre>
 *    darwinssl: Enable https support using Apple built-in TLS library
 * [+]gpl2: Enable GPL code, license will be GPL-2+
 *      * requires gpl2
 * </pre>
 *
 * {@code [+]} marks the default variant. Continuation lines starting with {@code *} and header
 * lines are skipped; duplicate names keep their first occurrence.
 */
public final class PortVariantsParser {

    private static final Pattern VARIANT = Pattern.compile(
            "^\\s*(?:\\[([+-])\\])?\\s*([A-Za-z0-9_.+-]+)(?::\\s*(.*))?$");
    private static final Pattern HEADER = Pattern.compile("(?i)^variants?\\s*:?$");

    private PortVariantsParser() {
    }

    public static List<PortVariant> parse(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        Map<String, PortVariant> variants = new LinkedHashMap<>();
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            String text = line.strip();
            if (text.startsWith("*") || HEADER.matcher(text).matches()) {
                continue;
            }
            Matcher matcher = VARIANT.matcher(line);
            if (!matcher.matches()) {
                continue;
            }
            String name = matcher.group(2);
            if (name == null || name.isBlank()) {
                continue;
            }
            String description = matcher.group(3) == null ? "" : matcher.group(3);
            boolean defaultVariant = "+".equals(matcher.group(1));
            variants.putIfAbsent(name, new PortVariant(name, description, defaultVariant));
        }
        return List.copyOf(variants.values());
    }

    /**
     * Extracts the selected variant names from an installed version suffix such as
     * {@code +gpl2+vmaf}; the returned set keeps the order MacPorts wrote them in.
     * Disabled variants ({@code -name}) are ignored.
     */
    public static Set<String> parseInstalledVariants(String versionSuffix) {
        if (versionSuffix == null || versionSuffix.isBlank()) {
            return Set.of();
        }
        String text = versionSuffix.strip();
        Set<String> variants = new LinkedHashSet<>();
        int index = 0;
        while (index < text.length()) {
            char marker = text.charAt(index);
            if (marker != '+' && marker != '-') {
                index++;
                continue;
            }
            int start = index + 1;
            int end = start;
            while (end < text.length() && text.charAt(end) != '+' && text.charAt(end) != '-') {
                end++;
            }
            String name = text.substring(start, end).strip();
            if (!name.isEmpty() && marker == '+') {
                variants.add(name);
            }
            index = end;
        }
        return Collections.unmodifiableSet(variants);
    }
}
