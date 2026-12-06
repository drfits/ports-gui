package com.drfits.ports.portsgui.ui.guard;

import com.drfits.ports.portsgui.core.HomebrewConflicts;
import com.drfits.ports.portsgui.core.ShellPathAnalyzer;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PATH trace view model (#78): shells, multiple matches, honest no-match and unknown lines. */
class ShellPathTraceModelTest {

    private static final Path HOME = Path.of("/Users/example");

    private static ShellPathAnalyzer.StartupFile read(Path file) {
        return new ShellPathAnalyzer.StartupFile(file, ShellPathAnalyzer.FileStatus.READ);
    }

    private static ShellPathAnalyzer.Report report(ShellPathAnalyzer.Shell shell,
                                                   List<ShellPathAnalyzer.StartupFile> files,
                                                   List<ShellPathAnalyzer.EffectiveEntry> effective,
                                                   List<String> runtime) {
        return new ShellPathAnalyzer.Report(shell, true, files, List.of(), effective, runtime,
                false);
    }

    private static ShellPathAnalyzer.Report zsh() {
        Path zprofile = HOME.resolve(".zprofile");
        Path zshrc = HOME.resolve(".zshrc");
        return report(ShellPathAnalyzer.Shell.ZSH,
                List.of(read(Path.of("/etc/paths")), read(zprofile), read(zshrc)),
                List.of(new ShellPathAnalyzer.EffectiveEntry("/opt/homebrew/bin", true, zshrc, 14),
                        new ShellPathAnalyzer.EffectiveEntry("/opt/local/bin", true, zprofile, 3)),
                List.of("/opt/homebrew/bin", "/opt/local/bin"));
    }

    private static HomebrewConflicts conflicts(ShellPathAnalyzer.Report report) {
        return new HomebrewConflicts(true, List.of("/opt/homebrew/bin"), List.of(), false, report);
    }

    @Test
    void zshNamesTheWinningFileAndOneBasedLine() {
        ShellPathTraceModel model =
                ShellPathTraceModel.of(conflicts(zsh()), HOME);

        assertTrue(model.isAvailable());
        assertEquals("zsh", model.shell());
        ShellPathTraceModel.Entry winner = model.winner().orElseThrow();
        assertEquals("/opt/homebrew/bin", winner.directory());
        assertEquals("~/.zshrc", winner.file());
        assertEquals(14, winner.line());
        assertTrue(winner.hasLine());
        ShellPathTraceModel.Entry earlier = model.related().get(0);
        assertEquals("~/.zprofile", earlier.file());
        assertEquals(3, earlier.line());
        assertTrue(model.checkedFiles().contains("~/.zshrc"));
        assertTrue(model.snippet().startsWith("export PATH="));
    }

    @Test
    void bashUsesItsLoginFileAndExportSnippet() {
        Path profile = HOME.resolve(".bash_profile");
        ShellPathTraceModel model = ShellPathTraceModel.of(conflicts(
                report(ShellPathAnalyzer.Shell.BASH, List.of(read(profile)),
                        List.of(new ShellPathAnalyzer.EffectiveEntry("/opt/local/bin", true,
                                profile, 2)),
                        List.of("/opt/local/bin"))), HOME);

        assertEquals("bash", model.shell());
        assertEquals("~/.bash_profile", model.winner().orElseThrow().file());
        assertEquals(2, model.winner().orElseThrow().line());
        assertTrue(model.related().isEmpty());
        assertTrue(model.snippet().contains("/opt/local/bin"));
    }

    @Test
    void fishUsesTheFishSetSnippet() {
        Path config = HOME.resolve(".config/fish/config.fish");
        ShellPathTraceModel model = ShellPathTraceModel.of(conflicts(
                report(ShellPathAnalyzer.Shell.FISH, List.of(read(config)),
                        List.of(new ShellPathAnalyzer.EffectiveEntry("/opt/homebrew/bin", false,
                                config, 5)),
                        List.of())), HOME);

        assertEquals("fish", model.shell());
        assertTrue(model.snippet().startsWith("set -gx PATH /opt/local/bin"));
        assertFalse(model.isRuntimeTruncated());
    }

    @Test
    void multipleMatchesStayBoundedAndKeepPrecedenceOrder() {
        Path zshrc = HOME.resolve(".zshrc");
        List<ShellPathAnalyzer.EffectiveEntry> effective = new ArrayList<>();
        for (int i = 0; i < ShellPathTraceModel.MAX_ENTRIES + 2; i++) {
            effective.add(new ShellPathAnalyzer.EffectiveEntry(
                    i % 2 == 0 ? "/opt/homebrew/bin" : "/opt/local/bin", false, zshrc, i + 1));
        }
        ShellPathTraceModel model = ShellPathTraceModel.of(conflicts(
                report(ShellPathAnalyzer.Shell.ZSH, List.of(read(zshrc)), effective, List.of())),
                HOME);

        assertEquals(ShellPathTraceModel.MAX_ENTRIES, model.entries().size());
        assertEquals(1, model.winner().orElseThrow().line());
        assertEquals(ShellPathTraceModel.MAX_ENTRIES - 1, model.related().size());
    }

    @Test
    void noMatchIsHonestAndKeepsCheckedFilesAndPathOrder() {
        ShellPathTraceModel model = ShellPathTraceModel.of(conflicts(
                report(ShellPathAnalyzer.Shell.ZSH,
                        List.of(read(HOME.resolve(".zprofile")), read(HOME.resolve(".zshrc"))),
                        List.of(), List.of("/usr/bin", "/bin"))), HOME);

        assertTrue(model.isAvailable());
        assertFalse(model.hasMatch());
        assertTrue(model.winner().isEmpty());
        assertTrue(model.related().isEmpty());
        assertEquals(List.of("~/.zprofile", "~/.zshrc"), model.checkedFiles());
        assertEquals(List.of("/usr/bin", "/bin"), model.runtimePath());
    }

    @Test
    void unknownOrNegativeLineIsCarriedAsUnknownAndNeverPositive() {
        Path zshrc = HOME.resolve(".zshrc");
        ShellPathTraceModel model = ShellPathTraceModel.of(conflicts(
                report(ShellPathAnalyzer.Shell.ZSH, List.of(read(zshrc)),
                        List.of(new ShellPathAnalyzer.EffectiveEntry("/opt/homebrew/bin", false,
                                zshrc, 0),
                                new ShellPathAnalyzer.EffectiveEntry("/opt/local/bin", false,
                                        zshrc, -7)),
                        List.of())), HOME);

        for (ShellPathTraceModel.Entry entry : model.entries()) {
            assertEquals(0, entry.line());
            assertFalse(entry.hasLine());
        }
    }

    @Test
    void missingAnalysisIsHiddenAndRuntimePathIsBounded() {
        assertFalse(ShellPathTraceModel.of(null, HOME).isAvailable());
        assertFalse(ShellPathTraceModel.of(HomebrewConflicts.empty(), HOME).isAvailable());

        List<String> runtime = new ArrayList<>();
        for (int i = 0; i < ShellPathTraceModel.MAX_PATH_ENTRIES + 2; i++) {
            runtime.add("/dir" + i);
        }
        ShellPathTraceModel model = ShellPathTraceModel.of(conflicts(
                report(ShellPathAnalyzer.Shell.ZSH, List.of(read(Path.of("/etc/zprofile"))),
                        List.of(), runtime)), HOME);

        assertEquals(ShellPathTraceModel.MAX_PATH_ENTRIES, model.runtimePath().size());
        assertTrue(model.isRuntimeTruncated());
        assertEquals("/etc/zprofile", model.checkedFiles().get(0));
    }
}
