package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Profile format contract: export text, tolerant comments, strict validation and the split. */
class MyAppsProfileTest {

    @TempDir
    Path temp;

    @Test
    void serializeWritesHeaderAndSortedPortsWithActiveVariants() {
        String text = MyAppsProfile.serialize(List.of(
                new MyAppsProfile.Entry("zlib", List.of()),
                new MyAppsProfile.Entry("git", List.of("+credential-osxkeychain", "+docs"))),
                LocalDate.of(2026, 11, 26));

        assertEquals("""
                # Ports GUI – My Apps
                # Generated 2026-11-26
                #
                git +credential-osxkeychain +docs
                zlib
                """, text);
    }

    @Test
    void serializeWithoutPortsKeepsOnlyTheHeader() {
        assertEquals("# Ports GUI – My Apps\n# Generated 2026-11-26\n#\n",
                MyAppsProfile.serialize(List.of(), LocalDate.of(2026, 11, 26)));
    }

    @Test
    void parseIgnoresCommentsBlankLinesAndBomAndMergesDuplicateVariants() {
        MyAppsProfile.Result result = MyAppsProfile.parse(
                "\uFEFF# Ports GUI – My Apps\n\n  # note\n"
                        + "git +universal\nzlib\ngit +docs +universal\n");

        assertTrue(result.loaded());
        assertEquals(List.of(
                new MyAppsProfile.Entry("git", List.of("+universal", "+docs")),
                new MyAppsProfile.Entry("zlib", List.of())), result.entries());
    }

    @Test
    void parseRejectsAnInvalidPortName() {
        assertEquals(MyAppsProfile.Problem.MALFORMED,
                MyAppsProfile.parse("git\n../evil +x\n").problem());
    }

    @Test
    void parseRejectsAnInvalidVariantToken() {
        assertEquals(MyAppsProfile.Problem.MALFORMED,
                MyAppsProfile.parse("git +universal variant\n").problem());
        assertEquals(MyAppsProfile.Problem.MALFORMED,
                MyAppsProfile.parse("git -x11\n").problem());
    }

    @Test
    void parseReportsEmptyForCommentOnlyAndBlankFiles() {
        assertEquals(MyAppsProfile.Problem.EMPTY, MyAppsProfile.parse("# only\n\n").problem());
        assertEquals(MyAppsProfile.Problem.EMPTY, MyAppsProfile.parse("").problem());
    }

    @Test
    void parseRejectsMoreEntriesThanTheBound() {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index <= MyAppsProfile.MAX_ENTRIES; index++) {
            text.append("port").append(index).append('\n');
        }
        assertEquals(MyAppsProfile.Problem.TOO_LARGE,
                MyAppsProfile.parse(text.toString()).problem());
    }

    @Test
    void readMapsMissingOversizedAndValidFiles() throws IOException {
        assertEquals(MyAppsProfile.Problem.UNREADABLE,
                MyAppsProfile.read(temp.resolve("missing.txt")).problem());

        Path huge = Files.writeString(temp.resolve("huge.txt"),
                "x".repeat(MyAppsProfile.MAX_BYTES + 1), StandardCharsets.UTF_8);
        assertEquals(MyAppsProfile.Problem.TOO_LARGE, MyAppsProfile.read(huge).problem());

        Path valid = Files.writeString(temp.resolve("list.txt"), "git +universal\n",
                StandardCharsets.UTF_8);
        MyAppsProfile.Result result = MyAppsProfile.read(valid);
        assertTrue(result.loaded());
        assertEquals(List.of(new MyAppsProfile.Entry("git", List.of("+universal"))),
                result.entries());

        assertFalse(MyAppsProfile.read(temp).loaded(), "a directory is not a profile");
    }

    @Test
    void fromInstalledUsesOnlyActiveBuildsAndSplitsTheirVariants() {
        List<MyAppsProfile.Entry> entries = MyAppsProfile.fromInstalled(List.of(
                new PortEntry("zlib", "1.3.1_0", true),
                new PortEntry("git", "2.47.0_0+universal+docs", true),
                new PortEntry("git", "2.46.0_0+old", false),
                new PortEntry("aom", "3.15.1_0", false)));

        assertEquals(List.of(
                new MyAppsProfile.Entry("git", List.of("+universal", "+docs")),
                new MyAppsProfile.Entry("zlib", List.of())), entries);
    }

    @Test
    void planSplitsInstallableAndAlreadyInstalledAndCountsFound() {
        MyAppsProfile.Plan plan = MyAppsProfile.plan(List.of(
                new MyAppsProfile.Entry("git", List.of()),
                new MyAppsProfile.Entry("zlib", List.of("+universal")),
                new MyAppsProfile.Entry("wget", List.of())), Set.of("zlib", "curl"));

        assertEquals(3, plan.found());
        assertEquals(List.of("zlib"), plan.alreadyInstalled());
        assertEquals(List.of("git", "wget"),
                plan.installable().stream().map(MyAppsProfile.Entry::name).toList());
    }

    @Test
    void planCountsTwelveFoundNineInstalledAndThreeToInstall() {
        List<MyAppsProfile.Entry> entries = java.util.stream.IntStream.rangeClosed(1, 12)
                .mapToObj(index -> new MyAppsProfile.Entry("port" + index, List.of()))
                .toList();
        List<String> installed = java.util.stream.IntStream.rangeClosed(1, 9)
                .mapToObj(index -> "port" + index)
                .toList();

        MyAppsProfile.Plan plan = MyAppsProfile.plan(entries, installed);

        assertEquals(12, plan.found());
        assertEquals(9, plan.alreadyInstalled().size());
        assertEquals(3, plan.installable().size());
    }

    @Test
    void entryRejectsInvalidNamesAndCapsVariantCount() {
        assertEquals(MyAppsProfile.MAX_VARIANTS,
                new MyAppsProfile.Entry("git", java.util.stream.IntStream
                        .rangeClosed(1, MyAppsProfile.MAX_VARIANTS + 5)
                        .mapToObj(index -> "+v" + index).toList()).variants().size());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new MyAppsProfile.Entry("bad name", List.of()));
    }
}
