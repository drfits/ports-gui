package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.backend.RunningProcess;
import com.drfits.ports.portsgui.backend.RunResult;
import com.drfits.ports.portsgui.core.HomebrewConflictDetector;
import com.drfits.ports.portsgui.core.HomebrewConflicts;
import com.drfits.ports.portsgui.core.DiagnosticSummary;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.PortDependencies;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortInfo;
import com.drfits.ports.portsgui.core.CategoryBrowse;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.core.PortVariant;
import com.drfits.ports.portsgui.core.SelectGroup;
import com.drfits.ports.portsgui.core.ShellPathAnalyzer;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Deterministic gateway for shell and ports-screen tests. */
final class FakePortsGateway implements PortsGateway {

    static final Path EXECUTABLE = Path.of("/opt/local/bin/port");
    static final String PLATFORM_MISMATCH =
            "Current platform \"darwin 24\" does not match expected platform \"darwin 23\"; "
                    + "run `sudo port migrate` to update this installation.";
    private static final Set<String> FIXTURE_REQUESTED = Set.of("aom", "zlib");

    private MacPortsStatus status;
    private final Set<String> requested;
    private Map<String, String> updates;
    private final boolean failDetails;
    private boolean failOutdated;
    private final AtomicInteger installedCalls = new AtomicInteger();
    private final AtomicInteger detailsCalls = new AtomicInteger();
    private final AtomicInteger selectCalls = new AtomicInteger();
    private final AtomicInteger leavesCalls = new AtomicInteger();
    private final AtomicInteger searchCalls = new AtomicInteger();
    private final AtomicInteger browseCalls = new AtomicInteger();
    private final AtomicInteger previewCalls = new AtomicInteger();
    private final AtomicInteger descriptionCalls = new AtomicInteger();
    private final AtomicInteger homebrewCalls = new AtomicInteger();
    /** Every {@link PortsGateway} call, including {@code status} and {@code outdated}. */
    private final AtomicInteger totalCalls = new AtomicInteger();
    final List<List<List<String>>> privilegedCommands = new ArrayList<>();

    private volatile List<PortEntry> ports;
    private List<SelectGroup> groups = List.of();
    private List<String> privilegedOutput = List.of();
    private boolean failRequested;
    private boolean failVersions;
    private boolean failSelect;
    private Set<String> leaves = Set.of();
    private boolean failLeaves;
    private boolean leavesTimedOut;
    private Map<String, String> descriptions = defaultDescriptions();
    private Set<String> homebrewBinaries = Set.of();
    private boolean homebrewWins = true;
    private boolean homebrewPresent = true;
    private boolean failHomebrew;
    private CompletableFuture<Void> homebrewGate;
    private ShellPathAnalyzer.Report shellPathFixture;
    private List<PortSearchHit> searchResults = defaultSearchResults();
    private boolean failSearch;
    private CategoryBrowse browseResults = defaultBrowseResults();
    private boolean failBrowse;
    private final Deque<CompletableFuture<CategoryBrowse>> queuedBrowses = new ArrayDeque<>();
    private boolean genericDetails;
    private final Deque<CompletableFuture<List<PortSearchHit>>> queuedSearches = new ArrayDeque<>();
    private String installedFailure = "";
    private boolean vanishingLibpng;
    private String removalName;
    private String removalVersion;
    private final AtomicInteger fullInstalledCalls = new AtomicInteger();
    private CompletableFuture<Void> installedGate;
    private CompletableFuture<Void> leavesGate;
    private CompletableFuture<Void> privilegedGate;
    private CompletableFuture<Void> privilegedCompletionGate;
    private int privilegedExitCode;
    private volatile boolean privilegedCancelRequested;
    private final AtomicInteger privilegedCancelCalls = new AtomicInteger();
    /** When true a cancel marks the run canceled but leaves its completion gated. */
    private boolean holdCancelCompletion;
    private List<String> diagnosticOutput = List.of();
    private CompletableFuture<Void> diagnosticGate;
    private CompletableFuture<Void> diagnosticCompletionGate;
    private boolean failDiagnostic;
    private boolean diagnosticCancelled;
    private int diagnosticExitCode;
    private final AtomicInteger diagnosticRuns = new AtomicInteger();
    private boolean prefixWritable;
    final List<List<String>> unprivilegedCommands = new ArrayList<>();
    private List<String> unprivilegedOutput = List.of();
    private int unprivilegedExitCode;

