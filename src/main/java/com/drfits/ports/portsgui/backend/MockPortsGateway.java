package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.PortDependencies;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortInfo;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.core.PortVariant;
import com.drfits.ports.portsgui.core.SelectGroup;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Dev-only gateway that answers with canned MacPorts data so a real screen can be rendered
 * without touching the machine. Selected by {@code PORTSGUI_MOCK=<preset>} or the
 * {@code -Dportsgui.mock=<preset>} system property; a blank or unknown name yields nothing, so
 * the production gateway is unchanged when the switch is absent.
 *
 * <p>Everything is in-memory and already complete: no I/O, no threads and no mutable state.
 * Presets: {@code standard}, {@code unavailable}, {@code installed-fails}, {@code empty}.
 */
public final class MockPortsGateway implements PortsGateway {

    static final String ENV_VAR = "PORTSGUI_MOCK";
    static final String PROPERTY = "portsgui.mock";

    private static final String VERSION = "2.12.7";
    private static final Path EXECUTABLE = Path.of("/opt/local/bin/port");
    private static final String NOT_AVAILABLE = "MacPorts is not available on this host";

    private static final PortEntry CURL = new PortEntry("curl", "8.11.0_0", true);
    private static final PortEntry GIT = new PortEntry("git", "2.47.1_0", true);
    private static final PortEntry GIT_PREVIOUS = new PortEntry("git", "2.46.2_0", false);
    private static final PortEntry PYTHON313 = new PortEntry("python313", "3.13.0_1", true);

    private static final List<PortEntry> INSTALLED = List.of(
            CURL,
            GIT,
            GIT_PREVIOUS,
            new PortEntry("htop", "3.3.0_0", true),
            new PortEntry("jq", "1.7.1_0", true),
            new PortEntry("neovim", "0.10.2_0", true),
            new PortEntry("openssl3", "3.4.0_0", true),
            PYTHON313,
            new PortEntry("python312", "3.12.8_0", true),
            new PortEntry("rsync", "3.3.0_0", true),
            new PortEntry("sqlite3", "3.47.1_0", true),
            new PortEntry("wget", "1.24.5_0", true));

    private static final Map<String, String> OUTDATED = Map.of(
            "curl@8.11.0_0", "8.11.1_0",
            "openssl3@3.4.0_0", "3.4.1_0",
            "sqlite3@3.47.1_0", "3.47.2_0");

    private static final List<SelectGroup> SELECT_GROUPS = List.of(
            new SelectGroup("python", "python313", List.of("python312", "python313")));

    private static final List<PortSearchHit> SEARCH_HITS = List.of(
            new PortSearchHit("curl", "8.11.1", List.of("net"), "Tool for transferring files with URL syntax"),
            new PortSearchHit("git", "2.47.1", List.of("devel"), "Distributed version control system"),
            new PortSearchHit("htop", "3.3.0", List.of("sysutils"), "Interactive process viewer"),
            new PortSearchHit("jq", "1.7.1", List.of("textproc"), "Lightweight JSON processor"),
            new PortSearchHit("neovim", "0.10.2", List.of("editors"), "Vim-fork focused on extensibility"),
            new PortSearchHit("openssl3", "3.4.1", List.of("devel", "security"), "Cryptography and SSL/TLS toolkit"),
            new PortSearchHit("python313", "3.13.0", List.of("lang"), "An interpreted, object-oriented language"),
            new PortSearchHit("sqlite3", "3.47.2", List.of("databases"), "Embedded SQL database engine"));

