package com.drfits.ports.portsgui.ui.shortcuts;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The chord table is the single source of truth: unique chords, shift is significant. */
class ShortcutMapTest {

    @Test
    void everyChordIsDistinctAndWithinTheLayerBudget() {
        List<KeyCombination> all = List.of(ShortcutMap.INSTALLED, ShortcutMap.SEARCH,
                ShortcutMap.GUARD, ShortcutMap.SETTINGS, ShortcutMap.FOCUS_SEARCH,
                ShortcutMap.CHECK_FOR_UPDATES, ShortcutMap.REFRESH, ShortcutMap.CLEAN,
                ShortcutMap.OPEN_PROGRESS, ShortcutMap.UPDATE_ALL, ShortcutMap.UPGRADE,
                ShortcutMap.UNINSTALL, ShortcutMap.MINIMIZE,
                ShortcutMap.CLOSE_WINDOW, ShortcutMap.COPY_NAME);

        assertEquals(all.size(), new HashSet<>(all).size(), "no chord is declared twice");
        assertTrue(ShortcutMap.guarded().size() <= ShortcutMap.MAX_SHORTCUTS);
        assertEquals(ShortcutMap.MAX_SHORTCUTS, all.size());
    }

    @Test
    void copyNameStaysOutOfTheGuardedTable() {
        assertFalse(ShortcutMap.guarded().contains(ShortcutMap.COPY_NAME));
        assertNull(ShortcutMap.match(chord(KeyCode.C, false)));
    }

    @Test
    void matchResolvesPlainAndShiftedChords() {
        assertEquals(ShortcutMap.INSTALLED, ShortcutMap.match(chord(KeyCode.DIGIT1, false)));
        assertEquals(ShortcutMap.GUARD, ShortcutMap.match(chord(KeyCode.DIGIT3, false)));
        assertEquals(ShortcutMap.REFRESH, ShortcutMap.match(chord(KeyCode.R, false)));
        assertEquals(ShortcutMap.CHECK_FOR_UPDATES, ShortcutMap.match(chord(KeyCode.R, true)));
        assertNull(ShortcutMap.match(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.DIGIT1, false, false, false, false)), "bare keys never match");
    }

    /** Platform-correct shortcut modifier. */
    private static KeyEvent chord(KeyCode code, boolean shift) {
        boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, !mac, false, mac);
    }
}
