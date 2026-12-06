package com.drfits.ports.portsgui.ui.shortcuts;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import java.util.List;

/**
 * Single source of truth for the application shortcut chords (#86). The menu bar binds these to
 * its items as display metadata; {@link ShortcutLayer} matches the same constants to guard text
 * editing and to dispatch exactly one action per chord. No chord is declared twice.
 */
public final class ShortcutMap {

    public static final KeyCombination INSTALLED = shortcut(KeyCode.DIGIT1);
    public static final KeyCombination SEARCH = shortcut(KeyCode.DIGIT2);
    public static final KeyCombination GUARD = shortcut(KeyCode.DIGIT3);
    public static final KeyCombination SETTINGS = shortcut(KeyCode.COMMA);
    public static final KeyCombination FOCUS_SEARCH = shortcut(KeyCode.F);
    /** Menu accelerator on the Ports menu (#38) and layer-only fallback, documented in About. */
    public static final KeyCombination CHECK_FOR_UPDATES =
            new KeyCodeCombination(KeyCode.R, KeyCombination.SHORTCUT_DOWN,
                    KeyCombination.SHIFT_DOWN);
    public static final KeyCombination REFRESH = shortcut(KeyCode.R);
    public static final KeyCombination CLEAN = new KeyCodeCombination(
            KeyCode.K, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN);
    public static final KeyCombination OPEN_PROGRESS = shortcut(KeyCode.L);
    public static final KeyCombination UPDATE_ALL = new KeyCodeCombination(
            KeyCode.U, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN);
    public static final KeyCombination UPGRADE = shortcut(KeyCode.U);
    public static final KeyCombination UNINSTALL = shortcut(KeyCode.BACK_SPACE);
    public static final KeyCombination MINIMIZE = shortcut(KeyCode.M);
    public static final KeyCombination CLOSE_WINDOW = shortcut(KeyCode.W);
    /** Context-menu only; never part of the guarded table so native text copy keeps working. */
    public static final KeyCombination COPY_NAME = shortcut(KeyCode.C);

    /** Upper bound for the dispatch table: one entry per menu accelerator plus the layer extras. */
    public static final int MAX_SHORTCUTS = 15;

    /** Every chord that must not fire while a text field owns the key, Escape excluded. */
    private static final List<KeyCombination> GUARDED = List.of(
            INSTALLED, SEARCH, GUARD, SETTINGS, FOCUS_SEARCH, CHECK_FOR_UPDATES,
            REFRESH, CLEAN, OPEN_PROGRESS, UPDATE_ALL, UPGRADE, UNINSTALL,
            MINIMIZE, CLOSE_WINDOW);

    /**
     * Navigation and window chords still work while a text input owns the key. Destructive table
     * actions stay inert there, and native text-editing chords never enter this table.
     */
    private static final List<KeyCombination> EDITING_ALLOWED = List.of(
            INSTALLED, SEARCH, GUARD, SETTINGS, FOCUS_SEARCH,
            MINIMIZE, CLOSE_WINDOW);

    private ShortcutMap() {
    }

    /** First app chord matching the event, or {@code null}; never matches {@link #COPY_NAME}. */
    public static KeyCombination match(KeyEvent event) {
        if (event == null || !event.isShortcutDown() || event.isAltDown()) {
            return null;
        }
        for (KeyCombination chord : GUARDED) {
            if (chord.match(event)) {
                return chord;
            }
        }
        return null;
    }

    /** Immutable guarded chords, for the layer budget test and future help rendering. */
    public static List<KeyCombination> guarded() {
        return GUARDED;
    }

    /** True for route/window chords that must survive a focused text field. */
    public static boolean allowedWhileEditing(KeyCombination chord) {
        return chord != null && EDITING_ALLOWED.contains(chord);
    }

    private static KeyCombination shortcut(KeyCode code) {
        return new KeyCodeCombination(code, KeyCombination.SHORTCUT_DOWN);
    }
}