    private static final Map<String, String> DESCRIPTIONS = Map.ofEntries(
            Map.entry("curl", "Tool for transferring files with URL syntax"),
            Map.entry("git", "Distributed version control system"),
            Map.entry("htop", "Interactive process viewer"),
            Map.entry("jq", "Lightweight JSON processor"),
            Map.entry("neovim", "Vim-fork focused on extensibility"),
            Map.entry("openssl3", "Cryptography and SSL/TLS toolkit"),
            Map.entry("python312", "An interpreted, object-oriented language"),
            Map.entry("python313", "An interpreted, object-oriented language"),
            Map.entry("rsync", "Fast incremental file transfer tool"),
            Map.entry("sqlite3", "Embedded SQL database engine"),
            Map.entry("wget", "Internet file retriever"));

    private static final Set<String> LEAVES = Set.of("htop", "jq", "neovim", "rsync", "wget");

    private static final Map<String, PortDetails> DETAILS = Map.of(
            "curl", new PortDetails(
                    new PortInfo("https://curl.se/", "Tool for transferring files with URL syntax",
                            "MIT", List.of("cal@macports.org"),
                            "curl is a command-line tool for transferring data with URL syntax."),
                    new PortDependencies(List.of("pkgconfig"), List.of("openssl3", "zlib")),
                    List.of(new PortVariant("ssl", "TLS support via OpenSSL", true),
                            new PortVariant("gnutls", "TLS support via GnuTLS", false)),
                    List.of("git"),
                    List.of(CURL)),
            "git", new PortDetails(
                    new PortInfo("https://git-scm.com/", "Distributed version control system",
                            "GPL-2", List.of("cal@macports.org"),
                            "Git is a free and open source distributed version control system."),
                    new PortDependencies(List.of("pkgconfig"), List.of("curl", "openssl3")),
                    List.of(new PortVariant("doc", "Build HTML documentation", true)),
                    List.of(),
                    List.of(GIT, GIT_PREVIOUS)),
            "python313", new PortDetails(
                    new PortInfo("https://www.python.org/", "An interpreted, object-oriented language",
                            "PSF", List.of("cal@macports.org"),
                            "Python is a programming language that lets you work quickly."),
                    new PortDependencies(List.of("pkgconfig"), List.of("openssl3", "sqlite3")),
                    List.of(new PortVariant("optimizations", "Enable compiler optimizations", true)),
                    List.of(),
                    List.of(PYTHON313)));

    private static final RunningProcess FINISHED = new RunningProcess() {
        @Override
        public CompletableFuture<RunResult> completion() {
            return CompletableFuture.completedFuture(new RunResult(0, false, false));
        }

        @Override
        public void cancel() {
            // Already finished: nothing to cancel.
        }
    };

    private final Preset preset;

    private MockPortsGateway(Preset preset) {
        this.preset = preset;
    }

    /** The preset named by the environment or the system property, or empty when none is set. */
    public static Optional<PortsGateway> fromEnvironment() {
        String name = System.getenv(ENV_VAR);
        if (name == null || name.isBlank()) {
            name = System.getProperty(PROPERTY);
        }
        return fromName(name);
    }

    /** Preset lookup used by {@link #fromEnvironment()}; blank or unknown names select nothing. */
    static Optional<PortsGateway> fromName(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        Preset preset = switch (name.strip().toLowerCase(Locale.ROOT)) {
            case "standard" -> Preset.STANDARD;
            case "unavailable" -> Preset.UNAVAILABLE;
            case "installed-fails" -> Preset.INSTALLED_FAILS;
            case "empty" -> Preset.EMPTY;
            default -> null;
        };
        return preset == null ? Optional.empty() : Optional.of(new MockPortsGateway(preset));
    }

    @Override
    public CompletableFuture<MacPortsStatus> status() {
        return CompletableFuture.completedFuture(preset == Preset.UNAVAILABLE
                ? new MacPortsStatus.NotFound()
                : new MacPortsStatus.Available(VERSION, EXECUTABLE));
    }

