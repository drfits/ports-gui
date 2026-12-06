package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SearchMetaTextTest {

    private static final Messages MESSAGES = Messages.english();

    @Test
    void noHiddenRowsAndNoTruncationProduceNoLine() {
        assertEquals("", detail(0, false));
        assertEquals("", detail(-1, false));
    }

    @Test
    void hiddenSegmentIsAppendedOnlyWhenRowsWereHidden() {
        assertEquals("2 library subports hidden", detail(2, false));
    }

    @Test
    void truncationFollowsTheHiddenSegment() {
        assertEquals("1 library subports hidden · Showing the first 100 matches.",
                detail(1, true));
        assertEquals("Showing the first 100 matches.", detail(0, true));
    }

    private static String detail(int hidden, boolean truncated) {
        return SearchMetaText.detail(MESSAGES, hidden, 100, truncated);
    }
}
