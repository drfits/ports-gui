package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.LayoutBreakpoint;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #94: the scene-width table is pure arithmetic and owns every responsive decision. */
class LayoutBreakpointTest {

    @Test
    void wideStartsAtNineHundredAndOnlyWideKeepsTheFullInspector() {
        assertEquals(LayoutBreakpoint.COMPACT, LayoutBreakpoint.of(899.9));
        assertEquals(LayoutBreakpoint.WIDE, LayoutBreakpoint.of(900));
        assertEquals(LayoutBreakpoint.WIDE, LayoutBreakpoint.of(1440));
        assertFalse(LayoutBreakpoint.WIDE.collapsed());
        assertTrue(LayoutBreakpoint.COMPACT.collapsed());
        assertTrue(LayoutBreakpoint.NARROW.collapsed());
    }

    @Test
    void narrowStartsBelowSevenHundredTwenty() {
        assertEquals(LayoutBreakpoint.NARROW, LayoutBreakpoint.of(719.9));
        assertEquals(LayoutBreakpoint.COMPACT, LayoutBreakpoint.of(720));
        assertEquals(LayoutBreakpoint.COMPACT, LayoutBreakpoint.of(899));
    }
}
