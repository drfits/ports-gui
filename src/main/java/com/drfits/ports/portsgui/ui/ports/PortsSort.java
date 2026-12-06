package com.drfits.ports.portsgui.ui.ports;

import java.time.Instant;
import java.util.Comparator;
import java.util.Set;

/**
 * Column comparators for the Installed table. Pure, toolkit-free and locale-independent: the same
 * order is produced on every refresh and language switch. Nulls always sort last and equal keys
 * fall back to the case-insensitive name order, so the result is deterministic.
 */
final class PortsSort {

    /** Installed columns that can be sorted. */
    enum Column {
        NAME, VERSION, STATUS, TYPE, INSTALLED
    }

    private static final Comparator<String> NAME_TEXT = String.CASE_INSENSITIVE_ORDER
            .thenComparing(Comparator.naturalOrder());
    private static final Comparator<PortRow> NAME =
            Comparator.comparing(PortRow::name, NAME_TEXT);

    private PortsSort() {
    }

    /** Comparator for one column; a null set means "no port is a My App". */
    static Comparator<PortRow> comparator(Column column, Set<String> requestedNames) {
        return comparator(column, requestedNames, false);
    }

    /** Direction-aware comparator: nulls stay last in both directions. */
    static Comparator<PortRow> comparator(Column column, Set<String> requestedNames,
                                          boolean descending) {
        Set<String> requested = requestedNames == null ? Set.of() : requestedNames;
        Comparator<PortRow> ordering;
        if (column == Column.INSTALLED) {
            // Null installation dates stay last in both directions instead of flipping.
            Comparator<Instant> dates = (left, right) -> {
                if (left == null || right == null) {
                    return Boolean.compare(left == null, right == null);
                }
                return descending ? right.compareTo(left) : left.compareTo(right);
            };
            ordering = Comparator.comparing(PortRow::installedAt, dates)
                    .thenComparing(descending ? NAME.reversed() : NAME);
        } else {
            ordering = primary(column, requested).thenComparing(NAME);
            if (descending) {
                ordering = ordering.reversed();
            }
        }
        return Comparator.nullsLast(ordering);
    }

    private static Comparator<PortRow> primary(Column column, Set<String> requested) {
        return switch (column) {
            case NAME -> NAME;
            case VERSION -> Comparator.comparing(
                    (PortRow row) -> row.port().baseVersion(), PortsSort::compareVersions);
            case STATUS -> Comparator.comparingInt(PortsSort::statusRank);
            case TYPE -> Comparator.comparingInt(
                    (PortRow row) -> requested.contains(row.name()) ? 0 : 1);
            case INSTALLED -> Comparator.comparing(
                    PortRow::installedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        };
    }

    /** Updates first, then current My Apps, then current dependencies, then inactive builds. */
    private static int statusRank(PortRow row) {
        if (row.outdated()) {
            return 0;
        }
        return row.active() ? 1 : 2;
    }

    /**
     * Compares version strings run by run: digit runs compare numerically (so {@code 9} sorts
     * before {@code 10}) and text runs compare case-insensitively.
     */
    static int compareVersions(String left, String right) {
        if (left == null || right == null) {
            return left == null ? (right == null ? 0 : 1) : -1;
        }
        int i = 0;
        int j = 0;
        while (i < left.length() && j < right.length()) {
            char a = left.charAt(i);
            char b = right.charAt(j);
            if (Character.isDigit(a) && Character.isDigit(b)) {
                int startI = i;
                int startJ = j;
                while (i < left.length() && Character.isDigit(left.charAt(i))) {
                    i++;
                }
                while (j < right.length() && Character.isDigit(right.charAt(j))) {
                    j++;
                }
                String digitsA = stripLeadingZeros(left.substring(startI, i));
                String digitsB = stripLeadingZeros(right.substring(startJ, j));
                int byLength = Integer.compare(digitsA.length(), digitsB.length());
                if (byLength != 0) {
                    return byLength;
                }
                int byDigits = digitsA.compareTo(digitsB);
                if (byDigits != 0) {
                    return byDigits;
                }
            } else {
                int byChar = Character.compare(
                        Character.toLowerCase(a), Character.toLowerCase(b));
                if (byChar != 0) {
                    return byChar;
                }
                i++;
                j++;
            }
        }
        return Integer.compare(left.length() - i, right.length() - j);
    }

    private static String stripLeadingZeros(String digits) {
        int start = 0;
        while (start < digits.length() - 1 && digits.charAt(start) == '0') {
            start++;
        }
        return digits.substring(start);
    }
}
