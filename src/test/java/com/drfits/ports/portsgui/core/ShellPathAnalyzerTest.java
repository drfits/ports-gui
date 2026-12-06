package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShellPathAnalyzerTest {

    @TempDir
    Path temp;

    private Path root() {
        return temp.resolve("root");
    }

    private Path home() {
        return temp.resolve("home");
    }

    private static Path write(Path file, String... lines) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.write(file, List.of(lines));
    }

    private ShellPathAnalyzer analyzer(Map<String, String> env, String osVersion) {
        return new ShellPathAnalyzer(env, home(), osVersion, root());
    }

    private static Map<String, String> zshEnv() {
        Map<String, String> env = new HashMap<>();
        env.put("SHELL", "/bin/zsh");
        env.put("PATH", "/usr/bin:/bin");
        return env;
    }

    private static List<Path> chain(ShellPathAnalyzer.Report report) {
        return report.files().stream().map(ShellPathAnalyzer.StartupFile::path).toList();
    }

    @Test
    void zshChainKeepsOrderAndRecordsOneBasedLineNumbers() throws IOException {
        write(root().resolve("etc/paths"), "/opt/local/bin");
        write(root().resolve("etc/zprofile"), "export PATH=\"/opt/local/bin:$PATH\"");
        write(home().resolve(".zprofile"), "# macports", "export PATH=\"/opt/local/bin:$PATH\"");
        write(root().resolve("etc/zshrc"), "export PATH=\"/opt/homebrew/bin:$PATH\"");
        write(home().resolve(".zshrc"), "", "eval \"$(brew shellenv)\"");

        ShellPathAnalyzer.Report report = analyzer(zshEnv(), "14.5").analyze();

        assertEquals(ShellPathAnalyzer.Shell.ZSH, report.shell());
        assertTrue(report.modernMacOs());
        assertEquals(List.of(root().resolve("etc/paths"),
                        root().resolve("etc/zprofile"),
                        home().resolve(".zprofile"),
                        root().resolve("etc/zshrc"),
                        home().resolve(".zshrc")),
                chain(report));
        assertEquals(List.of(
                        new ShellPathAnalyzer.PathMention(ShellPathAnalyzer.MatchKind.MACPORTS,
                                "/opt/local/bin", root().resolve("etc/paths"), 1),
                        new ShellPathAnalyzer.PathMention(ShellPathAnalyzer.MatchKind.MACPORTS,
                                "/opt/local/bin", root().resolve("etc/zprofile"), 1),
                        new ShellPathAnalyzer.PathMention(ShellPathAnalyzer.MatchKind.MACPORTS,
                                "/opt/local/bin", home().resolve(".zprofile"), 2),
                        new ShellPathAnalyzer.PathMention(ShellPathAnalyzer.MatchKind.HOMEBREW_ARM,
                                "/opt/homebrew/bin", root().resolve("etc/zshrc"), 1),
                        new ShellPathAnalyzer.PathMention(ShellPathAnalyzer.MatchKind.BREW_SHELLENV,
                                "brew shellenv", home().resolve(".zshrc"), 2)),
                report.mentions());
        assertEquals(2, report.effectivePath().size());
        assertEquals("/opt/homebrew/bin", report.effectivePath().get(0).directory());
        assertEquals("/opt/local/bin", report.effectivePath().get(1).directory());
        assertFalse(report.effectivePath().get(0).inRuntimePath());
        assertFalse(report.effectivePath().get(1).inRuntimePath());
        assertFalse(report.truncated());
    }

    @Test
    void bashReadsOnlyTheFirstExistingLoginFile() throws IOException {
        write(root().resolve("etc/profile"), "#", "#", "export PATH=\"/opt/local/bin:$PATH\"");
        write(home().resolve(".bash_profile"), "# profile");
        write(home().resolve(".bash_login"), "# login");
        write(home().resolve(".profile"), "# legacy");
        write(home().resolve(".bashrc"), "# rc");

        ShellPathAnalyzer.Report report = analyzer(Map.of("SHELL", "/bin/bash"), "10.14.6").analyze();

        assertEquals(ShellPathAnalyzer.Shell.BASH, report.shell());
        assertFalse(report.modernMacOs());
        assertEquals(List.of(root().resolve("etc/paths"),
                        root().resolve("etc/profile"),
                        home().resolve(".bash_profile"),
                        home().resolve(".bashrc")),
                chain(report));
        assertEquals(new ShellPathAnalyzer.PathMention(ShellPathAnalyzer.MatchKind.MACPORTS,
                "/opt/local/bin", root().resolve("etc/profile"), 3), report.mentions().get(0));
    }

    @Test
    void bashFallsBackToBashLoginThenProfile() throws IOException {
        write(home().resolve(".bash_login"), "# login");
        write(home().resolve(".profile"), "# legacy");
        write(home().resolve(".bashrc"), "# rc");

        List<Path> withLogin = chain(analyzer(Map.of("SHELL", "bash"), "13.0").analyze());
        assertTrue(withLogin.contains(home().resolve(".bash_login")));
        assertFalse(withLogin.contains(home().resolve(".profile")));

        Files.delete(home().resolve(".bash_login"));
        List<Path> withProfile = chain(analyzer(Map.of("SHELL", "bash"), "13.0").analyze());
        assertTrue(withProfile.contains(home().resolve(".profile")));
    }

    @Test
    void fishReadsOnlyItsConfigFile() throws IOException {
        write(home().resolve(".config/fish/config.fish"), "#", "set -gx PATH /opt/local/bin $PATH");
        write(home().resolve(".zshrc"), "export PATH=\"/opt/local/bin:$PATH\"");

        ShellPathAnalyzer.Report report = analyzer(Map.of("SHELL", "/usr/local/bin/fish"), "14.5").analyze();

        assertEquals(ShellPathAnalyzer.Shell.FISH, report.shell());
        assertEquals(List.of(root().resolve("etc/paths"),
                        home().resolve(".config/fish/config.fish")),
                chain(report));
        assertEquals(1, report.mentions().size());
        assertEquals(2, report.mentions().get(0).line());
    }

    @Test
    void shellComesFromEnvironmentAndGenerationOnlyAsFallback() {
        assertEquals(ShellPathAnalyzer.Shell.BASH,
                analyzer(Map.of("SHELL", "/bin/bash"), "14.5").analyze().shell());
        assertEquals(ShellPathAnalyzer.Shell.BASH, analyzer(Map.of(), "10.14.6").analyze().shell());
        assertEquals(ShellPathAnalyzer.Shell.ZSH, analyzer(Map.of(), "14.5").analyze().shell());
        assertEquals(ShellPathAnalyzer.Shell.ZSH, analyzer(Map.of(), "").analyze().shell());
    }

    @Test
    void missingFilesAreReportedAndDoNotFail() {
        ShellPathAnalyzer.Report report = analyzer(zshEnv(), "14.5").analyze();

        assertEquals(5, report.files().size());
        assertTrue(report.files().stream()
                .allMatch(file -> file.status() == ShellPathAnalyzer.FileStatus.MISSING));
        assertTrue(report.mentions().isEmpty());
        assertTrue(report.effectivePath().isEmpty());
        assertTrue(report.runtimePath().equals(List.of("/usr/bin", "/bin")));
    }

    @Test
    void oversizedFileIsSkipped() throws IOException {
        write(root().resolve("etc/zshrc"), "#".repeat((int) ShellPathAnalyzer.MAX_FILE_BYTES));

        ShellPathAnalyzer.Report report = analyzer(zshEnv(), "14.5").analyze();

        ShellPathAnalyzer.StartupFile zshrc = report.files().stream()
                .filter(file -> file.path().equals(root().resolve("etc/zshrc")))
                .findFirst().orElseThrow();
        assertEquals(ShellPathAnalyzer.FileStatus.TOO_LARGE, zshrc.status());
        assertTrue(report.mentions().isEmpty());
    }

    @Test
    void unreadableFileIsSkipped() throws IOException {
        Assumptions.assumeTrue(
                java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
        Path zshrc = write(root().resolve("etc/zshrc"), "/opt/local/bin");
        Files.setPosixFilePermissions(zshrc, PosixFilePermissions.fromString("---------"));
        Assumptions.assumeFalse(Files.isReadable(zshrc));

        ShellPathAnalyzer.Report report = analyzer(zshEnv(), "14.5").analyze();

        ShellPathAnalyzer.StartupFile file = report.files().stream()
                .filter(entry -> entry.path().equals(zshrc))
                .findFirst().orElseThrow();
        assertEquals(ShellPathAnalyzer.FileStatus.UNREADABLE, file.status());
        assertTrue(report.mentions().isEmpty());
    }

    @Test
    void symlinksAreFollowedAndBrokenSymlinksAreMissing() throws IOException {
        Path real = write(temp.resolve("real-zshrc"), "#", "/usr/local/bin");
        Files.createDirectories(home());
        Files.createSymbolicLink(home().resolve(".zshrc"), real);
        Files.createSymbolicLink(home().resolve(".zprofile"), temp.resolve("gone"));

        ShellPathAnalyzer.Report report = analyzer(zshEnv(), "14.5").analyze();

        ShellPathAnalyzer.StartupFile zshrc = report.files().stream()
                .filter(file -> file.path().equals(home().resolve(".zshrc")))
                .findFirst().orElseThrow();
        ShellPathAnalyzer.StartupFile zprofile = report.files().stream()
                .filter(file -> file.path().equals(home().resolve(".zprofile")))
                .findFirst().orElseThrow();
        assertEquals(ShellPathAnalyzer.FileStatus.READ, zshrc.status());
        assertEquals(ShellPathAnalyzer.FileStatus.MISSING, zprofile.status());
        assertEquals(1, report.mentions().size());
        assertEquals(2, report.mentions().get(0).line());
    }

    @Test
    void multipleTokensOnOneLineProduceOneMentionEach() throws IOException {
        write(root().resolve("etc/zprofile"),
                "export PATH=\"/opt/local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH\"");

        List<ShellPathAnalyzer.PathMention> mentions = analyzer(zshEnv(), "14.5").analyze().mentions();

        assertEquals(3, mentions.size());
        assertEquals(List.of(ShellPathAnalyzer.MatchKind.MACPORTS,
                        ShellPathAnalyzer.MatchKind.HOMEBREW_ARM,
                        ShellPathAnalyzer.MatchKind.HOMEBREW_INTEL),
                mentions.stream().map(ShellPathAnalyzer.PathMention::kind).toList());
        assertTrue(mentions.stream().allMatch(mention -> mention.line() == 1));
    }

    @Test
    void laterFilesPrependAndDuplicatesCollapse() throws IOException {
        write(root().resolve("etc/paths"), "/opt/local/bin");
        write(home().resolve(".zprofile"), "/opt/local/bin");
        write(home().resolve(".zshrc"), "#", "/opt/homebrew/bin");
        Map<String, String> env = zshEnv();
        env.put("PATH", "/opt/local/bin:/usr/bin");

        ShellPathAnalyzer.Report report = analyzer(env, "14.5").analyze();

        assertEquals(2, report.effectivePath().size());
        ShellPathAnalyzer.EffectiveEntry homebrew = report.effectivePath().get(0);
        ShellPathAnalyzer.EffectiveEntry macports = report.effectivePath().get(1);
        assertEquals("/opt/homebrew/bin", homebrew.directory());
        assertEquals(2, homebrew.line());
        assertFalse(homebrew.inRuntimePath());
        assertEquals("/opt/local/bin", macports.directory());
        assertEquals(home().resolve(".zprofile"), macports.file());
        assertTrue(macports.inRuntimePath());
        assertTrue(report.effectivePath().stream()
                .noneMatch(entry -> entry.directory().equals("brew shellenv")));
    }

    @Test
    void pathsDEntriesAreReadInFileNameOrder() throws IOException {
        write(root().resolve("etc/paths.d/b"), "/opt/homebrew/bin");
        write(root().resolve("etc/paths.d/a"), "/opt/local/bin");

        ShellPathAnalyzer.Report report = analyzer(zshEnv(), "14.5").analyze();

        assertEquals(List.of(root().resolve("etc/paths.d/a"), root().resolve("etc/paths.d/b")),
                chain(report).subList(1, 3));
        assertEquals("/opt/homebrew/bin", report.effectivePath().get(0).directory());
        assertEquals("/opt/local/bin", report.effectivePath().get(1).directory());
    }

    @Test
    void runtimePathIsTrimmedDedupedAndBounded() {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < ShellPathAnalyzer.MAX_RUNTIME_ENTRIES + 5; i++) {
            parts.add("/b" + i);
        }
        parts.add("/b0");
        Map<String, String> env = zshEnv();
        env.put("PATH", " /usr/bin :: " + String.join(":", parts));

        ShellPathAnalyzer.Report report = analyzer(env, "14.5").analyze();

        assertEquals(ShellPathAnalyzer.MAX_RUNTIME_ENTRIES, report.runtimePath().size());
        assertEquals("/usr/bin", report.runtimePath().get(0));
        assertTrue(report.truncated());
    }
}
