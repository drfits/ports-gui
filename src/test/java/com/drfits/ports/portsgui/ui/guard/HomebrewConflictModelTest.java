package com.drfits.ports.portsgui.ui.guard;

import com.drfits.ports.portsgui.core.HomebrewConflictDetector;
import com.drfits.ports.portsgui.core.HomebrewConflicts;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guard Homebrew section view model (#126): states, full bounded rows and shadowed count. */
class HomebrewConflictModelTest {

    private static HomebrewConflictDetector.Conflict conflict(String binary, boolean shadowed) {
        String homebrew = "/opt/homebrew/bin/" + binary;
        String macPorts = "/opt/local/bin/" + binary;
        return new HomebrewConflictDetector.Conflict(binary,
                shadowed ? homebrew : macPorts,
                shadowed ? macPorts : homebrew,
                shadowed
                        ? HomebrewConflictDetector.Status.SHADOWED
                        : HomebrewConflictDetector.Status.MACPORTS_WINS,
                true, true);
    }

    private static HomebrewConflicts report(boolean present,
                                             List<HomebrewConflictDetector.Conflict> conflicts) {
        return new HomebrewConflicts(present, present ? List.of("/opt/homebrew/bin") : List.of(),
                conflicts, false, null);
    }

    private static List<HomebrewConflictDetector.Conflict> conflicts(int count) {
        List<HomebrewConflictDetector.Conflict> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            rows.add(conflict("bin" + i, i % 2 == 0));
        }
        return rows;
    }

    @Test
    void noHomebrewIsACalmStateWithoutARow() {
        HomebrewConflictModel model = HomebrewConflictModel.of(HomebrewConflicts.empty());

        assertEquals(HomebrewConflictModel.State.NO_HOMEBREW, model.state());
        assertEquals(0, model.total());
        assertTrue(model.rows().isEmpty());
        assertEquals(0, model.shadowedCount());
    }

    @Test
    void presentWithoutDuplicatesShowsTheZeroDuplicateState() {
        HomebrewConflictModel model = HomebrewConflictModel.of(report(true, List.of()));

        assertEquals(HomebrewConflictModel.State.EMPTY, model.state());
        assertEquals(0, model.total());
    }

    @Test
    void rowsKeepFullPathsAndCountShadowed() {
        HomebrewConflictModel model = HomebrewConflictModel.of(report(true, List.of(
                conflict("git", true),
                conflict("ffmpeg", false))));

        assertEquals(HomebrewConflictModel.State.CONFLICTS, model.state());
        HomebrewConflictModel.Row git = model.rows().get(0);
        assertEquals("git", git.binary());
        assertEquals("/opt/homebrew/bin/git", git.winningPath());
        assertEquals("/opt/local/bin/git", git.shadowedPath());
        assertTrue(git.shadowed());
        assertFalse(model.rows().get(1).shadowed());
        assertEquals(1, model.shadowedCount());
    }

    @Test
    void everyRowInTheBoundedReportIsExposed() {
        HomebrewConflictModel model = HomebrewConflictModel.of(report(true, conflicts(30)));

        assertEquals(30, model.total());
        assertEquals(30, model.rows().size());
        assertEquals("bin29", model.rows().get(29).binary());
    }

    @Test
    void reportStaysBoundedAtTheDetectorCapAndSkipsBlankBinaries() {
        List<HomebrewConflictDetector.Conflict> source = new ArrayList<>(conflicts(205));
        source.add(null);
        source.add(conflict(" ", true));

        HomebrewConflictModel model = HomebrewConflictModel.of(report(true, source));

        assertEquals(HomebrewConflicts.MAX_CONFLICTS, model.total());
        assertEquals(HomebrewConflicts.MAX_CONFLICTS, model.rows().size());
        assertTrue(model.rows().stream().noneMatch(row -> row.binary().isBlank()));
    }

    @Test
    void inconsistentSnapshotWithRowsStaysHonestAndNullReportIsNoHomebrew() {
        HomebrewConflictModel inconsistent = HomebrewConflictModel.of(
                new HomebrewConflicts(false, List.of(), Arrays.asList(conflict("git", true)), false,
                        null));

        assertEquals(HomebrewConflictModel.State.CONFLICTS, inconsistent.state());
        assertEquals(HomebrewConflictModel.State.NO_HOMEBREW,
                HomebrewConflictModel.of(null).state());
    }
}
