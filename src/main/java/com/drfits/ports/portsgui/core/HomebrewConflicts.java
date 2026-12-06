package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Bounded, immutable snapshot of the Homebrew conflicts that matter to the UI.
 *
 * <p>Feature #44's detector already returns the winning and shadowed paths; the gateway used to
 * drop everything but the binary names. The inspector hero (#63) needs the path and the
 * precedence, the Guard card (#77) additionally needs to tell "no Homebrew at all" from
 * "Homebrew with no duplicates", so the presence flag and the truncation marker travel with the
 * bounded rows. No detection, no filesystem access happens here.
 */
public record HomebrewConflicts(boolean homebrewPresent,
                                List<String> homebrewPrefixes,
                                List<HomebrewConflictDetector.Conflict> conflicts,
                                boolean truncated,
                                ShellPathAnalyzer.Report shellPath) {

    /** Same cap as the detector so a report can never grow the UI model. */
    public static final int MAX_CONFLICTS = HomebrewConflictDetector.MAX_CONFLICTS;

    public HomebrewConflicts {
        homebrewPrefixes = homebrewPrefixes == null ? List.of() : List.copyOf(homebrewPrefixes);
        conflicts = bounded(conflicts);
    }

    /**
     * Legacy snapshot for callers that only have conflict rows (inspector tests, fakes): the
     * presence flag follows the rows, so a non-empty report still means Homebrew was found.
     */
    public HomebrewConflicts(List<HomebrewConflictDetector.Conflict> conflicts) {
        this(conflicts != null && !conflicts.isEmpty(), List.of(), conflicts, false, null);
    }

    /**
     * No Homebrew detected, or an unreadable report: no badge, no note and the calm Guard state.
     * Detection failure deliberately maps here – a false conflict is worse than a calm card.
     */
    public static HomebrewConflicts empty() {
        return new HomebrewConflicts(false, List.of(), List.of(), false, null);
    }

    /** True when at least one qualifying Homebrew prefix exists. */
    public boolean hasHomebrew() {
        return homebrewPresent;
    }

    /** True when the report carries at least one duplicate executable. */
    public boolean hasConflicts() {
        return !conflicts.isEmpty();
    }

    /** Binary names only, for the table's Homebrew chip. */
    public Set<String> binaries() {
        Set<String> names = new LinkedHashSet<>();
        for (HomebrewConflictDetector.Conflict conflict : conflicts) {
            if (conflict.binary() != null && !conflict.binary().isBlank()) {
                names.add(conflict.binary());
            }
            if (names.size() >= MAX_CONFLICTS) {
                break;
            }
        }
        return Set.copyOf(names);
    }

    /** First conflict row that belongs to {@code portName}, if any. */
    public Optional<HomebrewConflictDetector.Conflict> firstConflict(String portName) {
        if (portName == null || portName.isBlank()) {
            return Optional.empty();
        }
        for (HomebrewConflictDetector.Conflict conflict : conflicts) {
            if (matches(portName, conflict.binary())) {
                return Optional.of(conflict);
            }
        }
        return Optional.empty();
    }

    /**
     * Conservative port/binary match shared by the table chip and the hero note: an exact binary
     * name, or the port name followed by a version or command separator. A wrong match is worse
     * than a missing one.
     */
    public static boolean matches(String portName, String binary) {
        if (portName == null || portName.isBlank() || binary == null || binary.isBlank()) {
            return false;
        }
        if (binary.equals(portName)) {
            return true;
        }
        if (binary.length() > portName.length() && binary.startsWith(portName)) {
            char next = binary.charAt(portName.length());
            return Character.isDigit(next) || next == '-' || next == '_' || next == '.';
        }
        return false;
    }

    private static List<HomebrewConflictDetector.Conflict> bounded(
            List<HomebrewConflictDetector.Conflict> source) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        List<HomebrewConflictDetector.Conflict> copy = new ArrayList<>(
                Math.min(source.size(), MAX_CONFLICTS));
        for (HomebrewConflictDetector.Conflict conflict : source) {
            if (copy.size() >= MAX_CONFLICTS) {
                break;
            }
            if (conflict != null) {
                copy.add(conflict);
            }
        }
        return List.copyOf(copy);
    }
}
