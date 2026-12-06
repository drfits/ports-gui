package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.ShellPathAnalyzer;

import java.nio.file.Path;
import java.util.List;

/** Deterministic #79 reports for Guard UI tests (#78); paths use the test home directory. */
final class ShellPathTraceFixture {

    private ShellPathTraceFixture() {
    }

    static ShellPathAnalyzer.Report zsh(Path home) {
        Path zprofile = home.resolve(".zprofile");
        Path zshrc = home.resolve(".zshrc");
        return new ShellPathAnalyzer.Report(
                ShellPathAnalyzer.Shell.ZSH, true,
                List.of(new ShellPathAnalyzer.StartupFile(zprofile,
                                ShellPathAnalyzer.FileStatus.READ),
                        new ShellPathAnalyzer.StartupFile(zshrc,
                                ShellPathAnalyzer.FileStatus.READ)),
                List.of(new ShellPathAnalyzer.PathMention(ShellPathAnalyzer.MatchKind.MACPORTS,
                                "/opt/local/bin", zprofile, 3),
                        new ShellPathAnalyzer.PathMention(
                                ShellPathAnalyzer.MatchKind.HOMEBREW_ARM,
                                "/opt/homebrew/bin", zshrc, 14)),
                List.of(new ShellPathAnalyzer.EffectiveEntry("/opt/homebrew/bin", true, zshrc, 14),
                        new ShellPathAnalyzer.EffectiveEntry("/opt/local/bin", true, zprofile, 3)),
                List.of("/opt/homebrew/bin", "/opt/local/bin"), false);
    }
}
