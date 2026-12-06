package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HomebrewConflictDetectorTest {

    @TempDir
    Path temp;

    private Path root() {
        return temp.resolve("root");
    }

    private Path home() {
        return temp.resolve("home");
    }

    private static void file(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, "");
    }

    private Path bin(String displayDir, String name) {
        return root().resolve(displayDir.substring(1)).resolve(name);
    }

    private HomebrewConflictDetector detector(String arch,
                                              Map<String, String> env,
                                              ShellPathAnalyzer.Report report) {
        return new HomebrewConflictDetector(env, root(), arch, report);
    }

    private ShellPathAnalyzer.Report loginReport(Map<String, String> env) {
        return new ShellPathAnalyzer(env, home(), "14.5", root()).analyze();
    }

    private void duplicate(boolean homebrew, String name) throws IOException {
        file(bin("/opt/local/bin", name));
        if (homebrew) {
            file(bin("/opt/homebrew/bin", name));
        }
    }

    @Test
    void arm64HomebrewFirstIsShadowedAndUsesDisplayPaths() throws IOException {
        duplicate(true, "python3");
        file(root().resolve("etc/paths"));
        Files.writeString(root().resolve("etc/paths"), "/opt/local/bin\n");
        file(home().resolve(".zprofile"));
        Files.writeString(home().resolve(".zprofile"), "export PATH=\"/opt/homebrew/bin:$PATH\"\n");
        Map<String, String> env = Map.of("SHELL", "/bin/zsh", "PATH", "/usr/bin:/bin");

        HomebrewConflictDetector.Report report =
                detector("aarch64", env, loginReport(env)).detect();

        assertTrue(report.homebrewPresent());
        assertEquals(List.of("/opt/homebrew/bin"), report.homebrewPrefixes());
        HomebrewConflictDetector.Conflict conflict = report.conflicts().get(0);
        assertEquals("python3", conflict.binary());
        assertEquals("/opt/homebrew/bin/python3", conflict.winningPath());
        assertEquals("/opt/local/bin/python3", conflict.shadowedPath());
        assertEquals(HomebrewConflictDetector.Status.SHADOWED, conflict.status());
        assertTrue(conflict.inLoginPath());
        assertFalse(conflict.inRuntimePath());
        assertEquals(1, report.shadowedCount());
    }

    @Test
    void macPortsFirstWinsOnRuntimePath() throws IOException {
        duplicate(true, "curl");

        HomebrewConflictDetector.Report report = detector("arm64",
                Map.of("PATH", "/opt/local/bin:/opt/homebrew/bin"), null).detect();

        HomebrewConflictDetector.Conflict conflict = report.conflicts().get(0);
        assertEquals(HomebrewConflictDetector.Status.MACPORTS_WINS, conflict.status());
        assertEquals("/opt/local/bin/curl", conflict.winningPath());
        assertEquals("/opt/homebrew/bin/curl", conflict.shadowedPath());
        assertTrue(conflict.inRuntimePath());
        assertEquals(0, report.shadowedCount());
    }

    @Test
    void intelPlainLocalBinIsNotHomebrew() throws IOException {
        duplicate(false, "wget");
        file(bin("/usr/local/bin", "wget"));

        HomebrewConflictDetector.Report report = detector("x86_64",
                Map.of("PATH", "/opt/local/bin:/usr/local/bin"), null).detect();

        assertFalse(report.homebrewPresent());
        assertTrue(report.homebrewPrefixes().isEmpty());
        assertTrue(report.conflicts().isEmpty());
    }

    @Test
    void intelCellarDirectoryQualifies() throws IOException {
        duplicate(false, "wget");
        file(bin("/usr/local/bin", "wget"));
        Files.createDirectories(root().resolve("usr/local/Cellar"));

        HomebrewConflictDetector.Report report = detector("x86_64",
                Map.of("PATH", "/usr/local/bin:/opt/local/bin"), null).detect();

        assertTrue(report.homebrewPresent());
        assertEquals(List.of("/usr/local/bin"), report.homebrewPrefixes());
        assertEquals(HomebrewConflictDetector.Status.SHADOWED, report.conflicts().get(0).status());
    }

    @Test
    void cellarSymlinkQualifiesWithoutBrewOrCellarDirectory() throws IOException {
        duplicate(false, "jq");
        Files.createDirectories(root().resolve("opt/cellarstore/Cellar/jq/1.7/bin"));
        file(root().resolve("opt/cellarstore/Cellar/jq/1.7/bin/jq"));
        Path link = bin("/usr/local/bin", "jq");
        try {
            Files.createDirectories(link.getParent());
            Files.createSymbolicLink(link,
                    Path.of("../../../opt/cellarstore/Cellar/jq/1.7/bin/jq"));
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.abort("symlinks unavailable");
        }

        HomebrewConflictDetector.Report report =
                detector("x86_64", Map.of("PATH", "/usr/bin"), null).detect();

        assertTrue(report.homebrewPresent());
        assertEquals(List.of("/usr/local/bin"), report.homebrewPrefixes());
        assertEquals("jq", report.conflicts().get(0).binary());
    }

    @Test
    void noHomebrewPrefixYieldsEmptyReport() throws IOException {
        duplicate(false, "rsync");

        HomebrewConflictDetector.Report report =
                detector("x86_64", Map.of("PATH", "/opt/local/bin"), null).detect();

        assertFalse(report.homebrewPresent());
        assertFalse(report.hasDuplicates());
        assertFalse(report.truncated());
    }

    @Test
    void duplicateAbsentFromEveryPathIsConservative() throws IOException {
        duplicate(true, "git");
        Map<String, String> env = Map.of("SHELL", "/bin/zsh", "PATH", "/usr/bin:/bin");

        HomebrewConflictDetector.Report report = detector("arm64", env, loginReport(env)).detect();

        HomebrewConflictDetector.Conflict conflict = report.conflicts().get(0);
        assertEquals(HomebrewConflictDetector.Status.MACPORTS_WINS, conflict.status());
        assertEquals("/opt/local/bin/git", conflict.winningPath());
        assertFalse(conflict.inRuntimePath());
        assertFalse(conflict.inLoginPath());
    }

    @Test
    void resultListIsCappedAndFlagged() throws IOException {
        for (int i = 0; i < HomebrewConflictDetector.MAX_CONFLICTS + 5; i++) {
            duplicate(true, String.format("tool-%03d", i));
        }

        HomebrewConflictDetector.Report report = detector("arm64",
                Map.of("PATH", "/opt/homebrew/bin:/opt/local/bin"), null).detect();

        assertEquals(HomebrewConflictDetector.MAX_CONFLICTS, report.conflicts().size());
        assertTrue(report.truncated());
        assertEquals("tool-000", report.conflicts().get(0).binary());
    }

    @Test
    void dotEntriesAndBrokenSymlinksAreSkipped() throws IOException {
        duplicate(true, "node");
        file(bin("/opt/homebrew/bin", ".DS_Store"));
        Path broken = bin("/opt/homebrew/bin", "gone");
        try {
            Files.createSymbolicLink(broken, Path.of("missing-target"));
        } catch (IOException | UnsupportedOperationException e) {
            Assumptions.abort("symlinks unavailable");
        }

        HomebrewConflictDetector.Report report = detector("arm64",
                Map.of("PATH", "/opt/homebrew/bin:/opt/local/bin"), null).detect();

        assertEquals(1, report.conflicts().size());
        assertEquals("node", report.conflicts().get(0).binary());
    }
}
