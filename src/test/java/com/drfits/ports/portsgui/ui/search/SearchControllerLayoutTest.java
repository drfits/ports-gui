package com.drfits.ports.portsgui.ui.search;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchControllerLayoutTest {

    @Test
    void gridUsesTwoColumnsWideAndOneWhenNarrow() {
        assertEquals(2, SearchController.columnsForWidth(
                SearchController.TWO_COLUMN_MIN_WIDTH));
        assertEquals(2, SearchController.columnsForWidth(1000));
        assertEquals(1, SearchController.columnsForWidth(
                SearchController.TWO_COLUMN_MIN_WIDTH - 1));
        assertEquals(1, SearchController.columnsForWidth(320));
    }

    @Test
    void loneSectionTakesTheFullGridWidth() {
        assertEquals(1, SearchController.effectiveColumns(2, 1));
        assertEquals(1, SearchController.effectiveColumns(1, 1));
        assertEquals(2, SearchController.effectiveColumns(2, 4));
        assertEquals(4, SearchController.effectiveColumns(4, 5));
        assertEquals(1, SearchController.effectiveColumns(2, 0));
    }

    @Test
    void previewIsInlineAt1000AndCompactBelow() {
        assertFalse(SearchController.inlinePreview(999));
        assertFalse(SearchController.inlinePreview(820));
        assertTrue(SearchController.inlinePreview(1000));
        assertTrue(SearchController.inlinePreview(1200));
    }
}