    @Override
    public CompletableFuture<List<PortEntry>> installed(boolean requestedOnly) {
        if (preset == Preset.INSTALLED_FAILS) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("port installed failed with exit code 1"));
        }
        return CompletableFuture.completedFuture(installedEntries());
    }

    @Override
    public CompletableFuture<Map<String, String>> outdated() {
        return CompletableFuture.completedFuture(switch (preset) {
            case STANDARD, INSTALLED_FAILS -> OUTDATED;
            case UNAVAILABLE, EMPTY -> Map.of();
        });
    }

    @Override
    public CompletableFuture<PortDetails> details(String name) {
        if (preset == Preset.UNAVAILABLE) {
            return unavailableFailure();
        }
        return CompletableFuture.completedFuture(
                DETAILS.getOrDefault(name, PortDetails.empty()));
    }

    @Override
    public CompletableFuture<InstallPreview> preview(String name) {
        if (preset == Preset.UNAVAILABLE) {
            return unavailableFailure();
        }
        PortDetails details = DETAILS.get(name);
        if (details == null) {
            return CompletableFuture.completedFuture(InstallPreview.empty(name));
        }
        return CompletableFuture.completedFuture(new InstallPreview(
                name, activeVersion(name), List.of("devel"), List.of("cal@macports.org"),
                List.of("darwin"), "12.4 MB", details));
    }

    @Override
    public CompletableFuture<List<SelectGroup>> selectGroups() {
        if (preset == Preset.UNAVAILABLE) {
            return unavailableFailure();
        }
        return CompletableFuture.completedFuture(
                preset == Preset.EMPTY ? List.of() : SELECT_GROUPS);
    }

    @Override
    public CompletableFuture<List<PortSearchHit>> search(String term) {
        if (preset == Preset.UNAVAILABLE) {
            return unavailableFailure();
        }
        if (term == null || term.isBlank()) {
            return CompletableFuture.completedFuture(List.of());
        }
        String needle = term.strip().toLowerCase(Locale.ROOT);
        return CompletableFuture.completedFuture(SEARCH_HITS.stream()
                .filter(hit -> hit.name().toLowerCase(Locale.ROOT).contains(needle)
                        || hit.description().toLowerCase(Locale.ROOT).contains(needle))
                .toList());
    }

    @Override
    public CompletableFuture<Map<String, String>> descriptions(Set<String> names) {
        if (names == null || names.isEmpty()) {
            return CompletableFuture.completedFuture(Map.of());
        }
        Map<String, String> found = new LinkedHashMap<>();
        for (String name : names) {
            String description = DESCRIPTIONS.get(name);
            if (description != null) {
                found.put(name, description);
            }
        }
        return CompletableFuture.completedFuture(Map.copyOf(found));
    }

    @Override
    public CompletableFuture<RunningProcess> startDiagnose(Consumer<String> sink) {
        return CompletableFuture.completedFuture(FINISHED);
    }

    @Override
    public CompletableFuture<RunningProcess> startPrivileged(List<List<String>> commands,
                                                             Consumer<String> sink) {
        return CompletableFuture.completedFuture(FINISHED);
    }

    @Override
    public CompletableFuture<Set<String>> leaves() {
        if (preset == Preset.UNAVAILABLE) {
            return unavailableFailure();
        }
        return CompletableFuture.completedFuture(
                preset == Preset.EMPTY ? Set.of() : LEAVES);
    }

    private List<PortEntry> installedEntries() {
        return switch (preset) {
            case STANDARD, INSTALLED_FAILS -> INSTALLED;
            case UNAVAILABLE, EMPTY -> List.of();
        };
    }

    private static String activeVersion(String name) {
        for (PortEntry entry : INSTALLED) {
            if (entry.name().equals(name) && entry.active()) {
                return entry.version();
            }
        }
        return "";
    }

    private static <T> CompletableFuture<T> unavailableFailure() {
        return CompletableFuture.failedFuture(new IllegalStateException(NOT_AVAILABLE));
    }

    private enum Preset {
        STANDARD,
        UNAVAILABLE,
        INSTALLED_FAILS,
        EMPTY
    }
}
