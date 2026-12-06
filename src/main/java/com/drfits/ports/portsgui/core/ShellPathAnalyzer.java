package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Read-only reconstruction of the PATH a macOS login shell would build from its startup files.
 *
 * <p>The analyzer never runs a shell and never writes: it reads {@code /etc/paths},
 * {@code /etc/paths.d/*} and the startup files of the shell named by {@code SHELL}, records every
 * mention of a MacPorts/Homebrew directory with its 1-based line number, and compares the derived
 * precedence with the runtime {@code PATH}. Missing, unreadable, oversized and non-regular files
 * are reported as statuses and skipped, so one bad file never fails the analysis.
 *
 * <p>All inputs (environment, home, OS version, filesystem root) are injected, which makes the
 * class deterministic and testable without touching the real home directory. Output is bounded.
 */
public final class ShellPathAnalyzer {

    /** Files at or above this size are skipped. */
    static final long MAX_FILE_BYTES = 256L * 1024;
    static final int MAX_MENTIONS = 64;
    static final int MAX_PATHS_D_FILES = 32;
    static final int MAX_PATHS_D_CANDIDATES = 128;
    static final int MAX_RUNTIME_ENTRIES = 128;

    private static final String[] TOKENS = {
        "/opt/local/bin", "/opt/homebrew/bin", "/usr/local/bin", "brew shellenv"
    };

    /** Login shell whose startup files are simulated. */
    public enum Shell {
        ZSH,
        BASH,
        FISH
    }

    /** What a matched token points at. */
    public enum MatchKind {
        MACPORTS,
        HOMEBREW_ARM,
        HOMEBREW_INTEL,
        BREW_SHELLENV
    }

    /** Outcome of inspecting one candidate startup file. */
    public enum FileStatus {
        READ,
        MISSING,
        NOT_REGULAR,
        TOO_LARGE,
        UNREADABLE
    }

    /** One candidate file in precedence order. */
    public record StartupFile(Path path, FileStatus status) {
    }

    /** One token occurrence in a startup file; {@code line} is 1-based. */
    public record PathMention(MatchKind kind, String token, Path file, int line) {
    }

    /** A directory in the derived startup order and whether the runtime PATH contains it. */
    public record EffectiveEntry(String directory, boolean inRuntimePath, Path file, int line) {
    }

    /** Complete bounded result of one analysis. */
    public record Report(Shell shell,
                         boolean modernMacOs,
                         List<StartupFile> files,
                         List<PathMention> mentions,
                         List<EffectiveEntry> effectivePath,
                         List<String> runtimePath,
                         boolean truncated) {

        public Report {
            files = List.copyOf(files);
            mentions = List.copyOf(mentions);
            effectivePath = List.copyOf(effectivePath);
            runtimePath = List.copyOf(runtimePath);
        }
    }

    private final Map<String, String> env;
    private final Path home;
    private final String osVersion;
    private final Path root;

    public ShellPathAnalyzer(Map<String, String> env, Path home, String osVersion, Path root) {
        this.env = env == null ? Map.of() : Map.copyOf(env);
        this.home = home == null ? Path.of("") : home;
        this.osVersion = osVersion == null ? "" : osVersion;
        this.root = root == null ? Path.of("/") : root;
    }

    /** Production instance bound to the current process environment and filesystem root. */
    public static ShellPathAnalyzer system() {
        return new ShellPathAnalyzer(System.getenv(),
                Path.of(System.getProperty("user.home", "")),
                System.getProperty("os.version", ""),
                Path.of("/"));
    }

    /**
     * Runs one analysis. Never throws for a missing or unreadable file and never launches a
     * process.
     */
    public Report analyze() {
        boolean modern = isModernMacOs(osVersion);
        Shell shell = detectShell(modern);

        List<StartupFile> files = new ArrayList<>();
        List<PathMention> mentions = new ArrayList<>();
        boolean[] truncated = {false};

        for (Path path : chain(shell, modern, truncated)) {
            inspect(path, files, mentions, truncated);
        }

        List<String> runtimePath = runtimePath(truncated);
        List<EffectiveEntry> effective = effective(mentions, runtimePath);
        return new Report(shell, modern, files, mentions, effective, runtimePath, truncated[0]);
    }

    private Shell detectShell(boolean modern) {
        return fromPath(env.getOrDefault("SHELL", ""))
                .orElse(modern ? Shell.ZSH : Shell.BASH);
    }

    /**
     * Shell flavour for an explicit executable path, used by the environment probe too. Empty when
     * the path is blank or names a shell other than zsh, bash or fish.
     */
    public static Optional<Shell> fromPath(String path) {
        if (path == null) {
            return Optional.empty();
        }
        String raw = path.strip();
        String name = raw.substring(raw.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        if (name.contains("zsh")) {
            return Optional.of(Shell.ZSH);
        }
        if (name.contains("bash")) {
            return Optional.of(Shell.BASH);
        }
        if (name.contains("fish")) {
            return Optional.of(Shell.FISH);
        }
        return Optional.empty();
    }

    private List<Path> chain(Shell shell, boolean modern, boolean[] truncated) {
        List<Path> chain = new ArrayList<>();
        chain.add(root.resolve("etc/paths"));
        chain.addAll(pathsD(truncated));
        switch (shell) {
            case ZSH -> {
                chain.add(root.resolve("etc/zprofile"));
                chain.add(home.resolve(".zprofile"));
                chain.add(root.resolve("etc/zshrc"));
                chain.add(home.resolve(".zshrc"));
            }
            case BASH -> {
                chain.add(root.resolve("etc/profile"));
                chain.add(firstBashLoginFile());
                chain.add(home.resolve(".bashrc"));
            }
            case FISH -> chain.add(home.resolve(".config/fish/config.fish"));
        }
        return chain;
    }

    /** Bash reads only the first existing of the three login files. */
    private Path firstBashLoginFile() {
        List<Path> candidates = List.of(
                home.resolve(".bash_profile"),
                home.resolve(".bash_login"),
                home.resolve(".profile"));
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return candidates.get(0);
    }

    private List<Path> pathsD(boolean[] truncated) {
        Path dir = root.resolve("etc/paths.d");
        List<Path> found = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                if (found.size() >= MAX_PATHS_D_CANDIDATES) {
                    truncated[0] = true;
                    break;
                }
                if (Files.isRegularFile(entry)) {
                    found.add(entry);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            return List.of();
        }
        found.sort(Comparator.comparing(path -> path.getFileName().toString()));
        if (found.size() > MAX_PATHS_D_FILES) {
            truncated[0] = true;
            return List.copyOf(found.subList(0, MAX_PATHS_D_FILES));
        }
        return found;
    }

    private void inspect(Path path,
                         List<StartupFile> files,
                         List<PathMention> mentions,
                         boolean[] truncated) {
        FileStatus status;
        if (!Files.exists(path)) {
            status = FileStatus.MISSING;
        } else if (!Files.isRegularFile(path)) {
            status = FileStatus.NOT_REGULAR;
        } else {
            status = readLines(path, mentions, truncated);
        }
        files.add(new StartupFile(path, status));
    }

    private FileStatus readLines(Path path, List<PathMention> mentions, boolean[] truncated) {
        try {
            if (Files.size(path) >= MAX_FILE_BYTES) {
                return FileStatus.TOO_LARGE;
            }
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                if (scanLine(path, i + 1, lines.get(i), mentions, truncated)) {
                    return FileStatus.READ;
                }
            }
            return FileStatus.READ;
        } catch (IOException | RuntimeException e) {
            return FileStatus.UNREADABLE;
        }
    }

    /** Records tokens on one line; returns true once the mention cap was hit. */
    private static boolean scanLine(Path file,
                                    int line,
                                    String text,
                                    List<PathMention> mentions,
                                    boolean[] truncated) {
        for (int i = 0; i < TOKENS.length; i++) {
            String token = TOKENS[i];
            if (text.contains(token)) {
                if (mentions.size() >= MAX_MENTIONS) {
                    truncated[0] = true;
                    return true;
                }
                mentions.add(new PathMention(kindOf(token), token, file, line));
            }
        }
        return false;
    }

    private static MatchKind kindOf(String token) {
        return switch (token) {
            case "/opt/local/bin" -> MatchKind.MACPORTS;
            case "/opt/homebrew/bin" -> MatchKind.HOMEBREW_ARM;
            case "/usr/local/bin" -> MatchKind.HOMEBREW_INTEL;
            default -> MatchKind.BREW_SHELLENV;
        };
    }

    /** Prepend semantics: later files override earlier ones; duplicates collapse. */
    private static List<EffectiveEntry> effective(List<PathMention> mentions, List<String> runtimePath) {
        List<PathMention> ordered = new ArrayList<>();
        for (PathMention mention : mentions) {
            if (mention.kind() == MatchKind.BREW_SHELLENV) {
                continue;
            }
            ordered.removeIf(existing -> existing.token().equals(mention.token()));
            ordered.add(0, mention);
        }
        List<EffectiveEntry> entries = new ArrayList<>(ordered.size());
        for (PathMention mention : ordered) {
            entries.add(new EffectiveEntry(mention.token(),
                    runtimePath.contains(mention.token()),
                    mention.file(),
                    mention.line()));
        }
        return entries;
    }

    private List<String> runtimePath(boolean[] truncated) {
        String raw = env.getOrDefault("PATH", "");
        LinkedHashSet<String> entries = new LinkedHashSet<>();
        for (String part : raw.split(java.io.File.pathSeparator, -1)) {
            String trimmed = part.strip();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (entries.size() >= MAX_RUNTIME_ENTRIES) {
                truncated[0] = true;
                break;
            }
            entries.add(trimmed);
        }
        return List.copyOf(entries);
    }

    /** macOS 10.15 and newer default to zsh; 10.14 and older default to bash. */
    static boolean isModernMacOs(String osVersion) {
        if (osVersion == null || osVersion.isBlank()) {
            return true;
        }
        String[] parts = osVersion.trim().split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            if (major > 10) {
                return true;
            }
            if (major < 10) {
                return false;
            }
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return minor >= 15;
        } catch (RuntimeException e) {
            return true;
        }
    }
}