    private FakePortsGateway(MacPortsStatus status, List<PortEntry> ports, Set<String> requested,
                             Map<String, String> updates, boolean failDetails,
                             boolean failOutdated) {
        this.status = status;
        this.ports = List.copyOf(ports);
        this.requested = Set.copyOf(requested);
        this.updates = Map.copyOf(updates);
        this.failDetails = failDetails;
        this.failOutdated = failOutdated;
    }

    static FakePortsGateway standard() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(
                new PortEntry("aom", "3.15.1_0", false),
                new PortEntry("aom", "3.15.3_0", true),
                new PortEntry("zlib", "1.3.1_0", true)),
                FIXTURE_REQUESTED,
                Map.of("zlib@1.3.1_0", "1.3.2_0"), false, false);
    }

    /** One active zlib build with a version long enough to force ellipsis in a 220 px pane. */
    static FakePortsGateway longVersion() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(
                new PortEntry("zlib", "9.9.9_0+darwinssl+gpl3+universal+nonfree", true)),
                Set.of("zlib"), Map.of(), false, false);
    }

    static FakePortsGateway missing() {
        return new FakePortsGateway(new MacPortsStatus.NotFound(), List.of(), Set.of(), Map.of(),
                false, false);
    }

    /** MacPorts is available but nothing is installed. */
    static FakePortsGateway empty() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(),
                Set.of(), Map.of(), false, false);
    }

    /** Standard data behind a MacPorts installation probed under /usr/local (#117). */
    static FakePortsGateway usrLocalPrefix() {
        FakePortsGateway gateway = standard();
        gateway.setStatus(new MacPortsStatus.Available("2.12.7", Path.of("/usr/local/bin/port")));
        return gateway;
    }

    /** Ten installed ports, all outdated, for the #118 list and disclosure. */
    static FakePortsGateway tenOutdated() {
        List<PortEntry> entries = new ArrayList<>();
        Map<String, String> updates = new LinkedHashMap<>();
        for (int index = 1; index <= 10; index++) {
            String name = String.format("port%02d", index);
            entries.add(new PortEntry(name, "1.0_0", true));
            updates.put(name + "@1.0_0", "1.1_0");
        }
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE),
                entries, Set.copyOf(updates.keySet().stream()
                        .map(key -> key.substring(0, key.indexOf('@'))).toList()),
                updates, false, false);
    }

    /** Same installed list as {@link #standard()}, but reading zlib details fails. */
    static FakePortsGateway detailsFailure() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(
                new PortEntry("aom", "3.15.1_0", false),
                new PortEntry("aom", "3.15.3_0", true),
                new PortEntry("zlib", "1.3.1_0", true)),
                FIXTURE_REQUESTED,
                Map.of("zlib@1.3.1_0", "1.3.2_0"), true, false);
    }

    /** Same installed list as {@link #standard()}, but the outdated check fails. */
    static FakePortsGateway outdatedFailure() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(
                new PortEntry("aom", "3.15.1_0", false),
                new PortEntry("aom", "3.15.3_0", true),
                new PortEntry("zlib", "1.3.1_0", true)),
                FIXTURE_REQUESTED,
                Map.of("zlib@1.3.1_0", "1.3.2_0"), false, true);
    }

    /** Requested scope narrower than the system list: libpng is installed but not requested. */
    static FakePortsGateway dependency() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(
                new PortEntry("aom", "3.15.1_0", false),
                new PortEntry("aom", "3.15.3_0", true),
                new PortEntry("zlib", "1.3.1_0", true),
                new PortEntry("libpng", "1.6.43_0", true)),
                FIXTURE_REQUESTED,
                Map.of("zlib@1.3.1_0", "1.3.2_0"), false, false);
    }

    /**
     * Same list as {@link #dependency()}, but the first full refresh drops libpng: a link clicked
     * before it disappears ends up with a target the table no longer shows.
     */
    static FakePortsGateway vanishingDependency() {
        FakePortsGateway gateway = dependency();
        gateway.vanishingLibpng = true;
        return gateway;
    }

    /** Requested set sorts after an automatic dependency: proves the set outlives a failed read. */
    static FakePortsGateway requestedOrdering() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(
                new PortEntry("aom", "3.15.3_0", true),
                new PortEntry("libpng", "1.6.43_0", true),
                new PortEntry("webkit2", "2.48.0_0", true)),
                Set.of("webkit2"), Map.of(), false, false);
    }

    /** Standard ports plus a python group fixture: python314 belongs to two select groups. */
    static FakePortsGateway withSelectGroups() {
        FakePortsGateway gateway = standard();
        List<PortEntry> ports = new ArrayList<>(gateway.ports);
        ports.add(new PortEntry("python314", "3.14.0_1", true));
        ports.add(new PortEntry("python313", "3.13.0_2", false));
        gateway.ports = List.copyOf(ports);
        gateway.groups = List.of(
                new SelectGroup("python", "python314",
                        List.of("python314", "python313", "none")),
                new SelectGroup("python3", "none", List.of("python314", "none")));
        return gateway;
    }

    /**
     * Standard status plus a second aom build carrying variants, so a toolbar action can target
     * an inactive build. Additive: {@link #standard()} keeps its single-build rows.
     */
    static FakePortsGateway variantBuilds() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(
                new PortEntry("ffmpeg", "9.0.2_3", true),
                new PortEntry("ffmpeg", "9.0.2_3+gpl2+nonfree+vmaf", false),
                new PortEntry("zlib", "1.3.1_0", true)),
                Set.of("ffmpeg", "zlib"),
                Map.of("zlib@1.3.1_0", "1.3.2_0"), false, false);
    }

    /** zlib with two installed builds and its variant list: version and variant deltas together. */
    static FakePortsGateway twoZlibBuilds() {
        return new FakePortsGateway(new MacPortsStatus.Available("2.12.7", EXECUTABLE), List.of(
                new PortEntry("zlib", "1.3.1_0", false),
                new PortEntry("zlib", "1.3.2_0", true)),
                Set.of("zlib"), Map.of(), false, false);
    }

    /** Details still succeed but the installed-versions read failed, so the section is empty. */
    static FakePortsGateway versionsUnavailable() {
        FakePortsGateway gateway = standard();
        gateway.failVersions = true;
        return gateway;
    }

    /** Details render, but the select summary is unavailable so the section is hidden. */
    static FakePortsGateway selectGroupsUnavailable() {
        FakePortsGateway gateway = standard();
        gateway.failSelect = true;
        return gateway;
    }

    /** Holds {@link #installed(boolean)} until {@link #releaseInstalled()} is called. */
    static FakePortsGateway gated() {
        FakePortsGateway gateway = standard();
        gateway.installedGate = new CompletableFuture<>();
        return gateway;
    }

    /** Holds {@link #startPrivileged} until {@link #releasePrivileged()} is called. */
    void gatePrivileged() {
        privilegedGate = new CompletableFuture<>();
    }

    /** Standard data, but the requested-scope read fails while the full installed list succeeds. */
    static FakePortsGateway requestedFailure() {
        FakePortsGateway gateway = standard();
        gateway.failRequested = true;
        return gateway;
    }

    /** Holds the next {@link #installed(boolean)} calls until {@link #releaseInstalled()}. */
    void gateNextInstalled() {
        installedGate = new CompletableFuture<>();
    }

    void releaseInstalled() {
        CompletableFuture<Void> gate = installedGate;
        if (gate != null) {
            gate.complete(null);
        }
    }

    void releasePrivileged() {
        CompletableFuture<Void> gate = privilegedGate;
        if (gate != null) {
            gate.complete(null);
        }
    }

    /** Installs {@code count} unrequested ports and reports them as leaves, for the list cap. */
    FakePortsGateway withInstalledLeaves(int count) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            names.add("leaf" + (i < 10 ? "0" : "") + i);
        }
        return withInstalledLeaves(names);
    }

    /** Installs the given unrequested ports and reports them as leaves, for the list cap. */
    FakePortsGateway withInstalledLeaves(Collection<String> names) {
        List<PortEntry> next = new ArrayList<>();
        next.add(new PortEntry("zlib", "1.3.1_0", true));
        Set<String> reported = new LinkedHashSet<>();
        for (String name : names) {
            next.add(new PortEntry(name, "1.0_0", true));
            reported.add(name);
        }
        this.ports = List.copyOf(next);
        this.leaves = reported;
        return this;
    }

    /** Holds the next {@code port echo leaves} read until {@link #releaseLeaves()}. */
    void gateLeaves() {
        leavesGate = new CompletableFuture<>();
    }

    void releaseLeaves() {
        CompletableFuture<Void> gate = leavesGate;
        if (gate != null) {
            gate.complete(null);
        }
    }

    /** Holds the privileged run's completion after its output lines were emitted. */
    void gatePrivilegedCompletion() {
        privilegedCompletionGate = new CompletableFuture<>();
    }

    void releasePrivilegedCompletion() {
        CompletableFuture<Void> gate = privilegedCompletionGate;
        if (gate != null) {
            gate.complete(null);
        }
    }

    void privilegedExitsWith(int exitCode) {
        privilegedExitCode = exitCode;
    }

    /** Makes the next {@code port installed} reads fail with the supplied message. */
    void failInstalled(String message) {
        this.installedFailure = message == null ? "" : message;
    }

    /** Restores successful installed reads; used to prove Re-check clears the guard. */
    void clearInstalledFailure() {
        this.installedFailure = "";
    }

    /** Replaces the reported MacPorts status; lets a test simulate MacPorts disappearing. */
    void setStatus(MacPortsStatus status) {
        this.status = status;
    }

    /** Replaces the outdated map; lets a test simulate an update that vanished after a fetch. */
    void setUpdates(Map<String, String> updates) {
        this.updates = Map.copyOf(updates);
    }

    /** Toggles the {@code port outdated} failure for the next refresh. */
    void setOutdatedFailure(boolean fail) {
        this.failOutdated = fail;
    }

    /** Toggles the {@code port installed requested} failure for the next refresh. */
    void setRequestedFailure(boolean fail) {
        this.failRequested = fail;
    }

    /** Leaf ports reported by the next {@code port echo leaves} call. */
    void setLeaves(Set<String> leaves) {
        this.leaves = leaves == null ? Set.of() : Set.copyOf(leaves);
    }

    /** Makes the next {@code port echo leaves} read fail; the dialog hides the orphan card. */
    void failLeaves(boolean fail) {
        this.failLeaves = fail;
    }

    /** Makes the next leaves read fail with a timeout cause, like the real 5 s capture. */
    void failLeavesWithTimeout() {
        this.failLeaves = true;
        this.leavesTimedOut = true;
    }

    /** Fixed result set returned by {@link #search(String)} when no queued answer is waiting. */
    void setSearchResults(List<PortSearchHit> hits) {
        this.searchResults = hits == null ? List.of() : List.copyOf(hits);
    }

    /** Default ranked-ready fixture: three ordinary ports in three categories. */
    static List<PortSearchHit> defaultSearchResults() {
        return List.of(
                new PortSearchHit("zlib", "1.3.1", List.of("archivers"),
                        "zlib lossless data-compression library"),
                new PortSearchHit("aom", "3.15.3", List.of("multimedia"),
                        "AV1 codec library"),
                new PortSearchHit("libpng", "1.6.43", List.of("graphics"),
                        "PNG image library"));
    }

    /** Library-subport fixture used by the search filter test. */
    static List<PortSearchHit> librarySearchResults() {
        return List.of(
                new PortSearchHit("py310-requests", "2.32", List.of("python"),
                        "Python HTTP library"),
                new PortSearchHit("p5.32-foo", "1.0", List.of("perl"), "Perl module"),
                new PortSearchHit("zlib", "1.3.1", List.of("archivers"),
                        "zlib lossless data-compression library"));
    }

    /** Makes every {@link #search(String)} call fail with a port-index error. */
    void failSearch(boolean fail) {
        this.failSearch = fail;
    }

    int searchCalls() {
        return searchCalls.get();
    }

    /** One parsed live browse fixture: four hits, four installed-count names, one installed. */
    static CategoryBrowse defaultBrowseResults() {
        return new CategoryBrowse(
                List.of(
                        new PortSearchHit("git", "2.47.0", List.of("devel"),
                                "Distributed version control system"),
                        new PortSearchHit("ripgrep", "14.1.0", List.of("devel"),
                                "Line-oriented search tool"),
                        new PortSearchHit("python313", "3.13.1", List.of("lang"),
                                "Interpreted programming language"),
                        new PortSearchHit("zlib", "1.3.1", List.of("devel"),
                                "Lossless compression library")),
                4,
                Set.of("git", "ripgrep", "python313", "zlib"));
    }

    void setBrowseResults(CategoryBrowse result) {
        this.browseResults = result == null ? CategoryBrowse.empty() : result;
    }

    /** Makes the next category browse fail like an unavailable port index. */
    void failBrowse(boolean fail) {
        this.failBrowse = fail;
    }

    int browseCalls() {
        return browseCalls.get();
    }

    /** Queues one manually completed browse answer, so a stale response can be resolved late. */
    CompletableFuture<CategoryBrowse> queueBrowseAnswer() {
        CompletableFuture<CategoryBrowse> next = new CompletableFuture<>();
        synchronized (queuedBrowses) {
            queuedBrowses.add(next);
        }
        return next;
    }

    /**
     * Queues one manually completed search answer. Queued answers are handed out in FIFO order,
     * so a test can hold an older query and resolve a newer one first.
     */
    CompletableFuture<List<PortSearchHit>> queueSearchAnswer() {
        CompletableFuture<List<PortSearchHit>> next = new CompletableFuture<>();
        synchronized (queuedSearches) {
            queuedSearches.add(next);
        }
        return next;
    }

    /** Lines emitted to the streaming sink for the next privileged run. */
    void privilegedOutput(String... lines) {
        this.privilegedOutput = List.of(lines);
    }

    /** Lines emitted to the streaming sink for the next read-only diagnostic run. */
    void diagnosticOutput(String... lines) {
        this.diagnosticOutput = List.of(lines);
    }

    /** Holds the next diagnostic start until {@link #releaseDiagnostic()} is called. */
    void gateDiagnostic() {
        diagnosticGate = new CompletableFuture<>();
    }

    void releaseDiagnostic() {
        CompletableFuture<Void> gate = diagnosticGate;
        if (gate != null) {
            gate.complete(null);
        }
    }

    /** Holds the diagnostic completion after its output lines were emitted. */
    void gateDiagnosticCompletion() {
        diagnosticCompletionGate = new CompletableFuture<>();
    }

    void releaseDiagnosticCompletion() {
        CompletableFuture<Void> gate = diagnosticCompletionGate;
        if (gate != null) {
            gate.complete(null);
        }
    }

    /** Makes the next diagnostic start fail, like an unavailable MacPorts install. */
    void failDiagnostic(boolean fail) {
        this.failDiagnostic = fail;
    }

    /** Exit code reported by the next diagnostic completion. */
    void diagnosticExitsWith(int exitCode) {
        this.diagnosticExitCode = exitCode;
    }

    /** Completes the next diagnostic run as canceled, like a stopped process. */
    void diagnosticCancelled(boolean cancelled) {
        this.diagnosticCancelled = cancelled;
    }

    int diagnosticRuns() {
        return diagnosticRuns.get();
    }

    /** Prefix writability drives the unprivileged repair path; default is elevate. */
    void installPrefixWritable(boolean writable) {
        this.prefixWritable = writable;
    }

    @Override
    public CompletableFuture<Boolean> installPrefixWritable() {
        return CompletableFuture.completedFuture(prefixWritable);
    }

    void unprivilegedOutput(String... lines) {
        this.unprivilegedOutput = List.of(lines);
    }

    void unprivilegedExitsWith(int exitCode) {
        this.unprivilegedExitCode = exitCode;
    }

    @Override
    public CompletableFuture<RunningProcess> startUnprivileged(List<String> args,
                                                               Consumer<String> sink) {
        synchronized (unprivilegedCommands) {
            unprivilegedCommands.add(List.copyOf(args));
        }
        for (String line : unprivilegedOutput) {
            sink.accept(line);
        }
        CompletableFuture<RunResult> completion = CompletableFuture.completedFuture(
                new RunResult(unprivilegedExitCode, false, false));
        return CompletableFuture.completedFuture(new FinishedProcess(completion, () -> { }));
    }

    /**
     * Additive: the next privileged run drops exactly this installed build, synchronously inside
     * {@link #startPrivileged} so the refresh that follows completion already sees the new list.
     */
    void removeInstalledOnPrivileged(String name, String version) {
        this.removalName = name;
        this.removalVersion = version;
    }

    int installedCallCount() {
        return installedCalls.get();
    }

    int detailsCallCount() {
        return detailsCalls.get();
    }

    int selectCallCount() {
        return selectCalls.get();
    }

    int leavesCallCount() {
        return leavesCalls.get();
    }

    int descriptionCallCount() {
        return descriptionCalls.get();
    }

    int homebrewCallCount() {
        return homebrewCalls.get();
    }

    /** Default short descriptions for the standard fixture rows (row tests rely on them). */
    static Map<String, String> defaultDescriptions() {
        return Map.of(
                "aom", "AV1 codec library",
                "zlib", "zlib lossless data-compression library",
                "libpng", "PNG image library",
                "ffmpeg", "Multimedia framework");
    }

    /** Replaces the description fixture, or clears it with {@code null}. */
    void setDescriptions(Map<String, String> next) {
        this.descriptions = next == null ? Map.of() : Map.copyOf(next);
    }

    /** Reports Homebrew conflicts for the next and later {@code homebrewConflicts} calls. */
    void setHomebrewConflicts(Set<String> binaries) {
        setHomebrewConflicts(binaries, true);
    }

    /** Same fixture with the PATH precedence the hero note must render. */
    void setHomebrewConflicts(Set<String> binaries, boolean homebrewWins) {
        this.homebrewBinaries = binaries == null ? Set.of() : Set.copyOf(binaries);
        this.homebrewWins = homebrewWins;
    }

    /** Fixture for the Guard no-Homebrew state: no qualifying prefix at all. */
    void setHomebrewPresent(boolean present) {
        this.homebrewPresent = present;
    }

    /** Makes the next Homebrew probe fail, like an unreadable prefix. */
    void failHomebrew(boolean fail) {
        this.failHomebrew = fail;
    }

    /** Holds the next Homebrew probe so the Refresh disabled state can be observed. */
    void gateHomebrew() {
        homebrewGate = new CompletableFuture<>();
    }

    void releaseHomebrew() {
        CompletableFuture<Void> gate = homebrewGate;
        if (gate != null) {
            gate.complete(null);
        }
    }

    /** Fixture for the Guard PATH trace panel (#78); {@code null} keeps the panel hidden. */
    void setShellPath(ShellPathAnalyzer.Report report) {
        this.shellPathFixture = report;
    }

    private HomebrewConflicts homebrewReport() {
        if (!homebrewPresent) {
            return HomebrewConflicts.empty();
        }
        List<HomebrewConflictDetector.Conflict> conflicts = new ArrayList<>();
        for (String binary : homebrewBinaries) {
            String homebrewPath = "/opt/homebrew/bin/" + binary;
            String macPortsPath = "/opt/local/bin/" + binary;
            conflicts.add(new HomebrewConflictDetector.Conflict(binary,
                    homebrewWins ? homebrewPath : macPortsPath,
                    homebrewWins ? macPortsPath : homebrewPath,
                    homebrewWins
                            ? HomebrewConflictDetector.Status.SHADOWED
                            : HomebrewConflictDetector.Status.MACPORTS_WINS,
                    true, true));
        }
        return new HomebrewConflicts(true, List.of("/opt/homebrew/bin"), conflicts, false,
                shellPathFixture);
    }

    /** Total gateway calls of every kind; About must leave this untouched. */
    int totalCallCount() {
        return totalCalls.get();
    }

    @Override
    public CompletableFuture<MacPortsStatus> status() {
        totalCalls.incrementAndGet();
        return CompletableFuture.completedFuture(status);
    }

    @Override
    public CompletableFuture<List<PortEntry>> installed(boolean requestedOnly) {
        installedCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        if (!installedFailure.isBlank()) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException(installedFailure));
        }
        if (requestedOnly && failRequested) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Error: requested unavailable"));
        }
        List<PortEntry> current = ports;
        List<PortEntry> visible = requestedOnly
                ? current.stream().filter(entry -> requested.contains(entry.name())).toList()
                : current;
        if (vanishingLibpng && !requestedOnly && fullInstalledCalls.incrementAndGet() >= 2) {
            visible = visible.stream().filter(entry -> !"libpng".equals(entry.name())).toList();
        }
        List<PortEntry> snapshot = visible;
        CompletableFuture<Void> gate = installedGate;
        return gate == null
                ? CompletableFuture.completedFuture(snapshot)
                : gate.thenApply(ignored -> snapshot);
    }

    @Override
    public CompletableFuture<Map<String, String>> outdated() {
        totalCalls.incrementAndGet();
        if (failOutdated) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Error: outdated unavailable"));
        }
        return CompletableFuture.completedFuture(updates);
    }

    @Override
    public CompletableFuture<List<SelectGroup>> selectGroups() {
        selectCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        if (failSelect) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Error: select unavailable"));
        }
        return CompletableFuture.completedFuture(groups);
    }

    @Override
    public CompletableFuture<List<PortSearchHit>> search(String term) {
        searchCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        if (failSearch) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Error: port index is locked"));
        }
        CompletableFuture<List<PortSearchHit>> queued;
        synchronized (queuedSearches) {
            queued = queuedSearches.poll();
        }
        return queued == null ? CompletableFuture.completedFuture(searchResults) : queued;
    }

    @Override
    public CompletableFuture<CategoryBrowse> categoryBrowse(List<String> macPortsCategories) {
        browseCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        if (failBrowse) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Error: port index is locked"));
        }
        CompletableFuture<CategoryBrowse> queued;
        synchronized (queuedBrowses) {
            queued = queuedBrowses.poll();
        }
        return queued == null ? CompletableFuture.completedFuture(browseResults) : queued;
    }

    @Override
    public CompletableFuture<Set<String>> leaves() {
        leavesCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        if (failLeaves) {
            return CompletableFuture.failedFuture(leavesTimedOut
                    ? new IllegalStateException("Reading leaf ports timed out",
                            new TimeoutException())
                    : new IllegalStateException("Error: leaves unavailable"));
        }
        CompletableFuture<Void> gate = leavesGate;
        return gate == null
                ? CompletableFuture.completedFuture(leaves)
                : gate.thenApply(ignored -> leaves);
    }

    @Override
    public CompletableFuture<Map<String, String>> descriptions(Set<String> names) {
        descriptionCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        Map<String, String> answer = new java.util.LinkedHashMap<>();
        for (String name : names) {
            String description = descriptions.get(name);
            if (description != null) {
                answer.put(name, description);
            }
        }
        return CompletableFuture.completedFuture(Map.copyOf(answer));
    }

    @Override
    public CompletableFuture<Set<String>> homebrewConflicts() {
        homebrewCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        return CompletableFuture.completedFuture(homebrewBinaries);
    }

    @Override
    public CompletableFuture<HomebrewConflicts> homebrewDetails() {
        homebrewCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        if (failHomebrew) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Homebrew prefixes unavailable"));
        }
        CompletableFuture<Void> gate = homebrewGate;
        return gate == null
                ? CompletableFuture.completedFuture(homebrewReport())
                : gate.thenApply(ignored -> homebrewReport());
    }

    @Override
    public CompletableFuture<PortDetails> details(String name) {
        detailsCalls.incrementAndGet();
        totalCalls.incrementAndGet();
        if (name == null || name.isBlank()) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("port name must not be blank"));
        }
        String port = name.strip();
        if (failDetails && port.equals("zlib")) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Error: Port zlib not found"));
        }
        List<PortEntry> versions = failVersions
                ? List.of()
                : ports.stream().filter(entry -> entry.name().equals(port)).toList();
        return switch (port) {
            case "zlib" -> CompletableFuture.completedFuture(new PortDetails(
                    new PortInfo("https://www.zlib.net/", "zlib lossless data-compression library",
                            "zlib", List.of("ryandesign")),
                    new PortDependencies(List.of("pkgconfig", "libtool"), List.of("libpng")),
                    List.of(new PortVariant("support", "optional", false),
                            new PortVariant("universal", "optional", false)),
                    List.of("libpng"),
                    versions));
            case "git" -> CompletableFuture.completedFuture(new PortDetails(
                    new PortInfo("https://git-scm.com/", "Distributed version control system",
                            "GPL-2+", List.of("raimue"),
                            "Git is a free and open source distributed version control system.\n\n"
                                    + "It handles everything from small to very large projects "
                                    + "with speed and efficiency."),
                    new PortDependencies(List.of(), List.of("curl", "zlib")),
                    List.of(new PortVariant("universal", "universal binary", false)),
                    List.of(),
                    versions));
            case "aom" -> CompletableFuture.completedFuture(new PortDetails(
                    new PortInfo("", ""),
                    new PortDependencies(List.of(), List.of()),
                    List.of(),
                    List.of(),
                    versions));
            case "libpng" -> CompletableFuture.completedFuture(new PortDetails(
                    new PortInfo("", "PNG image library"),
                    new PortDependencies(List.of(), List.of("zlib")),
                    List.of(new PortVariant("universal", "universal binary", true)),
                    List.of("zlib"),
                    versions));
            case "python314" -> CompletableFuture.completedFuture(new PortDetails(
                    new PortInfo("https://www.python.org/", "Python programming language"),
                    new PortDependencies(List.of(), List.of()),
                    List.of(),
                    List.of(),
                    versions));
            default -> genericDetails
                    ? CompletableFuture.completedFuture(new PortDetails(
                            new PortInfo("", "Bundled catalog port " + port),
                            new PortDependencies(List.of(), List.of()), List.of(), List.of(),
                            versions))
                    : CompletableFuture.failedFuture(
                            new IllegalStateException("Error: Port " + port + " not found"));
        };
    }

    /** Lets unknown port names resolve to neutral details; used by catalog preview tests. */
    FakePortsGateway withGenericDetails() {
        this.genericDetails = true;
        return this;
    }

    @Override
    public CompletableFuture<InstallPreview> preview(String name) {
        previewCalls.incrementAndGet();
        return details(name).thenApply(details -> new InstallPreview(
                name, previewVersion(name, details), categories(name), maintainers(name),
                platforms(name), installSize(name, details), details));
    }

    private static String previewVersion(String name, PortDetails details) {
        return switch (name) {
            case "zlib" -> "1.3.2";
            case "aom" -> "3.15.4";
            case "libpng" -> "1.6.44";
            case "python314" -> "3.14.0";
            default -> details.installedVersions().isEmpty()
                    ? "1.0"
                    : details.installedVersions().get(0).version();
        };
    }

    private static List<String> categories(String name) {
        return switch (name) {
            case "zlib" -> List.of("archivers");
            case "aom" -> List.of("multimedia");
            case "libpng" -> List.of("graphics");
            case "python314" -> List.of("devel", "lang");
            default -> List.of();
        };
    }

    private static List<String> maintainers(String name) {
        return switch (name) {
            case "zlib" -> List.of("ryandesign@macports.org ryandesign", "openmaintainer");
            case "libpng" -> List.of("devans@macports.org devans");
            default -> List.of();
        };
    }

    private static List<String> platforms(String name) {
        return switch (name) {
            case "zlib", "aom", "libpng", "python314" -> List.of("darwin");
            default -> List.of();
        };
    }

    private static String installSize(String name, PortDetails details) {
        return details.installedVersions().isEmpty() ? "" : "1.2 MB";
    }

    int previewCalls() {
        return previewCalls.get();
    }

    @Override
    public CompletableFuture<RunningProcess> startDiagnose(Consumer<String> sink) {
        diagnosticRuns.incrementAndGet();
        if (failDiagnostic) {
            return CompletableFuture.failedFuture(
                    new IllegalStateException("port diagnose is unavailable"));
        }
        CompletableFuture<Void> gate = diagnosticGate;
        CompletableFuture<RunningProcess> started = gate == null
                ? CompletableFuture.completedFuture(emitDiagnostic(sink))
                : gate.thenApply(ignored -> emitDiagnostic(sink));
        return started;
    }

    private RunningProcess emitDiagnostic(Consumer<String> sink) {
        for (String line : diagnosticOutput) {
            sink.accept(line);
        }
        CompletableFuture<Void> gate = diagnosticCompletionGate;
        CompletableFuture<RunResult> completion = gate == null
                ? CompletableFuture.completedFuture(new RunResult(diagnosticExitCode, false, diagnosticCancelled))
                : gate.thenApply(ignored -> new RunResult(diagnosticExitCode, false, diagnosticCancelled));
        return new FinishedProcess(completion, () -> { });
    }

    @Override
    public CompletableFuture<RunningProcess> startPrivileged(List<List<String>> commands,
                                                             Consumer<String> sink) {
        totalCalls.incrementAndGet();
        privilegedCancelRequested = false;
        List<List<String>> copy = commands.stream().map(List::copyOf).toList();
        synchronized (privilegedCommands) {
            privilegedCommands.add(copy);
        }
        applyPendingRemoval();
        CompletableFuture<Void> gate = privilegedGate;
        CompletableFuture<RunningProcess> started = gate == null
                ? CompletableFuture.completedFuture(emitAndFinish(sink))
                : gate.thenApply(ignored -> emitAndFinish(sink));
        return started;
    }

    private RunningProcess emitAndFinish(Consumer<String> sink) {
        for (String line : privilegedOutput) {
            sink.accept(line);
        }
        return finished();
    }

    /** Drops the requested build before the run can complete; a no-op when none was requested. */
    private void applyPendingRemoval() {
        String name = removalName;
        String version = removalVersion;
        if (name == null || version == null) {
            return;
        }
        removalName = null;
        removalVersion = null;
        ports = ports.stream()
                .filter(entry -> !(entry.name().equals(name) && entry.version().equals(version)))
                .toList();
    }

    private RunningProcess finished() {
        CompletableFuture<Void> gate = privilegedCompletionGate;
        CompletableFuture<RunResult> completion = gate == null
                ? CompletableFuture.completedFuture(terminalResult())
                : gate.thenApply(ignored -> terminalResult());
        return new FinishedProcess(completion, this::cancelCurrentRun);
    }

    private RunResult terminalResult() {
        return new RunResult(privilegedExitCode, false, privilegedCancelRequested);
    }

    /** Simulates the progress window's Stop: the run ends canceled, not failed. */
    private void cancelCurrentRun() {
        privilegedCancelCalls.incrementAndGet();
        privilegedCancelRequested = true;
        if (!holdCancelCompletion) {
            releasePrivilegedCompletion();
        }
    }

    /** Keeps the completion gated after a Stop, so the stopping chrome can be observed. */
    void holdCancelCompletion() {
        holdCancelCompletion = true;
    }

    /** How many times the running handle's {@code cancel()} was invoked (Stop path). */
    int privilegedCancelCalls() {
        return privilegedCancelCalls.get();
    }

    private static final class FinishedProcess implements RunningProcess {

        private final CompletableFuture<RunResult> completion;
        private final Runnable cancelAction;

        private FinishedProcess(CompletableFuture<RunResult> completion, Runnable cancelAction) {
            this.completion = completion;
            this.cancelAction = cancelAction;
        }

        @Override
        public CompletableFuture<RunResult> completion() {
            return completion;
        }

        @Override
        public void cancel() {
            cancelAction.run();
        }
    }
}
