package com.drfits.ports.portsgui.ui.shortcuts;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dispatch, single-fire and Escape routing without a toolkit (no Scene attached). */
class ShortcutLayerTest {

    @Test
    void firesTheMappedMenuItemOnceAndConsumesTheChord() {
        AtomicInteger installed = new AtomicInteger();
        ShortcutLayer layer = layer(Map.of(ShortcutMap.INSTALLED, installed::incrementAndGet));

        KeyEvent event = chord(KeyCode.DIGIT1, false);
        layer.onKeyPressed(event);

        assertEquals(1, installed.get());
        assertTrue(event.isConsumed(), "the menu accelerator must not run a second time");
    }

    @Test
    void shiftCmdRunsTheUpdateCheckWithoutAMenuItem() {
        AtomicInteger checks = new AtomicInteger();
        ShortcutLayer layer = new ShortcutLayer(Map.of(), checks::incrementAndGet,
                new OverlayDismissal(List.of(() -> false)));

        layer.onKeyPressed(chord(KeyCode.R, true));

        assertEquals(1, checks.get());
    }

    @Test
    void escapeDismissesOneOverlayAndStops() {
        AtomicInteger toasts = new AtomicInteger(1);
        ShortcutLayer layer = new ShortcutLayer(Map.of(), () -> { }, new OverlayDismissal(List.of(
                () -> false,
                () -> false,
                () -> false,
                () -> toasts.decrementAndGet() >= 0)));

        KeyEvent event = escape();
        layer.onKeyPressed(event);

        assertEquals(0, toasts.get());
        assertTrue(event.isConsumed());
    }

    @Test
    void escapeWithNothingOpenLeavesTheEventToTheView() {
        ShortcutLayer layer = new ShortcutLayer(Map.of(), () -> { },
                new OverlayDismissal(List.of(() -> false)));

        KeyEvent event = escape();
        layer.onKeyPressed(event);

        assertFalse(event.isConsumed());
    }

    private static ShortcutLayer layer(Map<KeyCombination, Runnable> table) {
        return new ShortcutLayer(table, () -> { }, new OverlayDismissal(List.of(() -> false)));
    }

    private static KeyEvent escape() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                false, false, false, false);
    }

    private static KeyEvent chord(KeyCode code, boolean shift) {
        boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, !mac, false, mac);
    }
}
