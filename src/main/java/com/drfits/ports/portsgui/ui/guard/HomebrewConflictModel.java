package com.drfits.ports.portsgui.ui.guard;

import com.drfits.ports.portsgui.core.HomebrewConflictDetector;
import com.drfits.ports.portsgui.core.HomebrewConflicts;

import java.util.ArrayList;
import java.util.List;

/**
 * Bounded, toolkit-free view model for the Guard {@code Homebrew conflicts} section (#77, #126).
 *
 * <p>The #44 report already carries winning and shadowed paths plus the Homebrew presence flag.
 * This model only derives display rows; the full bounded list is exposed to the table, so the
 * empty/no-Homebrew rules stay unit-testable. No filesystem access, no process, no JavaFX node.
 */
public final class HomebrewConflictModel {

    /** Which body the section shows. Loading and probe failure live in the controller. */
    public enum State {
        /** No qualifying Homebrew prefix: calm empty state, never a table. */
        NO_HOMEBREW,
        /** Homebrew exists but no duplicate executable: calm zero-duplicate state. */
        EMPTY,
        /** At least one duplicate binary: the conflict table. */
        CONFLICTS
    }

    /** One conflict row with the full paths kept for middle ellipsis and the tooltip. */
    public record Row(String binary,
                      String winningPath,
                      String shadowedPath,
                      boolean shadowed) {

        public Row {
            binary = binary == null ? "" : binary;
            winningPath = winningPath == null ? "" : winningPath;
            shadowedPath = shadowedPath == null ? "" : shadowedPath;
        }
    }

    private final List<Row> rows;
    private final boolean homebrewPresent;

    private HomebrewConflictModel(List<Row> rows, boolean homebrewPresent) {
        this.rows = rows;
        this.homebrewPresent = homebrewPresent;
    }

    /** Builds the model from a gateway snapshot. Never throws, never touches disk. */
    public static HomebrewConflictModel of(HomebrewConflicts conflicts) {
        if (conflicts == null) {
            return new HomebrewConflictModel(List.of(), false);
        }
        List<HomebrewConflictDetector.Conflict> source = conflicts.conflicts();
        List<Row> rows = new ArrayList<>(Math.min(source.size(), HomebrewConflicts.MAX_CONFLICTS));
        for (HomebrewConflictDetector.Conflict conflict : source) {
            if (rows.size() >= HomebrewConflicts.MAX_CONFLICTS) {
                break;
            }
            if (conflict == null || conflict.binary() == null || conflict.binary().isBlank()) {
                continue;
            }
            rows.add(new Row(conflict.binary(), conflict.winningPath(), conflict.shadowedPath(),
                    conflict.status() == HomebrewConflictDetector.Status.SHADOWED));
        }
        return new HomebrewConflictModel(List.copyOf(rows), conflicts.hasHomebrew());
    }

    /** See {@link State}; rows win over the presence flag so an inconsistent snapshot stays honest. */
    public State state() {
        if (!rows.isEmpty()) {
            return State.CONFLICTS;
        }
        return homebrewPresent ? State.EMPTY : State.NO_HOMEBREW;
    }

    /** Immutable bounded rows (maximum {@link HomebrewConflicts#MAX_CONFLICTS}, 200). */
    public List<Row> rows() {
        return rows;
    }

    /** Total bounded rows in the report (maximum 200). */
    public int total() {
        return rows.size();
    }

    /** Number of binaries where Homebrew precedes MacPorts, for the section state. */
    public long shadowedCount() {
        return rows.stream().filter(Row::shadowed).count();
    }
}
