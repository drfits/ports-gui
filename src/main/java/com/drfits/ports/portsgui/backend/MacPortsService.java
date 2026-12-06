package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.CategoryBrowse;
import com.drfits.ports.portsgui.core.CategoryBrowseParser;
import com.drfits.ports.portsgui.core.InstalledPortsParser;
import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.InstallPreviewParser;
import com.drfits.ports.portsgui.core.HomebrewConflictDetector;
import com.drfits.ports.portsgui.core.HomebrewConflicts;
import com.drfits.ports.portsgui.core.MacPortsCommands;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.MacPortsVersion;
import com.drfits.ports.portsgui.core.OutdatedPort;
import com.drfits.ports.portsgui.core.OutdatedPortsParser;
import com.drfits.ports.portsgui.core.PortDependencies;
import com.drfits.ports.portsgui.core.PortDependencyParser;
import com.drfits.ports.portsgui.core.PortDependentsParser;
import com.drfits.ports.portsgui.core.PortDescriptions;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortInfo;
import com.drfits.ports.portsgui.core.PortMetadata;
import com.drfits.ports.portsgui.core.PortMetadataStore;
import com.drfits.ports.portsgui.core.PortInfoParser;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.core.PortSearchParser;
import com.drfits.ports.portsgui.core.PortVariant;
import com.drfits.ports.portsgui.core.PortVariantsParser;
import com.drfits.ports.portsgui.core.PrefixLayout;
import com.drfits.ports.portsgui.core.SelectGroup;
import com.drfits.ports.portsgui.core.SelectGroupParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs the {@code port} CLI through the process port. All calls execute on the
 * supplied background executor and stream into bounded capture buffers.
 */
public final class MacPortsService implements PortsGateway {

    private static final Duration STATUS_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration LIST_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration OUTDATED_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration DETAILS_TIMEOUT = Duration.ofSeconds(20);
    private static final Duration SEARCH_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration LEAVES_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration DIAGNOSTIC_TIMEOUT = Duration.ofMinutes(5);
    private static final Duration REPAIR_TIMEOUT = Duration.ofMinutes(30);
    private static final int STATUS_LIMIT = 64 * 1024;
    private static final int LIST_LIMIT = 2 * 1024 * 1024;
    private static final int DETAILS_STDOUT_LIMIT = 256 * 1024;
    private static final int DETAILS_STDERR_LIMIT = 64 * 1024;
    private static final int DETAIL_LIMIT = 200;
    private static final Map<String, String> CHILD_ENV =
            Map.of("LC_ALL", "C", "LANG", "C");
    private static final Logger LOG = Logger.getLogger(MacPortsService.class.getName());

