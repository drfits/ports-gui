package com.drfits.ports.portsgui.ui.shortcuts;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Escape closes exactly one overlay layer per press, top to bottom. */
class OverlayDismissalTest {

    @Test
    void closesOnlyTheTopOpenLayer() {
        List<String> closed = new ArrayList<>();
        OverlayDismissal chain = new OverlayDismissal(List.of(
                closer(closed, "dialog", true),
                closer(closed, "menu", true),
                closer(closed, "context", true),
                closer(closed, "toast", true)));

        assertTrue(chain.dismiss());

        assertEquals(List.of("dialog"), closed);
    }

    @Test
    void skipsLayersThatAreAlreadyClosed() {
        List<String> closed = new ArrayList<>();
        OverlayDismissal chain = new OverlayDismissal(List.of(
                closer(closed, "dialog", false),
                closer(closed, "menu", false),
                closer(closed, "context", true),
                closer(closed, "toast", true)));

        assertTrue(chain.dismiss());

        assertEquals(List.of("dialog", "menu", "context"), closed,
                "closed layers are asked only until one reports an overlay");
    }

    @Test
    void reportsAnEmptyStackWithoutConsumingEscape() {
        assertFalse(new OverlayDismissal(List.of(() -> false, () -> false)).dismiss());
        assertFalse(new OverlayDismissal(List.of()).dismiss());
    }

    private static java.util.function.BooleanSupplier closer(List<String> log, String layer,
                                                             boolean open) {
        return () -> {
            log.add(layer);
            return open;
        };
    }
}
