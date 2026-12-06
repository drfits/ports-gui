package com.drfits.ports.portsgui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC19/AC20: the shipped Guard keys match plan §5 in all eight locales. */
class GuardKeyInventoryTest {

    private static final List<String> ADDED = List.of(
            "guard.summary.attention.one", "guard.summary.attention.other",
            "guard.summary.none", "guard.summary.checked",
            "guard.section.environment", "guard.section.compatibility",
            "guard.section.homebrew", "guard.section.health",
            "guard.compat.state.inSync", "guard.compat.state.required",
            "guard.compat.state.unknown",
            "guard.homebrew.state.shadowed.one", "guard.homebrew.state.shadowed.other",
            "guard.homebrew.state.none", "guard.homebrew.state.noneBody",
            "guard.health.state.never", "guard.health.state.running",
            "guard.health.state.failed", "guard.health.failedLead", "guard.health.failedNote",
            "guard.health.safety", "guard.output.title", "guard.output.lines",
            "guard.output.collecting", "guard.refresh");

    private static final List<String> STRUCTURAL = List.of(
            "guard.homebrew.state.noHomebrew", "guard.homebrew.state.macPortsWins",
            "guard.homebrew.state.unknown", "guard.homebrew.calm.noneTitle",
            "guard.homebrew.calm.unknownTitle", "guard.homebrew.calm.unknownBody",
            "guard.health.state.broken.one", "guard.health.state.broken.other",
            "guard.health.state.healthy", "guard.health.state.warnings",
            "guard.health.state.unknown", "guard.health.result.healthy",
            "guard.health.result.broken.one", "guard.health.result.broken.other",
            "guard.health.result.warnings", "guard.health.result.unknown",
            "guard.health.lastGood", "guard.health.run", "guard.health.copyReport",
            "guard.health.runningLine", "guard.health.failedLeadNone",
            "guard.output.lastAttempt");

    private static final List<String> KEPT = List.of(
            "guard.title",
            "guard.age.justNow", "guard.age.minutes", "guard.age.hours", "guard.age.days",
            "guard.age.stale",
            "guard.health.never", "guard.health.affected", "guard.health.repair",
            "guard.action.repair",
            "guard.health.copyDone", "guard.health.copyEmpty",
            "guard.homebrew.column.binary", "guard.homebrew.column.winning",
            "guard.homebrew.column.shadowed", "guard.homebrew.noHomebrew",
            "guard.homebrew.noHomebrewBody", "guard.homebrew.loading", "guard.homebrew.note",
            "guard.trace.toggle", "guard.trace.shellFallback", "guard.trace.noFiles",
            "guard.trace.checked", "guard.trace.checkedNone", "guard.trace.winner",
            "guard.trace.winnerNoLine", "guard.trace.related", "guard.trace.relatedNoLine",
            "guard.trace.noMatch", "guard.trace.pathOrder", "guard.trace.pathOrderEmpty",
            "guard.trace.explain", "guard.trace.snippetComment", "guard.trace.note",
            "guard.migration.explanation.ok", "guard.migration.explanation.required",
            "guard.migration.explanation.unknown",
            "guard.migration.row.hostOs", "guard.migration.row.sdkTarget",
            "guard.migration.row.basePrefix",
            "guard.migration.value.hostOs", "guard.migration.value.sdkTarget",
            "guard.migration.value.prefixUnknown", "guard.migration.note",
            "guard.env.loading", "guard.env.unknown", "guard.env.notDetected",
            "guard.env.row.macOs", "guard.env.row.macPorts", "guard.env.row.xcode",
            "guard.env.row.portIndex", "guard.env.row.tcl", "guard.env.row.shell",
            "guard.env.source.rsync", "guard.env.source.tree");

