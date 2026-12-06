package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ListKeyNavigation;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ListKeyNavigationTest {

    @Test
    void arrowsAndEndsMoveOneRowWithClamping() {
        assertEquals(1, ListKeyNavigation.target(0, 3, KeyCode.DOWN));
        assertEquals(2, ListKeyNavigation.target(2, 3, KeyCode.DOWN));
        assertEquals(1, ListKeyNavigation.target(2, 3, KeyCode.UP));
        assertEquals(0, ListKeyNavigation.target(0, 3, KeyCode.UP));
        assertEquals(0, ListKeyNavigation.target(2, 3, KeyCode.HOME));
        assertEquals(2, ListKeyNavigation.target(0, 3, KeyCode.END));
        assertEquals(2, ListKeyNavigation.target(9, 3, KeyCode.DOWN));
        assertEquals(1, ListKeyNavigation.target(9, 3, KeyCode.UP));
    }

    @Test
    void missingSelectionAndEmptyListStaySafe() {
        assertEquals(0, ListKeyNavigation.target(-1, 3, KeyCode.DOWN));
        assertEquals(0, ListKeyNavigation.target(-1, 3, KeyCode.HOME));
        assertEquals(2, ListKeyNavigation.target(-1, 3, KeyCode.UP));
        assertEquals(2, ListKeyNavigation.target(-1, 3, KeyCode.END));
        assertEquals(-1, ListKeyNavigation.target(0, 0, KeyCode.DOWN));
        assertEquals(-1, ListKeyNavigation.target(0, 3, KeyCode.PAGE_DOWN));
        assertEquals(-1, ListKeyNavigation.target(0, 3, null));
    }
}
