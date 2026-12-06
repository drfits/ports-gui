package com.drfits.ports.portsgui.ui.operation;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** AC-9: ticking {@code m:ss} and the frozen one-decimal seconds, both locale independent. */
class OperationSheetFormatTest {

    private static final long SECOND = 1_000_000_000L;

    @Test
    void runningTicksInMinutesAndSeconds() {
        assertEquals("0:00", OperationSheetFormat.running(0L));
        assertEquals("0:12", OperationSheetFormat.running(12 * SECOND));
        assertEquals("50:12", OperationSheetFormat.running(3_012 * SECOND));
        assertEquals("0:00", OperationSheetFormat.running(-5L), "negative deltas clamp to zero");
    }

    @Test
    void finishedKeepsOneDecimalSecond() {
        assertEquals("1.4s", OperationSheetFormat.finished(1_400_000_000L));
        assertEquals("0.0s", OperationSheetFormat.finished(0L));
        assertEquals("18.4s", OperationSheetFormat.finished(18_400_000_000L));
    }

    @Test
    void bothFormsIgnoreTheDefaultLocale() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            assertEquals("1.4s", OperationSheetFormat.finished(1_400_000_000L));
            assertEquals("0:12", OperationSheetFormat.running(12 * SECOND));
        } finally {
            Locale.setDefault(previous);
        }
    }
}
