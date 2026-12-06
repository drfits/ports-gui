package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hero Homebrew mapping: port/binary match, winning path and PATH precedence. */
class HomebrewNoteTest {

    private static HomebrewConflictDetector.Conflict conflict(String binary,
                                                               HomebrewConflictDetector.Status status) {
        return new HomebrewConflictDetector.Conflict(binary,
                status == HomebrewConflictDetector.Status.SHADOWED
                        ? "/opt/homebrew/bin/" + binary
                        : "/opt/local/bin/" + binary,
                status == HomebrewConflictDetector.Status.SHADOWED
                        ? "/opt/local/bin/" + binary
                        : "/opt/homebrew/bin/" + binary,
                status, true, true);
    }

    @Test
    void matchesExactBinaryAndVersionSuffixesOnly() {
        assertTrue(HomebrewConflicts.matches("zlib", "zlib"));
        assertTrue(HomebrewConflicts.matches("python", "python3"));
        assertTrue(HomebrewConflicts.matches("git", "git-credential-osxkeychain"));
        assertTrue(HomebrewConflicts.matches("openssl", "openssl_3"));
        assertFalse(HomebrewConflicts.matches("cli", "clang"));
        assertFalse(HomebrewConflicts.matches("", "zlib"));
        assertFalse(HomebrewConflicts.matches("zlib", null));
    }

    @Test
    void noteCarriesWinningPathAndHomebrewPrecedence() {
        HomebrewConflicts conflicts = new HomebrewConflicts(List.of(
                conflict("clang", HomebrewConflictDetector.Status.MACPORTS_WINS),
                conflict("zlib", HomebrewConflictDetector.Status.SHADOWED)));

        HomebrewNote note = HomebrewNote.forPort("zlib", conflicts).orElseThrow();
        assertEquals("zlib", note.binary());
        assertEquals("/opt/homebrew/bin/zlib", note.winningPath());
        assertTrue(note.homebrewPrecedes());

        HomebrewNote macPorts = HomebrewNote.forPort("clang", conflicts).orElseThrow();
        assertEquals("/opt/local/bin/clang", macPorts.winningPath());
        assertFalse(macPorts.homebrewPrecedes());
    }

    @Test
    void absentOrUnrelatedReportYieldsNoNote() {
        assertEquals(Optional.empty(), HomebrewNote.forPort("aom", HomebrewConflicts.empty()));
        assertEquals(Optional.empty(), HomebrewNote.forPort("zlib", null));
        assertEquals(Optional.empty(),
                HomebrewNote.forPort("aom", new HomebrewConflicts(List.of(
                        conflict("zlib", HomebrewConflictDetector.Status.SHADOWED)))));
    }

    @Test
    void reportCopiesOnlyNonNullConflictsAndDerivesBinaries() {
        HomebrewConflicts conflicts = new HomebrewConflicts(java.util.Arrays.asList(
                conflict("zlib", HomebrewConflictDetector.Status.SHADOWED), null));

        assertEquals(1, conflicts.conflicts().size());
        assertEquals(java.util.Set.of("zlib"), conflicts.binaries());
        assertTrue(conflicts.hasConflicts());
    }
}
