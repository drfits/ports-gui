package com.drfits.ports.portsgui.core;

import java.util.Optional;

/**
 * Everything the inspector hero needs for its Homebrew warning, derived from one conflict row.
 *
 * <p>Pure data, no localization: the UI picks the sentence from {@link #homebrewPrecedes()} and
 * fills in {@link #winningPath()}. {@code shadowedPath} exists so the note can be explained even
 * when MacPorts wins.
 */
public record HomebrewNote(String binary,
                           String winningPath,
                           String shadowedPath,
                           boolean homebrewPrecedes) {

    public HomebrewNote {
        binary = binary == null ? "" : binary;
        winningPath = winningPath == null ? "" : winningPath;
        shadowedPath = shadowedPath == null ? "" : shadowedPath;
    }

    /** Note for {@code portName}, or empty when the report has no matching executable. */
    public static Optional<HomebrewNote> forPort(String portName, HomebrewConflicts conflicts) {
        if (conflicts == null) {
            return Optional.empty();
        }
        return conflicts.firstConflict(portName).map(HomebrewNote::of);
    }

    private static HomebrewNote of(HomebrewConflictDetector.Conflict conflict) {
        return new HomebrewNote(conflict.binary(), conflict.winningPath(),
                conflict.shadowedPath(),
                conflict.status() == HomebrewConflictDetector.Status.SHADOWED);
    }
}
