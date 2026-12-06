package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Parses one line of {@code port -q info --index --line <fields> all}. The bulk form prints one
 * tab-separated line per port; field order is the order MacPorts documents, not the order of the
 * flags. The command asks for seventeen columns:
 *
 * <pre>
 * name version revision categories platforms homepage license maintainers description
 * long_description variants depends(fetch extract patch build lib run test)
 * </pre>
 *
 * A row with fewer columns is a warning or a truncated line and is skipped; one bad row never
 * fails the catalogue.
 */
public final class BulkPortInfoParser {

    /** Name to variants, then the seven {@code --depends} columns. */
    static final int COLUMNS = 18;

    private BulkPortInfoParser() {
    }

    public static Optional<PortMetadata> parse(String line) {
        if (line == null || line.isBlank()) {
            return Optional.empty();
        }
        String[] fields = line.split("\t", -1);
        if (fields.length < COLUMNS || fields[0].isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new PortMetadata(
                    fields[0],
                    fields[1],
                    fields[2],
                    splitList(fields[3]),
                    splitList(fields[4]),
                    fields[5],
                    license(fields[6]),
                    splitList(fields[7]),
                    fields[8],
                    fields[9],
                    splitList(fields[10]),
                    merge(splitList(fields[12]), splitList(fields[14])),
                    merge(splitList(fields[15]), splitList(fields[16]))));
        } catch (RuntimeException malformed) {
            return Optional.empty();
        }
    }

    /** Comma-separated bulk field to a bounded, de-duplicated list. */
    static List<String> splitList(String field) {
        if (field == null || field.isBlank()) {
            return List.of();
        }
        Set<String> values = new LinkedHashSet<>();
        for (String token : field.split(",")) {
            String value = token.strip();
            if (!value.isEmpty()) {
                values.add(value);
                if (values.size() >= PortMetadata.MAX_ITEMS) {
                    break;
                }
            }
        }
        return List.copyOf(values);
    }

    /** The index wraps the license expression in braces; the inspector shows it without them. */
    static String license(String field) {
        String value = field == null ? "" : field.strip();
        if (value.startsWith("{") && value.endsWith("}") && value.length() > 1) {
            value = value.substring(1, value.length() - 1).strip();
        }
        return value;
    }

    private static List<String> merge(List<String> first, List<String> second) {
        List<String> merged = new ArrayList<>(first.size() + second.size());
        merged.addAll(first);
        merged.addAll(second);
        return merged;
    }
}
