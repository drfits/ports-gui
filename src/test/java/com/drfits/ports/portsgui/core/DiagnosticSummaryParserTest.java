package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiagnosticSummaryParserTest {

    @Test
    void healthyDiagnoseHasNoFindings() {
        DiagnosticSummary summary = DiagnosticSummaryParser.parse(fixture("diagnose-healthy.txt"));

        assertEquals(DiagnosticSummary.Status.HEALTHY, summary.status());
        assertTrue(summary.healthy());
        assertEquals(0, summary.warnings());
        assertEquals(0, summary.brokenLinks());
        assertTrue(summary.affectedPorts().isEmpty());
        assertEquals(DiagnosticSummary.RepairHint.NONE, summary.repairHint());
        assertFalse(summary.truncated());
    }

    @Test
    void diagnoseWarningsAreCountedWithoutInventingPorts() {
        DiagnosticSummary summary = DiagnosticSummaryParser.parse(fixture("diagnose-warnings.txt"));

        assertEquals(DiagnosticSummary.Status.WARNINGS, summary.status());
        assertEquals(5, summary.warnings());
        assertEquals(0, summary.brokenLinks());
        assertTrue(summary.affectedPorts().isEmpty());
        assertEquals("", summary.repairMessageKey());
    }

    @Test
    void missingFileWarningBecomesBrokenLinkAndReactivationHint() {
        DiagnosticSummary summary =
                DiagnosticSummaryParser.parse(fixture("diagnose-broken-file.txt"));

        assertEquals(DiagnosticSummary.Status.BROKEN, summary.status());
        assertEquals(1, summary.warnings());
        assertEquals(1, summary.brokenLinks());
        assertEquals(List.of("openldap"), summary.affectedPorts());
        assertEquals(DiagnosticSummary.RepairHint.REACTIVATE, summary.repairHint());
    }

    @Test
    void permissionErrorIsNeverHealthy() {
        DiagnosticSummary summary = DiagnosticSummaryParser.parse(List.of(
                "Warning: Insufficient privileges to write to MacPorts install prefix."));

        assertEquals(DiagnosticSummary.Status.PERMISSION_DENIED, summary.status());
        assertFalse(summary.healthy());
        assertEquals(1, summary.warnings());
        assertEquals(DiagnosticSummary.RepairHint.PRIVILEGES, summary.repairHint());
    }

    @Test
    void emptyAndMissingOutputStaysEmpty() {
        DiagnosticSummary empty = DiagnosticSummaryParser.parse(fixture("empty.txt"));
        DiagnosticSummary missing = DiagnosticSummaryParser.parse(null);

        assertEquals(DiagnosticSummary.Status.EMPTY, empty.status());
        assertFalse(empty.healthy());
        assertEquals(DiagnosticSummary.Status.EMPTY, missing.status());
    }

    @Test
    void garbageOnlyOutputIsUnknownNotHealthy() {
        DiagnosticSummary summary = DiagnosticSummaryParser.parse(fixture("mixed-garbage.txt"));

        assertEquals(DiagnosticSummary.Status.UNKNOWN, summary.status());
        assertFalse(summary.healthy());
        assertEquals(0, summary.warnings());
        assertTrue(summary.affectedPorts().isEmpty());
    }

    @Test
    void affectedPortsAreCappedInFirstSeenOrder() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < DiagnosticSummary.MAX_PORTS + 10; i++) {
            lines.add("Warning: couldn't find file '/opt/local/x' for port '"
                    + String.format("port%02d", i) + "'. Please deactivate and reactivate.");
        }

        DiagnosticSummary summary = DiagnosticSummaryParser.parse(lines);

        assertEquals(DiagnosticSummary.Status.BROKEN, summary.status());
        assertEquals(DiagnosticSummary.MAX_PORTS, summary.affectedPorts().size());
        assertEquals("port00", summary.affectedPorts().get(0));
        assertEquals("port49", summary.affectedPorts().get(DiagnosticSummary.MAX_PORTS - 1));
        assertEquals(DiagnosticSummary.MAX_PORTS + 10, summary.brokenLinks());
        assertTrue(summary.truncated());
    }

    @Test
    void everyEnumKeyResolvesInEnglish() {
        Messages messages = Messages.english();

        for (DiagnosticSummary.Status status : DiagnosticSummary.Status.values()) {
            assertFalse(messages.t(status.messageKey()).isBlank(), status.name());
        }
        for (DiagnosticSummary.RepairHint hint : DiagnosticSummary.RepairHint.values()) {
            if (hint != DiagnosticSummary.RepairHint.NONE) {
                assertFalse(messages.t(hint.messageKey()).isBlank(), hint.name());
            }
        }
    }

    private static List<String> fixture(String name) {
        URL resource = DiagnosticSummaryParserTest.class.getResource("/fixtures/diagnostics/" + name);
        if (resource == null) {
            throw new IllegalStateException("missing fixture " + name);
        }
        try {
            return Files.readAllLines(Path.of(resource.toURI()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
