package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Read-only detector of executables that exist in both MacPorts and a qualifying Homebrew prefix.
 *
 * <p>Nothing here starts a process: prefix qualification, directory listings and PATH precedence
 * come from {@link Files} metadata plus the #79 {@link ShellPathAnalyzer} report. Both the runtime
 * {@code PATH} and the simulated login-shell precedence are evaluated, because a GUI app launched
 * from Finder or the Dock inherits a minimal {@code launchd} PATH. Output is bounded and immutable.
 *
 * <p>All filesystem access goes through an injected {@code root} so tests can build a fake prefix,
 * while returned paths are absolute display paths such as {@code /opt/homebrew/bin/foo}.
 */
public final class HomebrewConflictDetector {

    /** Maximum conflicts returned. */
    public static final int MAX_CONFLICTS = 200;
    /** Maximum directory entries inspected per prefix. */
    static final int MAX_DIR_ENTRIES = 4096;
    /** Maximum entries probed when checking whether {@code /usr/local/bin} holds Cellar symlinks. */
    static final int MAX_QUALIFY_PROBES = 64;

    static final String MACPORTS_DIR = "/opt/local/bin";
    static final String HOMEBREW_ARM_DIR = "/opt/homebrew/bin";
    static final String HOMEBREW_INTEL_DIR = "/usr/local/bin";

    /** Which directory a duplicate executable resolves to first. */
    public enum Status {
        /** Homebrew precedes MacPorts, so the MacPorts binary is shadowed. */
        SHADOWED,
        /** MacPorts precedes Homebrew, or precedence is undetermined. */
        MACPORTS_WINS
    }

    /** One duplicate executable and the path that wins. */
    public record Conflict(String binary,
                           String winningPath,
                           String shadowedPath,
                           Status status,
                           boolean inRuntimePath,
                           boolean inLoginPath) {
    }

    /**
     * Complete bounded result; {@code homebrewPresent=false} drives the calm no-Homebrew state.
     * {@code shellPath} is the #79 analysis this detection already ran, so the Guard trace panel
     * (#78) can explain precedence without a second filesystem pass.
     */
    public record Report(boolean homebrewPresent,
                         List<String> homebrewPrefixes,
                         List<Conflict> conflicts,
                         boolean truncated,
                         ShellPathAnalyzer.Report shellPath) {

        public Report {
            homebrewPrefixes = List.copyOf(homebrewPrefixes);
            conflicts = List.copyOf(conflicts);
        }

        public boolean hasDuplicates() {
            return !conflicts.isEmpty();
        }

        /** Number of binaries where Homebrew wins, used by the Guard warning badge. */
        public long shadowedCount() {
            return conflicts.stream().filter(c -> c.status() == Status.SHADOWED).count();
        }
    }

    private final Map<String, String> env;
    private final Path root;
    private final String osArch;
    private final ShellPathAnalyzer.Report shellReport;

    public HomebrewConflictDetector(Map<String, String> env,
                                    Path root,
                                    String osArch,
                                    ShellPathAnalyzer.Report shellReport) {
        this.env = env == null ? Map.of() : Map.copyOf(env);
        this.root = root == null ? Path.of("/") : root;
        this.osArch = osArch == null ? "" : osArch;
        this.shellReport = shellReport;
    }

    /** Production instance: current environment, real filesystem and one #79 analysis. */
    public static HomebrewConflictDetector system() {
        Map<String, String> env = System.getenv();
        ShellPathAnalyzer.Report report = new ShellPathAnalyzer(env,
                Path.of(System.getProperty("user.home", "")),
                System.getProperty("os.version", ""),
                Path.of("/")).analyze();
        return new HomebrewConflictDetector(env, Path.of("/"),
                System.getProperty("os.arch", ""), report);
    }

    /** Runs one detection. Never throws for missing or unreadable directories. */
    public Report detect() {
        List<String> prefixes = qualifyingPrefixes();
        if (prefixes.isEmpty()) {
            return new Report(false, List.of(), List.of(), false, shellReport);
        }

        boolean[] truncated = {false};
        Set<String> macPorts = scan(MACPORTS_DIR, truncated);
        if (macPorts.isEmpty()) {
            return new Report(true, prefixes, List.of(), truncated[0], shellReport);
        }

        List<PathOrder> order = precedence();
        Set<String> homebrew = new LinkedHashSet<>();
        Map<String, String> brewOwner = new java.util.HashMap<>();
        for (String prefix : prefixes) {
            Set<String> found = scan(prefix, truncated);
            for (String name : found) {
                brewOwner.putIfAbsent(name, prefix);
            }
            homebrew.addAll(found);
        }
        TreeSet<String> names = new TreeSet<>(macPorts);
        names.retainAll(homebrew);
        if (names.isEmpty()) {
            return new Report(true, prefixes, List.of(), truncated[0], shellReport);
        }
        if (names.size() > MAX_CONFLICTS) {
            truncated[0] = true;
        }

        List<Conflict> conflicts = new ArrayList<>(Math.min(names.size(), MAX_CONFLICTS));
        for (String name : names) {
            if (conflicts.size() >= MAX_CONFLICTS) {
                break;
            }
            conflicts.add(conflict(name, brewOwner.getOrDefault(name, prefixes.get(0)), order));
        }
        return new Report(true, prefixes, conflicts, truncated[0], shellReport);
    }