    private final String executable;
    private final ProcessRunner runner;
    private final Executor executor;
    private final PrivilegePort privileges;
    private final PortMetadataStore metadataStore;
    /**
     * Builds from the last full {@code port installed} read; null until the first read. Filtered
     * lists (My Apps) never replace it because they are a subset.
     */
    private volatile Map<String, List<PortEntry>> installedSnapshot;
    /** Installed sizes are machine facts: one refresh invalidates the whole bounded map. */
    private final Map<String, String> sizeCache = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    return size() > SIZE_CACHE;
                }
            });
    /** Variant lists stay static per index; a full list refresh drops this bounded session map. */
    private final Map<String, List<PortVariant>> variantsCache = java.util.Collections
            .synchronizedMap(new java.util.LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<PortVariant>> eldest) {
                    return size() > VARIANT_CACHE;
                }
            });
    private static final int VARIANT_CACHE = 256;
    private static final int SIZE_CACHE = 512;

    public MacPortsService(Path executable, ProcessRunner runner, Executor executor) {
        this(executable, runner, executor, PortMetadataStore.empty());
    }

    /** Cache-backed reads: static metadata from the catalogue, machine facts from the CLI. */
    public MacPortsService(Path executable, ProcessRunner runner, Executor executor,
                           PortMetadataStore metadataStore) {
        this(executable, runner, executor, new MacOsPrivilegePort(runner, executor), metadataStore);
    }

    /** Test seam: the privileged adapter is injectable without touching the real machine. */
    MacPortsService(Path executable, ProcessRunner runner, Executor executor,
                    PrivilegePort privileges) {
        this(executable, runner, executor, privileges, PortMetadataStore.empty());
    }

    MacPortsService(Path executable, ProcessRunner runner, Executor executor,
                    PrivilegePort privileges, PortMetadataStore metadataStore) {
        this.executable = executable.toString();
        this.runner = runner;
        this.executor = executor;
        this.privileges = privileges;
        this.metadataStore = metadataStore == null ? PortMetadataStore.empty() : metadataStore;
    }

    @Override
    public CompletableFuture<MacPortsStatus> status() {
        return CompletableFuture.supplyAsync(this::probeStatus, executor);
    }

    @Override
    public CompletableFuture<List<PortEntry>> installed(boolean requestedOnly) {
        return CompletableFuture.supplyAsync(() -> readInstalled(requestedOnly), executor);
    }

    @Override
    public CompletableFuture<Map<String, String>> outdated() {
        return CompletableFuture.supplyAsync(this::readOutdated, executor);
    }

    @Override
    public CompletableFuture<PortDetails> details(String name) {
        return CompletableFuture.supplyAsync(() -> readDetails(name), executor);
    }

    @Override
    public CompletableFuture<InstallPreview> preview(String name) {
        return CompletableFuture.supplyAsync(() -> readPreview(name), executor);
    }

    @Override
    public CompletableFuture<List<SelectGroup>> selectGroups() {
        return CompletableFuture.supplyAsync(this::readSelectGroups, executor);
    }

    @Override
    public CompletableFuture<List<PortSearchHit>> search(String term) {
        return CompletableFuture.supplyAsync(() -> readSearch(term), executor);
    }

    @Override
    public CompletableFuture<CategoryBrowse> categoryBrowse(List<String> macPortsCategories) {
        List<String> categories = macPortsCategories == null
                ? List.of() : List.copyOf(macPortsCategories);
        if (categories.isEmpty()) {
            return CompletableFuture.completedFuture(CategoryBrowse.empty());
        }
        return CompletableFuture.supplyAsync(() -> readCategoryBrowse(categories), executor);
    }

    @Override
    public CompletableFuture<Set<String>> leaves() {
        return CompletableFuture.supplyAsync(this::readLeaves, executor);
    }

    @Override
    public CompletableFuture<Map<String, String>> descriptions(Set<String> names) {
        Set<String> requested = names == null ? Set.of() : Set.copyOf(names);
        return CompletableFuture.supplyAsync(() -> readDescriptions(requested), executor);
    }

    @Override
    public CompletableFuture<Set<String>> homebrewConflicts() {
        return CompletableFuture.supplyAsync(this::readHomebrewDetails, executor)
                .thenApply(HomebrewConflicts::binaries);
    }

    @Override
    public CompletableFuture<HomebrewConflicts> homebrewDetails() {
        return CompletableFuture.supplyAsync(this::readHomebrewDetails, executor);
    }

    @Override
    public CompletableFuture<RunningProcess> startDiagnose(Consumer<String> sink) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                ProcessRequest request = ProcessRequest.streaming(executable,
                        MacPortsCommands.diagnose(), DIAGNOSTIC_TIMEOUT, sink)
                        .withEnvironment(CHILD_ENV);
                return runner.startStreaming(request);
            } catch (IOException e) {
                throw new IllegalStateException(messageOf(e), e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Boolean> installPrefixWritable() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return PrefixLayout.fromExecutable(Path.of(executable))
                        .map(layout -> Files.isWritable(layout.prefix()))
                        .orElse(false);
            } catch (RuntimeException unavailable) {
                LOG.log(Level.FINE, "MacPorts prefix is not writable", unavailable);
                return false;
            }
        }, executor);
    }

    @Override
    public CompletableFuture<RunningProcess> startUnprivileged(List<String> args,
                                                               Consumer<String> sink) {
        List<String> argv = args == null ? List.of() : List.copyOf(args);
        return CompletableFuture.supplyAsync(() -> {
            try {
                ProcessRequest request = ProcessRequest.streaming(executable, argv,
                        REPAIR_TIMEOUT, sink).withEnvironment(CHILD_ENV);
                return runner.startStreaming(request);
            } catch (IOException e) {
                throw new IllegalStateException(messageOf(e), e);
            }
        }, executor);
    }

    @Override
    public CompletableFuture<RunningProcess> startPrivileged(List<List<String>> commands,
                                                              Consumer<String> sink) {
        return privileges.start(withExecutable(commands), sink);
    }

    /** Every mutating action runs the located {@code port} executable, never a hard-coded path. */
    private List<List<String>> withExecutable(List<List<String>> commands) {
        return commands.stream()
                .map(args -> {
                    List<String> argv = new ArrayList<>(args.size() + 1);
                    argv.add(executable);
                    argv.addAll(args);
                    return List.copyOf(argv);
                })
                .toList();
    }

    private MacPortsStatus probeStatus() {
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(
                    executable, MacPortsCommands.version(), STATUS_TIMEOUT,
                    STATUS_LIMIT, STATUS_LIMIT).withEnvironment(CHILD_ENV));
            if (output.timedOut()) {
                return new MacPortsStatus.Failed("version check timed out");
            }
            var version = MacPortsVersion.parse(output.stdout());
            if (output.exitCode() == 0 && version.isPresent()) {
                return new MacPortsStatus.Available(version.get(), Path.of(executable));
            }
            // stderr may carry warnings even on success: only fall back to it for failures.
            String detail = firstLine(output.stderr().isBlank()
                    ? output.stdout() : output.stderr());
            return new MacPortsStatus.Failed(detail.isBlank()
                    ? "exit code " + output.exitCode()
                    : detail);
        } catch (IOException e) {
            return new MacPortsStatus.Failed(messageOf(e));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new MacPortsStatus.Failed("interrupted");
        }
    }

    private List<PortEntry> readInstalled(boolean requestedOnly) {
        List<String> args = requestedOnly
                ? MacPortsCommands.installedRequested()
                : MacPortsCommands.installed();
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(
                    executable, args, LIST_TIMEOUT,
                    LIST_LIMIT, STATUS_LIMIT).withEnvironment(CHILD_ENV));
            requireSuccess(output, "Reading installed ports");
            List<PortEntry> entries = InstalledPortsParser.parse(output.stdout().lines().toList());
            if (!requestedOnly) {
                installedSnapshot = byName(entries);
                sizeCache.clear();
                variantsCache.clear();
            }
            return entries;
        } catch (IOException e) {
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while reading installed ports", e);
        }
    }

    private static Map<String, List<PortEntry>> byName(List<PortEntry> entries) {
        Map<String, List<PortEntry>> byName = new LinkedHashMap<>();
        for (PortEntry entry : entries) {
            byName.computeIfAbsent(entry.name(), name -> new ArrayList<>(2)).add(entry);
        }
        byName.replaceAll((name, builds) -> List.copyOf(builds));
        return Map.copyOf(byName);
    }

    /**
     * Builds of one port. After the first full list read they come from memory instead of a
     * process; an unread list keeps the CLI path.
     */
    private List<PortEntry> installedVersions(String name) {
        Map<String, List<PortEntry>> snapshot = installedSnapshot;
        if (snapshot != null) {
            return snapshot.getOrDefault(name, List.of());
        }
        return optionalDetail(
                () -> runDetail(MacPortsCommands.installedFor(name)),
                lines -> InstalledPortsParser.parse(lines).stream()
                        .filter(entry -> entry.name().equals(name.strip()))
                        .toList(),
                List.of(),
                "installed versions of " + name);
    }

    private Map<String, String> readOutdated() {
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(
                    executable, MacPortsCommands.outdated(), OUTDATED_TIMEOUT,
                    LIST_LIMIT, STATUS_LIMIT).withEnvironment(CHILD_ENV));
            requireSuccess(output, "Checking outdated ports");
            Map<String, String> updates = new LinkedHashMap<>();
            for (OutdatedPort port : OutdatedPortsParser.parse(output.stdout().lines().toList())) {
                // Installed versions may carry +variants; PortRow keys use the base version.
                updates.put(port.name() + "@" + baseVersion(port.installed()), port.latest());
            }
            return Map.copyOf(updates);
        } catch (IOException e) {
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while checking outdated ports", e);
        }
    }

    private PortDetails readDetails(String name) {
        Optional<PortMetadata> cached = metadataStore.find(name);
        if (cached.isPresent()) {
            return readCachedDetails(cached.get());
        }
        ProcessOutput infoOutput;
        try {
            infoOutput = runDetail(MacPortsCommands.infoFields(name));
        } catch (IOException e) {
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while reading port details", e);
        }
        requireSuccess(infoOutput, "Reading port info for " + name);
        PortInfo info = PortInfoParser.parse(infoOutput.stdout().lines().toList());
        String license = optionalDetail(
                () -> runDetail(MacPortsCommands.infoLicense(name)),
                PortInfoParser::parseLicense,
                "",
                "license for " + name);
        List<String> maintainers = optionalDetail(
                () -> runDetail(MacPortsCommands.infoMaintainers(name)),
                PortInfoParser::parseMaintainers,
                List.of(),
                "maintainers for " + name);
        info = new PortInfo(info.homepage(), info.description(), license, maintainers);

        PortDependencies dependencies = optionalDetail(
                () -> runDetail(MacPortsCommands.deps(name)),
                PortDependencyParser::parse,
                new PortDependencies(List.of(), List.of()),
                "dependencies for " + name);
        List<PortVariant> variants = variants(name);
        List<String> dependents = optionalDetail(
                () -> runDetail(MacPortsCommands.dependents(name)),
                PortDependentsParser::parse,
                List.of(),
                "dependents for " + name);
        List<PortEntry> installedVersions = installedVersions(name.strip());
        String longDescription = optionalDetail(
                () -> runDetail(MacPortsCommands.infoLongDescription(name)),
                PortInfoParser::parseLongDescription,
                "",
                "long description for " + name);
        info = new PortInfo(info.homepage(), info.description(), license, maintainers,
                longDescription);

        return new PortDetails(info, dependencies, variants, dependents, installedVersions);
    }

    private InstallPreview readPreview(String name) {
        Optional<PortMetadata> cached = metadataStore.find(name);
        if (cached.isPresent()) {
            return readCachedPreview(cached.get());
        }
        ProcessOutput infoOutput;
        try {
            infoOutput = runDetail(MacPortsCommands.infoPreview(name));
        } catch (IOException e) {
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while reading install preview", e);
        }
        requireSuccess(infoOutput, "Reading install preview for " + name);
        InstallPreviewParser.Fields fields =
                InstallPreviewParser.parseInfo(infoOutput.stdout().lines().toList());

        PortDependencies dependencies = optionalDetail(
                () -> runDetail(MacPortsCommands.deps(name)),
                PortDependencyParser::parse,
                new PortDependencies(List.of(), List.of()),
                "dependencies for " + name);
        List<PortVariant> variants = variants(name);
        List<PortEntry> installedVersions = installedVersions(name);
        String installSize = installSize(name, installedVersions);
        String longDescription = optionalDetail(
                () -> runDetail(MacPortsCommands.infoLongDescription(name)),
                PortInfoParser::parseLongDescription,
                "",
                "long description of " + name);

        PortInfo info = new PortInfo(fields.info().homepage(), fields.info().description(),
                fields.info().license(), List.of(), longDescription);
        PortDetails details = new PortDetails(info, dependencies, variants, List.of(),
                installedVersions);
        return new InstallPreview(name, fields.version(), fields.categories(),
                fields.maintainers(), fields.platforms(), installSize, details);
    }

    /**
     * Variants from the catalogue's warmed text, then the session map, then one CLI call. The
     * parser is the same on both paths, so the UI never sees two shapes.
     */
    private List<PortVariant> variants(String name) {
        String key = name.strip();
        List<PortVariant> cached = variantsCache.get(key);
        if (cached != null) {
            return cached;
        }
        List<PortVariant> variants = metadataStore.variantsText(key)
                .map(text -> PortVariantsParser.parse(text.lines().toList()))
                .orElseGet(() -> optionalDetail(
                        () -> runDetail(MacPortsCommands.variants(key)),
                        PortVariantsParser::parse,
                        List.of(),
                        "variants for " + key));
        variantsCache.put(key, variants);
        return variants;
    }

    /** Size of one installed port, bounded and dropped by the first full list refresh. */
    private String installSize(String name, List<PortEntry> installed) {
        if (installed.isEmpty()) {
            return "";
        }
        String cached = sizeCache.get(name);
        if (cached != null) {
            return cached;
        }
        String size = optionalDetail(() -> runDetail(MacPortsCommands.contentsSize(name)),
                InstallPreviewParser::parseContentsSize, "",
                "installed size of " + name);
        sizeCache.put(name, size);
        return size;
    }

    /** Inspector data from the cache: one variants call and one installed call, no info/deps. */
    private PortDetails readCachedDetails(PortMetadata metadata) {
        String name = metadata.name();
        List<PortVariant> variants = variants(name);
        List<PortEntry> installedVersions = installedVersions(name);
        return new PortDetails(metadata.toInfo(), metadata.toDependencies(), variants,
                metadataStore.dependents(name), installedVersions);
    }

    /** Preview data from the cache: version, categories and platforms are already known. */
    private InstallPreview readCachedPreview(PortMetadata metadata) {
        String name = metadata.name();
        List<PortVariant> variants = variants(name);
        List<PortEntry> installedVersions = installedVersions(name);
        String installSize = installSize(name, installedVersions);
        PortDetails details = new PortDetails(metadata.toInfo(), metadata.toDependencies(),
                variants, List.of(), installedVersions);
        return new InstallPreview(name, metadata.version(), metadata.categories(),
                metadata.maintainers(), metadata.platforms(), installSize, details);
    }

    private List<PortSearchHit> readSearch(String term) {
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(
                    executable, MacPortsCommands.searchDetailed(term), SEARCH_TIMEOUT,
                    LIST_LIMIT, STATUS_LIMIT).withEnvironment(CHILD_ENV));
            requireSuccess(output, "Searching ports");
            return PortSearchParser.parseHits(output.stdout().lines().toList(),
                    PortSearchParser.MAX_PARSED);
        } catch (IOException e) {
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while searching ports", e);
        }
    }

    /**
     * One bounded live category browse: repeated {@code --category} flags, non-quiet line output,
     * existing child environment, timeout and capture limits. Raw output is parsed once and never
     * retained.
     */
    private CategoryBrowse readCategoryBrowse(List<String> categories) {
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(
                    executable, MacPortsCommands.categoryBrowse(categories), SEARCH_TIMEOUT,
                    LIST_LIMIT, STATUS_LIMIT).withEnvironment(CHILD_ENV));
            requireSuccess(output, "Browsing ports");
            return CategoryBrowseParser.parse(output.stdout().lines().toList());
        } catch (IOException e) {
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while browsing ports", e);
        }
    }

    /**
     * Short descriptions from the catalogue first; only the names the cache does not know yet are
     * asked from the CLI in one bounded regex batch. A warm cache costs no process at all.
     */
    private Map<String, String> readDescriptions(Set<String> names) {
        if (names == null || names.isEmpty()) {
            return Map.of();
        }
        Map<String, String> cached = metadataStore.descriptions(names);
        LinkedHashSet<String> missing = new LinkedHashSet<>(names);
        missing.removeAll(cached.keySet());
        if (missing.isEmpty()) {
            return cached;
        }
        Map<String, String> fromCli;
        try {
            fromCli = readCliDescriptions(missing);
        } catch (IllegalStateException failure) {
            if (!cached.isEmpty()) {
                return cached;
            }
            throw failure;
        }
        if (cached.isEmpty() || fromCli.isEmpty()) {
            return cached.isEmpty() ? fromCli : cached;
        }
        Map<String, String> merged = new LinkedHashMap<>(cached);
        merged.putAll(fromCli);
        return Map.copyOf(merged);
    }

    private Map<String, String> readCliDescriptions(Set<String> names) {
        Optional<String> expression = PortDescriptions.expression(names);
        if (expression.isEmpty()) {
            return Map.of();
        }
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(
                    executable, MacPortsCommands.searchNames(expression.get()), SEARCH_TIMEOUT,
                    LIST_LIMIT, STATUS_LIMIT).withEnvironment(CHILD_ENV));
            requireSuccess(output, "Reading port descriptions");
            return PortDescriptions.collect(PortSearchParser.parseHits(
                    output.stdout().lines().toList(), PortDescriptions.MAX_NAMES), names);
        } catch (IOException e) {
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while reading port descriptions", e);
        }
    }

    /** Read-only and process-free: one detector run, bounded by the detector's own caps. */
    private HomebrewConflicts readHomebrewDetails() {
        try {
            HomebrewConflictDetector.Report report = HomebrewConflictDetector.system().detect();
            return new HomebrewConflicts(report.homebrewPresent(), report.homebrewPrefixes(),
                    report.conflicts(), report.truncated(), report.shellPath());
        } catch (RuntimeException unavailable) {
            LOG.log(Level.FINE, "Ignoring unreadable Homebrew conflict report", unavailable);
            return HomebrewConflicts.empty();
        }
    }

    private List<SelectGroup> readSelectGroups() {
        try {
            ProcessOutput output = runDetail(MacPortsCommands.selectSummary());
            requireSuccess(output, "Reading select groups");
            return SelectGroupParser.parse(output.stdout().lines().toList());
        } catch (IOException e) {
            LOG.log(Level.FINE, "Ignoring unreadable select summary", e);
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.log(Level.FINE, "Interrupted while reading select summary", e);
            throw new IllegalStateException("Interrupted while reading select groups", e);
        } catch (IllegalStateException e) {
            LOG.log(Level.FINE, "Ignoring unreadable select summary: {0}", e.getMessage());
            throw e;
        }
    }

    private ProcessOutput runDetail(List<String> args) throws IOException, InterruptedException {
        return runner.run(ProcessRequest.capture(executable, args, DETAILS_TIMEOUT,
                DETAILS_STDOUT_LIMIT, DETAILS_STDERR_LIMIT).withEnvironment(CHILD_ENV));
    }

    private Set<String> readLeaves() {
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(
                    executable, MacPortsCommands.leaves(), LEAVES_TIMEOUT,
                    STATUS_LIMIT, STATUS_LIMIT).withEnvironment(CHILD_ENV));
            if (output.timedOut()) {
                throw new IllegalStateException("Reading leaf ports timed out",
                        new TimeoutException());
            }
            requireSuccess(output, "Reading leaf ports");
            Set<String> leaves = new LinkedHashSet<>();
            for (String line : output.stdout().lines().toList()) {
                String name = line.strip();
                if (!name.isEmpty()) {
                    leaves.add(name);
                }
            }
            return Set.copyOf(leaves);
        } catch (IOException e) {
            throw new IllegalStateException(messageOf(e), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while reading leaf ports", e);
        }
    }

    @FunctionalInterface
    private interface DetailCall {
        ProcessOutput run() throws IOException, InterruptedException;
    }

    private static <T> T optionalDetail(DetailCall call, Function<List<String>, T> parser,
                                        T fallback, String what) {
        try {
            ProcessOutput output = call.run();
            if (output.timedOut() || output.exitCode() != 0) {
                LOG.log(Level.FINE, "Ignoring failed lookup for {0}: exit {1}",
                        new Object[] {what, output.exitCode()});
                return fallback;
            }
            return parser.apply(output.stdout().lines().toList());
        } catch (IOException e) {
            LOG.log(Level.FINE, "Ignoring failed lookup for " + what, e);
            return fallback;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.log(Level.FINE, "Interrupted during lookup for " + what, e);
            return fallback;
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "Ignoring unreadable output for " + what, e);
            return fallback;
        }
    }

    private static void requireSuccess(ProcessOutput output, String action) {
        if (output.timedOut()) {
            throw new IllegalStateException(action + " timed out");
        }
        if (output.exitCode() != 0) {
            String detail = firstLine(output.stderr().isBlank()
                    ? output.stdout() : output.stderr());
            throw new IllegalStateException(detail.isBlank()
                    ? "port exited with code " + output.exitCode()
                    : detail);
        }
    }

    private static String firstLine(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String line = text.lines().findFirst().orElse("").strip();
        return line.length() > DETAIL_LIMIT ? line.substring(0, DETAIL_LIMIT) + "…" : line;
    }

    private static String messageOf(IOException e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName() : message;
    }

    /** Strips build variants from an installed version: {@code 3.14.0_1+lto} becomes {@code 3.14.0_1}. */
    private static String baseVersion(String installed) {
        int plus = installed.indexOf('+');
        return plus < 0 ? installed : installed.substring(0, plus);
    }
}
