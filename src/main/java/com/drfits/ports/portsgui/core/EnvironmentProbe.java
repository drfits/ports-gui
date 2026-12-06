package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Read-only snapshot of the host environment that feeds the Guard Environment card and the About
 * dialog. Every external interaction is injected: commands through {@link Commands}, MacPorts
 * status through {@link MacPortsSource}, PortIndex through {@link IndexSource}, the environment map
 * and the clock. Nothing here writes, uses {@code sudo}, opens the registry, edits shell startup
 * files or caches a previous result.
 *
 * <p>Each value is an {@link Optional}: empty means "unknown" and is rendered by the caller as a
 * localized state, never as a blank or a guessed default. A failing section degrades only itself;
 * {@link #capture()} never throws.
 */
public final class EnvironmentProbe {

    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(5);

    static final long MAX_CONFIG_BYTES = 64L * 1024;
    static final int MAX_CONFIG_LINES = 200;

    private static final String SW_VERS = "/usr/bin/sw_vers";
    private static final String UNAME = "/usr/bin/uname";
    private static final String XCODE_SELECT = "/usr/bin/xcode-select";
    private static final String PKGUTIL = "/usr/sbin/pkgutil";
    private static final String CLT_PACKAGE = "com.apple.pkg.CLTools_Executables";
    private static final Path TCL_CONFIG =
            Path.of("libexec", "macports", "lib", "tclConfig.sh");
    private static final String VERSION_PREFIX = "version:";
    private static final Logger LOG = Logger.getLogger(EnvironmentProbe.class.getName());

    /** One bounded command execution; the adapter must never block longer than the timeout. */
    @FunctionalInterface
    public interface Commands {
        CommandResult run(String executable, List<String> args, Duration timeout);
    }

    /** Supplies the existing MacPorts status within the caller's timeout. */
    @FunctionalInterface
    public interface MacPortsSource {
        MacPortsStatus status(Duration timeout);
    }

    /** Supplies the newest PortIndex stamp within the caller's timeout. */
    @FunctionalInterface
    public interface IndexSource {
        Optional<PortIndexStamp> newest(Duration timeout);
    }

    /** Result of one bounded command; stderr is deliberately ignored. */
    public record CommandResult(int exitCode, String stdout, boolean timedOut) {

        public CommandResult {
            stdout = stdout == null ? "" : stdout;
        }

        public boolean ok() {
            return !timedOut && exitCode == 0;
        }
    }

    public record Snapshot(MacOs macOs, MacPorts macPorts, Xcode xcode,
                           PortIndex portIndex, Tcl tcl, Shell shell) {
    }

    /** macOS product name, version and CPU architecture; each may be unknown. */
    public record MacOs(Optional<String> name, Optional<String> version,
                        Optional<String> architecture) {

        static MacOs empty() {
            return new MacOs(Optional.empty(), Optional.empty(), Optional.empty());
        }
    }

    /** MacPorts release and its install prefix derived from the located executable. */
    public record MacPorts(Optional<String> version, Optional<String> prefix) {

        static MacPorts empty() {
            return new MacPorts(Optional.empty(), Optional.empty());
        }
    }

    /** Apple developer tools: version from the CLT package, path from {@code xcode-select}. */
    public record Xcode(Optional<String> version, Optional<String> path) {

        static Xcode empty() {
            return new Xcode(Optional.empty(), Optional.empty());
        }
    }

    /** PortIndex freshness: last modification, age against the probe clock and winning source. */
    public record PortIndex(Optional<Instant> modified, Optional<Duration> age,
                            PortIndexStamp.Source source) {

        public PortIndex {
            source = source == null ? PortIndexStamp.Source.UNKNOWN : source;
        }

        static PortIndex empty() {
            return new PortIndex(Optional.empty(), Optional.empty(), PortIndexStamp.Source.UNKNOWN);
        }
    }

    /** Tcl shipped with MacPorts, read from its own {@code tclConfig.sh}. */
    public record Tcl(Optional<String> version) {

        static Tcl empty() {
            return new Tcl(Optional.empty());
        }
    }

    /** Login shell path from the environment and its flavour, when recognised. */
    public record Shell(Optional<String> path, Optional<ShellPathAnalyzer.Shell> type) {

        static Shell empty() {
            return new Shell(Optional.empty(), Optional.empty());
        }
    }

    private final Commands commands;
    private final MacPortsSource macPorts;
    private final IndexSource portIndex;
    private final Map<String, String> env;
    private final Clock clock;
    private final Duration timeout;

    public EnvironmentProbe(Commands commands, MacPortsSource macPorts, IndexSource portIndex,
                            Map<String, String> env, Clock clock, Duration timeout) {
        this.commands = Objects.requireNonNull(commands, "commands");
        this.macPorts = Objects.requireNonNull(macPorts, "macPorts");
        this.portIndex = Objects.requireNonNull(portIndex, "portIndex");
        this.env = env == null ? Map.of() : Map.copyOf(env);
        this.clock = clock == null ? Clock.systemUTC() : clock;
        this.timeout = timeout == null || timeout.isZero() || timeout.isNegative()
                ? DEFAULT_TIMEOUT
                : timeout;
    }

    /** Runs every probe once. Synchronous and blocking: call it off the FX thread. */
    public Snapshot capture() {
        MacPorts macPorts = safely(this::macPorts, MacPorts.empty());
        Tcl tcl = safely(() -> tcl(macPorts.prefix()), Tcl.empty());
        return new Snapshot(
                safely(this::macOs, MacOs.empty()),
                macPorts,
                safely(this::xcode, Xcode.empty()),
                safely(this::portIndex, PortIndex.empty()),
                tcl,
                safely(this::shell, Shell.empty()));
    }

    private MacOs macOs() {
        CommandResult product = commands.run(SW_VERS, List.of(), timeout);
        Map<String, String> fields = product.ok() ? keyValues(product.stdout()) : Map.of();
        return new MacOs(optional(fields.get("ProductName")),
                optional(fields.get("ProductVersion")),
                optional(runText(UNAME, List.of("-m"))));
    }

    private MacPorts macPorts() {
        MacPortsStatus status = macPorts.status(timeout);
        if (status instanceof MacPortsStatus.Available available) {
            Optional<String> prefix = PrefixLayout.fromExecutable(available.executable())
                    .map(layout -> layout.prefix().toString());
            return new MacPorts(optional(available.version()), prefix);
        }
        return MacPorts.empty();
    }

    private Xcode xcode() {
        Optional<String> path = optional(runText(XCODE_SELECT, List.of("-p")))
                .filter(value -> value.startsWith("/"));
        CommandResult packageInfo = commands.run(PKGUTIL,
                List.of("--pkg-info=" + CLT_PACKAGE), timeout);
        Optional<String> version = packageInfo.ok()
                ? xcodeVersion(packageInfo.stdout())
                : Optional.empty();
        return new Xcode(version, path);
    }

    private PortIndex portIndex() {
        Optional<PortIndexStamp> stamp = portIndex.newest(timeout);
        if (stamp.isEmpty()) {
            return PortIndex.empty();
        }
        PortIndexStamp value = stamp.get();
        Duration age = Duration.between(value.modified(), clock.instant());
        if (age.isNegative()) {
            age = Duration.ZERO;
        }
        return new PortIndex(Optional.of(value.modified()), Optional.of(age), value.source());
    }

    private Tcl tcl(Optional<String> prefix) {
        if (prefix.isEmpty()) {
            return Tcl.empty();
        }
        return new Tcl(readTclVersion(Path.of(prefix.get()).resolve(TCL_CONFIG)));
    }

    private Shell shell() {
        Optional<String> path = optional(env.get("SHELL"));
        return new Shell(path, path.flatMap(ShellPathAnalyzer::fromPath));
    }

    private String runText(String executable, List<String> args) {
        CommandResult result = commands.run(executable, args, timeout);
        return result.ok() ? firstLine(result.stdout()) : "";
    }

    /** Bounded read of MacPorts' own Tcl config; a missing or oversized file is simply unknown. */
    private static Optional<String> readTclVersion(Path config) {
        try {
            if (!Files.isRegularFile(config) || Files.size(config) > MAX_CONFIG_BYTES) {
                return Optional.empty();
            }
            try (Stream<String> lines = Files.lines(config, StandardCharsets.UTF_8)) {
                return tclVersion(lines.limit(MAX_CONFIG_LINES).toList());
            }
        } catch (IOException | RuntimeException unreadable) {
            LOG.log(Level.FINE, "Ignoring unreadable Tcl config", unreadable);
            return Optional.empty();
        }
    }

    static Optional<String> tclVersion(List<String> lines) {
        Map<String, String> values = new HashMap<>();
        if (lines != null) {
            for (String line : lines) {
                if (line == null) {
                    continue;
                }
                String text = line.strip();
                int equals = text.indexOf('=');
                if (equals <= 0 || text.startsWith("#")) {
                    continue;
                }
                String key = text.substring(0, equals).strip();
                String value = unquote(text.substring(equals + 1));
                if (!key.isEmpty() && !value.isEmpty()) {
                    values.put(key, value);
                }
            }
        }
        String base = values.get("TCL_VERSION");
        if (base == null || !base.matches("\\d+(\\.\\d+)?")) {
            String major = values.get("TCL_MAJOR_VERSION");
            String minor = values.get("TCL_MINOR_VERSION");
            base = major == null || minor == null ? null : major + "." + minor;
        }
        if (base == null || base.isBlank()) {
            return Optional.empty();
        }
        String patch = values.get("TCL_PATCH_LEVEL");
        if (patch == null || patch.isEmpty()) {
            return Optional.of(base);
        }
        if (patch.startsWith(base + ".")) {
            return Optional.of(patch);
        }
        if (patch.startsWith(".")) {
            return Optional.of(base + patch);
        }
        return patch.matches("\\d+") ? Optional.of(base + "." + patch) : Optional.of(base);
    }

    /** CLT package version such as {@code 16.2.0.16.2.8.5.11} → {@code 16.2}. */
    static Optional<String> xcodeVersion(String stdout) {
        if (stdout == null) {
            return Optional.empty();
        }
        for (String line : stdout.lines().toList()) {
            String text = line.strip();
            if (text.startsWith(VERSION_PREFIX)) {
                return release(text.substring(VERSION_PREFIX.length()));
            }
        }
        return Optional.empty();
    }

    private static Optional<String> release(String raw) {
        String value = unquote(raw);
        if (value.isEmpty()) {
            return Optional.empty();
        }
        String[] parts = value.split("\\.");
        if (parts.length < 3) {
            return Optional.of(value);
        }
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            if (!parts[i].matches("\\d+")) {
                return Optional.of(value);
            }
            if (i > 0) {
                prefix.append('.');
            }
            prefix.append(parts[i]);
        }
        String release = prefix.toString();
        return Optional.of(release.endsWith(".0")
                ? release.substring(0, release.length() - 2)
                : release);
    }

    private static Map<String, String> keyValues(String stdout) {
        Map<String, String> values = new HashMap<>();
        if (stdout == null) {
            return values;
        }
        for (String line : stdout.lines().toList()) {
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String key = line.substring(0, colon).strip();
            String value = line.substring(colon + 1).strip();
            if (!key.isEmpty() && !value.isEmpty()) {
                values.putIfAbsent(key, value);
            }
        }
        return values;
    }

    private static Optional<String> optional(String raw) {
        String line = firstLine(raw);
        return line.isEmpty() ? Optional.empty() : Optional.of(line);
    }

    private static String firstLine(String text) {
        if (text == null) {
            return "";
        }
        for (String line : text.lines().toList()) {
            String value = line.strip();
            if (!value.isEmpty()) {
                return value;
            }
        }
        return "";
    }

    private static String unquote(String raw) {
        String value = raw == null ? "" : raw.strip();
        while (!value.isEmpty() && (value.startsWith("'") || value.startsWith("\""))) {
            value = value.substring(1);
        }
        while (!value.isEmpty() && (value.endsWith("'") || value.endsWith("\""))) {
            value = value.substring(0, value.length() - 1);
        }
        return value.strip();
    }

    private static <T> T safely(Supplier<T> section, T fallback) {
        try {
            return section.get();
        } catch (RuntimeException failure) {
            LOG.log(Level.FINE, "Ignoring failed environment section", failure);
            return fallback;
        }
    }
}