    /** Qualifying Homebrew prefixes as absolute display paths, in discovery order. */
    private List<String> qualifyingPrefixes() {
        List<String> prefixes = new ArrayList<>(2);
        String arch = osArch.toLowerCase(Locale.ROOT);
        boolean arm = arch.contains("arm64") || arch.contains("aarch64");
        if (arm && Files.isDirectory(root.resolve(relative(HOMEBREW_ARM_DIR)))) {
            prefixes.add(HOMEBREW_ARM_DIR);
        }
        if (intelPrefixQualifies()) {
            prefixes.add(HOMEBREW_INTEL_DIR);
        }
        return prefixes;
    }

    /**
     * {@code /usr/local/bin} counts as Homebrew only with a real brew/Cellar footprint, so
     * standalone tools installed there are not misclassified.
     */
    private boolean intelPrefixQualifies() {
        Path bin = root.resolve(relative(HOMEBREW_INTEL_DIR));
        if (!Files.isDirectory(bin)) {
            return false;
        }
        if (Files.isRegularFile(bin.resolve("brew"))) {
            return true;
        }
        if (Files.isDirectory(root.resolve(relative(HOMEBREW_INTEL_DIR)).resolveSibling("Cellar"))) {
            return true;
        }
        return hasCellarSymlink(bin);
    }

    /** Bounded probe for a symlink whose target resolves through a {@code Cellar} directory. */
    private static boolean hasCellarSymlink(Path bin) {
        int probed = 0;
        try (Stream<Path> entries = Files.list(bin)) {
            for (Path entry : (Iterable<Path>) entries::iterator) {
                if (probed++ >= MAX_QUALIFY_PROBES) {
                    return false;
                }
                if (!Files.isSymbolicLink(entry)) {
                    continue;
                }
                Path target = Files.readSymbolicLink(entry);
                Path resolved = target.isAbsolute() ? target : bin.resolve(target).normalize();
                for (Path element : resolved) {
                    if ("Cellar".equals(element.toString())) {
                        return true;
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Unreadable directory: no symlink evidence, the prefix simply does not qualify.
        }
        return false;
    }

    /** Bounded executable-name scan; dot entries and non-regular entries are skipped. */
    private Set<String> scan(String displayDir, boolean[] truncated) {
        Set<String> names = new LinkedHashSet<>();
        Path dir = root.resolve(relative(displayDir));
        if (!Files.isDirectory(dir)) {
            return names;
        }
        int visited = 0;
        try (Stream<Path> entries = Files.list(dir)) {
            for (Path entry : (Iterable<Path>) entries::iterator) {
                if (visited++ >= MAX_DIR_ENTRIES) {
                    truncated[0] = true;
                    break;
                }
                Path fileName = entry.getFileName();
                if (fileName == null) {
                    continue;
                }
                String name = fileName.toString();
                if (name.startsWith(".") || !Files.isRegularFile(entry)) {
                    continue;
                }
                names.add(name);
            }
        } catch (IOException | RuntimeException ignored) {
            // A partially readable directory is still honest: keep whatever was listed.
        }
        return names;
    }

    /** Absolute directory strings in winning order: login precedence first, runtime after. */
    private List<PathOrder> precedence() {
        List<String> login = new ArrayList<>();
        boolean[] truncation = {false};
        if (shellReport != null) {
            for (ShellPathAnalyzer.EffectiveEntry entry : shellReport.effectivePath()) {
                login.add(entry.directory());
            }
        }
        List<String> runtime = new ArrayList<>();
        if (shellReport != null) {
            runtime.addAll(shellReport.runtimePath());
        } else {
            for (String part : env.getOrDefault("PATH", "").split(java.io.File.pathSeparator, -1)) {
                String trimmed = part.strip();
                if (!trimmed.isEmpty()) {
                    runtime.add(trimmed);
                }
            }
        }
        LinkedHashSet<String> merged = new LinkedHashSet<>(login);
        merged.addAll(runtime);
        List<PathOrder> order = new ArrayList<>(merged.size());
        for (String directory : merged) {
            order.add(new PathOrder(directory, login.contains(directory), runtime.contains(directory)));
        }
        return order;
    }

    private static Conflict conflict(String name, String brewDir, List<PathOrder> order) {
        int macIndex = indexOf(order, MACPORTS_DIR);
        int brewIndex = indexOf(order, brewDir);
        boolean brewWins = brewIndex >= 0 && (macIndex < 0 || brewIndex < macIndex);
        String winning = brewWins ? brewDir : MACPORTS_DIR;
        PathOrder winner = entry(order, winning).orElse(null);
        return new Conflict(name,
                winning + "/" + name,
                (brewWins ? MACPORTS_DIR : brewDir) + "/" + name,
                brewWins ? Status.SHADOWED : Status.MACPORTS_WINS,
                winner != null && winner.runtime(),
                winner != null && winner.login());
    }

    private static int indexOf(List<PathOrder> order, String directory) {
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).directory().equals(directory)) {
                return i;
            }
        }
        return -1;
    }

    private static java.util.Optional<PathOrder> entry(List<PathOrder> order, String directory) {
        int index = indexOf(order, directory);
        return index < 0 ? java.util.Optional.empty() : java.util.Optional.of(order.get(index));
    }

    /** Root-relative form of an absolute display directory. */
    private static Path relative(String displayDir) {
        return Path.of(displayDir.substring(1));
    }

    /** One directory in the merged precedence with the PATH sources that contributed it. */
    private record PathOrder(String directory, boolean login, boolean runtime) {
    }
}
