package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MigrationDetectorTest {

    private static final String HOST_LINE =
            "Current platform \"darwin 24\" does not match expected platform \"darwin 23\"";

    @Test
    void detectsTheHostMismatchLine() {
        Optional<String> reason = MigrationDetector.detect(HOST_LINE);

        assertTrue(reason.isPresent());
        assertTrue(reason.get().contains("does not match expected platform"), reason.get());
        assertTrue(reason.get().contains("Current platform"), "reason keeps original case");
    }

    @Test
    void matchesUppercaseOutput() {
        assertTrue(MigrationDetector.detect("DOES NOT MATCH EXPECTED PLATFORM").isPresent());
    }

    @Test
    void matchesTheLongerPlatformPhrase() {
        assertTrue(MigrationDetector.detect(
                "Current platform \"darwin 24\" does not match the expected platform")
                .isPresent());
    }

    @Test
    void toleratesLineWrappingAndExtraWhitespace() {
        assertTrue(MigrationDetector.detect("does not match\nexpected\n   platform").isPresent());
        assertTrue(MigrationDetector.detect("does   not\tmatch expected platform").isPresent());
    }

    @Test
    void acceptsBacktickedAndQuotedMigrationHint() {
        assertTrue(MigrationDetector.detect(HOST_LINE + "\nrun `sudo port migrate`").isPresent());
        assertTrue(MigrationDetector.detect(HOST_LINE + "\nrun \"port migrate\"").isPresent());
    }

    @Test
    void ignoresGenericErrorsAndHelpText() {
        assertTrue(MigrationDetector.detect("Error: Port zlib not found").isEmpty());
        assertTrue(MigrationDetector.detect("Error: database corrupted").isEmpty());
        assertTrue(MigrationDetector.detect(
                "Usage: port migrate [--all] [--continue]\n  -N  non-interactive").isEmpty());
    }

    @Test
    void nullBlankAndForeignTextYieldNothing() {
        assertTrue(MigrationDetector.detect(null).isEmpty());
        assertTrue(MigrationDetector.detect("   \n\t ").isEmpty());
        assertTrue(MigrationDetector.detect("total 12 files").isEmpty());
    }

    @Test
    void ignoresMarkersOlderThanTheTailWindow() {
        String oldMarker = HOST_LINE + "x".repeat(MigrationDetector.MAX_INPUT + 100);

        assertTrue(MigrationDetector.detect(oldMarker).isEmpty());
    }

    @Test
    void keepsTheMarkerInsideTheTailWindow() {
        String prefix = "x".repeat(MigrationDetector.MAX_INPUT + 100) + "\n" + HOST_LINE;

        assertTrue(MigrationDetector.detect(prefix).isPresent());
    }

    @Test
    void reasonIsCappedAtTwoHundredCharactersWithAnEllipsis() {
        String output = HOST_LINE + " " + "detail ".repeat(200);

        Optional<String> reason = MigrationDetector.detect(output);

        assertTrue(reason.isPresent());
        assertEquals(MigrationDetector.MAX_REASON, reason.get().length());
        assertTrue(reason.get().endsWith("…"));
        assertFalse(reason.get().contains("\n"));
    }

    @Test
    void reasonKeepsContextAroundTheMarker() {
        String reason = MigrationDetector.detect("prefix " + HOST_LINE + " suffix").orElseThrow();

        assertTrue(reason.startsWith("prefix Current platform"), reason);
        assertTrue(reason.endsWith("darwin 23\" suffix"), reason);
    }
}