    private static final List<String> DROPPED = List.of(
            "guard.subtitle",
            "guard.chip.baseInSync", "guard.chip.baseOutdated", "guard.chip.shadowed.one",
            "guard.chip.shadowed.other", "guard.chip.shadowedNone",
            "guard.chip.diagnoseHealthy", "guard.chip.diagnoseWarnings",
            "guard.chip.diagnoseBroken.one", "guard.chip.diagnoseBroken.other",
            "guard.chip.diagnoseNever",
            "guard.cards.environment", "guard.cards.migration", "guard.cards.homebrew",
            "guard.cards.health", "guard.cards.environmentBody", "guard.cards.migrationBody",
            "guard.cards.homebrewBody", "guard.cards.healthBody", "guard.card.pending",
            "guard.homebrew.badge.shadowed", "guard.homebrew.column.status",
            "guard.homebrew.status.shadowed", "guard.homebrew.status.macPortsWins",
            "guard.homebrew.showAll", "guard.homebrew.showFewer", "guard.homebrew.emptyTable",
            "guard.health.repairTarget", "guard.health.badge.warning",
            "guard.health.summaryRunning", "guard.health.runFailed", "guard.health.failed",
            "guard.health.running", "guard.health.diagnose", "guard.health.copy",
            "guard.migration.headline.ok", "guard.migration.headline.required",
            "guard.migration.headline.unknown", "guard.migration.badge.ok",
            "guard.migration.badge.required", "guard.migration.badge.unknown",
            "guard.migration.value.ok", "guard.migration.value.required",
            "guard.migration.value.unknown", "guard.migration.value.unavailable",
            "guard.migration.row.migration", "guard.migration.recheck");

    @Test
    void guardKeyInventoryMatchesPlanSectionFive() throws IOException {
        Map<String, List<String>> rows = sourceRows();
        Set<String> classified = new LinkedHashSet<>();
        for (String key : ADDED) {
            assertTrue(rows.containsKey(key), key + " must be added");
            classified.add(key);
        }
        for (String key : STRUCTURAL) {
            assertTrue(rows.containsKey(key), key + " is a structural addition");
            classified.add(key);
        }
        for (String key : KEPT) {
            assertTrue(rows.containsKey(key), key + " must be kept");
            classified.add(key);
        }
        for (String key : DROPPED) {
            assertFalse(rows.containsKey(key), key + " must be dropped");
        }
        assertEquals(ADDED.size(), 25);
        assertEquals(STRUCTURAL.size(), 22);
        assertEquals(DROPPED.size(), 47);
        for (String key : rows.keySet()) {
            if (key.startsWith("guard.")) {
                assertTrue(classified.contains(key), key + " is unclassified (dead guard key)");
            }
        }
        for (List<String> values : rows.values()) {
            assertEquals(8, values.size(), "eight locale columns");
            for (String value : values) {
                assertFalse(value.isBlank(), "every locale column carries a value");
            }
        }
    }

    @Test
    void droppedKeysAreNotReferencedInMainSources() throws IOException {
        StringBuilder sources = new StringBuilder();
        try (Stream<Path> files = Files.walk(Path.of("src", "main"))) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (name.endsWith(".java") || name.endsWith(".fxml")
                        || name.endsWith(".properties") || name.endsWith(".css")) {
                    sources.append(Files.readString(file, StandardCharsets.UTF_8)).append('\n');
                }
            }
        }
        String content = sources.toString();
        for (String key : DROPPED) {
            Pattern token = Pattern.compile(
                    "(?<![A-Za-z0-9_.])" + Pattern.quote(key) + "(?![A-Za-z0-9_.])");
            assertFalse(token.matcher(content).find(), key + " is still referenced under src/main");
        }
    }

    private static Map<String, List<String>> sourceRows() throws IOException {
        List<String> lines = Files.readAllLines(Path.of("locales", "messages.tsv"),
                StandardCharsets.UTF_8);
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isEmpty() || line.equals("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            rows.put(cells[0], List.of(cells).subList(1, cells.length));
        }
        return rows;
    }
}
