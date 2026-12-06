package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.CategoryBrowse;
import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.MacPortsCommands;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.PortDependencies;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortInfo;
import com.drfits.ports.portsgui.core.PortMetadata;
import com.drfits.ports.portsgui.core.PortMetadataStore;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.core.PortVariant;
import com.drfits.ports.portsgui.core.SelectGroup;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacPortsServiceTest {

    private static final Path PORT = Path.of("/opt/local/bin/port");

    @Test
    void statusReturnsVersionAndExecutable() {
        FakeRunner runner = new FakeRunner(
                new ProcessOutput(0, "Version: 2.12.7\n", "", false));
        MacPortsService service = service(runner);

        MacPortsStatus status = service.status().join();

        assertInstanceOf(MacPortsStatus.Available.class, status);
        assertEquals("2.12.7", status.label());
        assertEquals(MacPortsCommands.version(), runner.lastRequest.args());
        assertEquals("C", runner.lastRequest.environment().get("LC_ALL"));
    }

    @Test
    void bareVersionFromQuietModeStillResolves() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0, "2.12.7\n", "", false));

        MacPortsStatus status = service(runner).status().join();

        assertEquals("2.12.7", status.label());
    }

    @Test
    void diagnoseStreamsTheDocumentedArgvWithCEnvironment() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0, "", "", false));
        MacPortsService service = service(runner);

        RunningProcess diagnose = service.startDiagnose(line -> { }).join();
        assertEquals(0, diagnose.completion().join().exitCode());
        assertEquals(List.of("diagnose"), runner.lastStreaming.args());
        assertEquals("C", runner.lastStreaming.environment().get("LC_ALL"));
        assertEquals("C", runner.lastStreaming.environment().get("LANG"));
        assertEquals(PORT.toString(), runner.lastStreaming.executable());
    }

    @Test
    void writablePrefixIsDetectedFromTheExecutable(@org.junit.jupiter.api.io.TempDir Path prefix)
            throws IOException {
        Path port = java.nio.file.Files.createDirectories(prefix.resolve("bin")).resolve("port");
        java.nio.file.Files.writeString(port, "");
        FakeRunner runner = new FakeRunner(new ProcessOutput(0, "", "", false));

        assertTrue(service(port, runner).installPrefixWritable().join());
    }

    @Test
    void unresolvablePrefixIsTreatedAsNotWritable() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0, "", "", false));

        assertFalse(service(Path.of("port"), runner).installPrefixWritable().join());
    }

    @Test
    void unprivilegedRepairStreamsTheRepairArgvWithCEnvironment() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0, "", "", false));
        List<String> lines = new ArrayList<>();
        MacPortsService service = service(runner);

        RunningProcess repair = service.startUnprivileged(
                MacPortsCommands.revUpgrade(), lines::add).join();

        assertEquals(0, repair.completion().join().exitCode());
        assertEquals(List.of("rev-upgrade"), runner.lastStreaming.args());
        assertEquals("C", runner.lastStreaming.environment().get("LC_ALL"));
        assertEquals(PORT.toString(), runner.lastStreaming.executable());
    }

    @Test
    void failedVersionBecomesFailedStatusWithDetail() {
        FakeRunner runner = new FakeRunner(
                new ProcessOutput(1, "", "Error: port database is locked\n", false));

        MacPortsStatus status = service(runner).status().join();

        assertInstanceOf(MacPortsStatus.Failed.class, status);
        assertEquals("error: Error: port database is locked", status.label());
    }

    @Test
    void timedOutVersionIsReportedHonestly() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(-1, "", "", true));

        MacPortsStatus status = service(runner).status().join();

        assertEquals("error: version check timed out", status.label());
    }

    @Test
    void installedReturnsParsedEntries() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0,
                "  aom @3.15.1_0\n  aom @3.15.3_0 (active)\n", "", false));

        List<PortEntry> ports = service(runner).installed(false).join();

        assertEquals(List.of(
                new PortEntry("aom", "3.15.1_0", false),
                new PortEntry("aom", "3.15.3_0", true)), ports);
        assertEquals(MacPortsCommands.installed(), runner.lastRequest.args());
    }

    @Test
    void requestedOnlySwitchesTheCommand() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0,
                "  zlib @1.3.1_0 (active)\n", "", false));

        service(runner).installed(true).join();

        assertEquals(MacPortsCommands.installedRequested(), runner.lastRequest.args());
    }

    @Test
    void installedFailureCarriesCliDetail() {
        FakeRunner runner = new FakeRunner(
                new ProcessOutput(1, "", "Error: could not read receipts\n", false));

        CompletionException error = assertThrows(CompletionException.class,
                () -> service(runner).installed(false).join());

        assertTrue(error.getCause().getMessage().contains("could not read receipts"));
    }

    @Test
    void outdatedIsKeyedByNameAndInstalledVersion() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0,
                "zlib                     1.3.1_0 < 1.3.2_0\n", "", false));

        Map<String, String> updates = service(runner).outdated().join();

        assertEquals(Map.of("zlib@1.3.1_0", "1.3.2_0"), updates);
        assertEquals(MacPortsCommands.outdated(), runner.lastRequest.args());
    }

    @Test
    void outdatedStripsVariantsFromTheInstalledKey() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0,
                "python314            3.14.0_1+lto+optimizations < 3.14.1_0\n", "", false));

        Map<String, String> updates = service(runner).outdated().join();

        assertEquals(Map.of("python314@3.14.0_1", "3.14.1_0"), updates);
    }

    @Test
    void privilegedRunPrefixesTheLocatedExecutableAndDelegatesToOnePort() {
        InjectedPrivilege privileges = new InjectedPrivilege();

        RunningProcess returned = new MacPortsService(
                PORT, new FakeRunner(new ProcessOutput(0, "", "", false)), Runnable::run, privileges)
                .startPrivileged(List.of(
                        List.of("upgrade", "zlib"),
                        List.of("-N", "reclaim")), line -> { })
                .join();

        assertSame(privileges.process, returned, "the port's handle is returned unchanged");
        assertEquals(List.of(
                List.of("/opt/local/bin/port", "upgrade", "zlib"),
                List.of("/opt/local/bin/port", "-N", "reclaim")), privileges.lastCommands);
    }

    @Test
    void privilegedStartFailurePropagates() {
        InjectedPrivilege privileges = new InjectedPrivilege();
        privileges.failure = new IllegalStateException("authorization unavailable");

        CompletionException error = assertThrows(CompletionException.class,
                () -> new MacPortsService(
                        PORT, new FakeRunner(new ProcessOutput(0, "", "", false)), Runnable::run,
                        privileges)
                        .startPrivileged(List.of(MacPortsCommands.upgrade("zlib")), line -> { })
                        .join());

        assertEquals("authorization unavailable", error.getCause().getMessage());
    }

    @Test
    void defaultConstructorUsesTheMacOsPrivilegeAdapter() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0, "", "", false));

        service(runner).startPrivileged(
                List.of(MacPortsCommands.upgrade("zlib")), line -> { }).join();

        assertEquals("/usr/bin/sudo", runner.lastStreaming.executable());
        assertEquals("-n", runner.lastStreaming.args().get(0));
        assertTrue(runner.lastStreaming.args().get(3).contains("/opt/local/bin/port upgrade zlib"));
    }

    /** Test double that records the delegation and returns a fixed handle or failure. */
    private static final class InjectedPrivilege implements PrivilegePort {

        private final RunningProcess process = new RunningProcess() {
            private final CompletableFuture<RunResult> completion =
                    CompletableFuture.completedFuture(new RunResult(0, false, false));

            @Override
            public CompletableFuture<RunResult> completion() {
                return completion;
            }

            @Override
            public void cancel() {
                // finished
            }
        };
        private List<List<String>> lastCommands;
        private RuntimeException failure;

        @Override
        public CompletableFuture<RunningProcess> start(List<List<String>> commands,
                                                       java.util.function.Consumer<String> sink) {
            lastCommands = commands;
            return failure == null
                    ? CompletableFuture.completedFuture(process)
                    : CompletableFuture.failedFuture(failure);
        }
    }

    @Test
    void ioFailureBecomesFailedStatus() {
        ProcessRunner runner = new ProcessRunner() {
            @Override
            public ProcessOutput run(ProcessRequest request) throws IOException {
                throw new IOException("port disappeared");
            }

            @Override
            public RunningProcess startStreaming(ProcessRequest request) {
                throw new UnsupportedOperationException();
            }
        };

        MacPortsStatus status = service(runner).status().join();

        assertEquals("error: port disappeared", status.label());
    }

    @Test
    void detailsAggregateInfoDependenciesVariantsAndDependents() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "info", new ProcessOutput(0,
                        "https://www.zlib.net/\nzlib lossless data-compression library\n", "", false),
                "license", new ProcessOutput(0, "zlib\n", "", false),
                "maintainers", new ProcessOutput(0, "ryandesign, openmaintainer\n", "", false),
                "deps", new ProcessOutput(0,
                        "Extract Dependencies: xz\n"
                                + "Build Dependencies: cmake, pkgconfig\n"
                                + "Library Dependencies: libpng\n", "", false),
                "variants", new ProcessOutput(0,
                        "   support: optional\n[+]universal: universal binary\n", "", false),
                "dependents", new ProcessOutput(0, "libpng\ncairo\nlibpng\n", "", false),
                "installed", new ProcessOutput(0,
                        "  zlib @1.3.1_0 (active)\n  zlib @1.2.13_0\n  libpng @1.6.43_0\n",
                        "", false),
                "longDescription", new ProcessOutput(0,
                        "zlib is a lossless data-compression library.\n\n"
                                + "It implements the DEFLATE algorithm.\n", "", false)));

        PortDetails details = service(runner).details("zlib").join();

        assertEquals("https://www.zlib.net/", details.info().homepage());
        assertEquals("zlib lossless data-compression library", details.info().description());
        assertEquals("zlib is a lossless data-compression library.\n\n"
                + "It implements the DEFLATE algorithm.", details.info().longDescription());
        assertEquals(details.info().longDescription(), details.info().displayDescription());
        assertEquals("zlib", details.info().license());
        assertEquals(List.of("ryandesign", "openmaintainer"), details.info().maintainers());
        assertEquals(List.of("cmake", "pkgconfig", "xz"), details.dependencies().build());
        assertEquals(List.of("libpng"), details.dependencies().runtime());
        assertEquals(List.of(
                new PortVariant("support", "optional", false),
                new PortVariant("universal", "universal binary", true)), details.variants());
        assertEquals(List.of("cairo", "libpng"), details.dependents());
        assertEquals(List.of(
                new PortEntry("zlib", "1.3.1_0", true),
                new PortEntry("zlib", "1.2.13_0", false)), details.installedVersions());
        assertEquals(8, runner.requests.size());
        assertEquals(MacPortsCommands.infoFields("zlib"), runner.requests.get(0).args());
        assertEquals(MacPortsCommands.infoLicense("zlib"), runner.requests.get(1).args());
        assertEquals(MacPortsCommands.infoMaintainers("zlib"), runner.requests.get(2).args());
        assertEquals(MacPortsCommands.deps("zlib"), runner.requests.get(3).args());
        assertEquals(MacPortsCommands.variants("zlib"), runner.requests.get(4).args());
        assertEquals(MacPortsCommands.dependents("zlib"), runner.requests.get(5).args());
        assertEquals(MacPortsCommands.installedFor("zlib"), runner.requests.get(6).args());
        assertEquals(MacPortsCommands.infoLongDescription("zlib"), runner.requests.get(7).args());
        assertEquals(1, runner.requests.stream()
                .filter(request -> request.args().contains("--long_description")).count());
        assertEquals("C", runner.requests.get(0).environment().get("LC_ALL"));
        assertEquals("C", runner.requests.get(6).environment().get("LC_ALL"));
        assertEquals("C", runner.requests.get(7).environment().get("LC_ALL"));
    }

    @Test
    void previewReadsTheIndexRowVariantsAndInstalledSize() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "previewInfo", new ProcessOutput(0,
                        "1.4\tarchivers\tryandesign@macports.org ryandesign,openmaintainer"
                                + "\tdarwin,freebsd\thttps://www.zlib.net/\tzlib\tzlib library\n",
                        "", false),
                "deps", new ProcessOutput(0, "Build Dependencies: cmake\n", "", false),
                "variants", new ProcessOutput(0,
                        "[+]universal: universal binary\n  x11: X11 support\n", "", false),
                "installed", new ProcessOutput(0,
                        "  zlib @1.3.1_0 (active)\n  libpng @1.6.43_0\n", "", false),
                "contents", new ProcessOutput(0,
                        "1024 /opt/local/bin/zlib\n2048 /opt/local/lib/libz.dylib\n",
                        "", false),
                "longDescription", new ProcessOutput(0,
                        "zlib is a lossless data-compression library.\n\n"
                                + "It implements the DEFLATE algorithm.\n", "", false)));

        InstallPreview preview = service(runner).preview("zlib").join();

        assertEquals("zlib", preview.name());
        assertEquals("1.4", preview.version());
        assertEquals(List.of("archivers"), preview.categories());
        assertEquals(List.of("ryandesign@macports.org ryandesign", "openmaintainer"),
                preview.maintainers());
        assertEquals(List.of("darwin", "freebsd"), preview.platforms());
        assertEquals("https://www.zlib.net/", preview.info().homepage());
        assertEquals("zlib library", preview.info().description());
        assertEquals("zlib is a lossless data-compression library.\n\n"
                + "It implements the DEFLATE algorithm.", preview.info().displayDescription());
        assertEquals("zlib", preview.info().license());
        assertEquals(List.of("cmake"), preview.dependencies().build());
        assertEquals(List.of(new PortVariant("universal", "universal binary", true),
                new PortVariant("x11", "X11 support", false)), preview.variants());
        assertEquals(List.of(new PortEntry("zlib", "1.3.1_0", true)),
                preview.installedVersions());
        assertEquals("3.0 KB", preview.installSize());
        assertEquals(MacPortsCommands.infoPreview("zlib"), runner.requests.get(0).args());
        assertEquals(MacPortsCommands.contentsSize("zlib"), runner.requests.get(4).args());
        assertEquals(MacPortsCommands.infoLongDescription("zlib"), runner.requests.get(5).args());
        assertEquals(6, runner.requests.size());
        assertEquals(1, runner.requests.stream()
                .filter(request -> request.args().contains("--long_description")).count());
        assertEquals("C", runner.requests.get(0).environment().get("LC_ALL"));
        assertEquals("C", runner.requests.get(5).environment().get("LC_ALL"));
    }

    @Test
    void previewForNotInstalledPortSkipsTheContentsRead() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "previewInfo", new ProcessOutput(0,
                        "1.6.44\tgraphics\tdevans@macports.org devans\tdarwin"
                                + "\thttps://www.libpng.org/\tzlib\tPNG library\n", "", false),
                "deps", new ProcessOutput(0, "", "", false),
                "variants", new ProcessOutput(0, "", "", false),
                "installed", new ProcessOutput(0, "  zlib @1.3.1_0\n", "", false)));

        InstallPreview preview = service(runner).preview("libpng").join();

        assertEquals("", preview.installSize());
        assertEquals("PNG library", preview.info().displayDescription());
        assertEquals(5, runner.requests.size());
        assertEquals(MacPortsCommands.installedFor("libpng"), runner.requests.get(3).args());
        assertEquals(MacPortsCommands.infoLongDescription("libpng"),
                runner.requests.get(4).args());
    }

    @Test
    void previewFailsWhenTheIndexRowCannotBeRead() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "previewInfo", new ProcessOutput(1, "", "Error: Port nope not found\n", false)));

        CompletionException error = assertThrows(CompletionException.class,
                () -> service(runner).preview("nope").join());

        assertTrue(error.getCause().getMessage().contains("not found"));
        assertEquals(1, runner.requests.size());
    }

    @Test
    void failingInfoFailsTheDetailsFuture() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "info", new ProcessOutput(1, "", "Error: Port nope not found\n", false)));

        CompletionException error = assertThrows(CompletionException.class,
                () -> service(runner).details("nope").join());

        assertTrue(error.getCause().getMessage().contains("not found"));
        assertEquals(1, runner.requests.size());
    }

    @Test
    void failingDepsIsToleratedAsEmpty() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "info", new ProcessOutput(0, "https://example.org\nsummary\n", "", false),
                "license", new ProcessOutput(0, "BSD\n", "", false),
                "deps", new ProcessOutput(1, "", "Error: deps failed\n", false),
                "variants", new ProcessOutput(0, "[+]universal: both\n", "", false),
                "dependents", new ProcessOutput(0, "libpng\n", "", false),
                "installed", new ProcessOutput(0, "  zlib @1.3.1_0 (active)\n", "", false)));

        PortDetails details = service(runner).details("zlib").join();

        assertEquals(new PortDependencies(List.of(), List.of()), details.dependencies());
        assertEquals(List.of(new PortVariant("universal", "both", true)), details.variants());
        assertEquals(List.of("libpng"), details.dependents());
        assertEquals("BSD", details.info().license());
        assertEquals("summary", details.info().displayDescription());
        assertEquals(List.of(new PortEntry("zlib", "1.3.1_0", true)),
                details.installedVersions());
        assertEquals(8, runner.requests.size());
    }

    @Test
    void failingInstalledVersionsReadIsToleratedAsEmpty() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "info", new ProcessOutput(0, "https://example.org\nsummary\n", "", false),
                "license", new ProcessOutput(0, "", "", false),
                "deps", new ProcessOutput(0, "", "", false),
                "variants", new ProcessOutput(0, "", "", false),
                "dependents", new ProcessOutput(0, "", "", false),
                "installed", new ProcessOutput(1, "", "Error: registry locked\n", false)));

        PortDetails details = service(runner).details("zlib").join();

        assertTrue(details.installedVersions().isEmpty());
        assertEquals("summary", details.info().description());
        assertEquals(8, runner.requests.size());
    }

    @Test
    void failedLongDescriptionReadFallsBackToTheSummary() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "info", new ProcessOutput(0, "https://example.org\nsummary\n", "", false),
                "longDescription", new ProcessOutput(1, "", "Error: no long description\n",
                        false)));

        PortDetails details = service(runner).details("zlib").join();

        assertEquals("", details.info().longDescription());
        assertEquals("summary", details.info().displayDescription());
        assertEquals(MacPortsCommands.infoLongDescription("zlib"),
                runner.requests.get(runner.requests.size() - 1).args());
    }

    @Test
    void searchReturnsDetailedHitsOffTheLineCommand() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "search", new ProcessOutput(0,
                        "Warning: index is stale\n"
                                + "zlib\t1.3.1\tarchivers\tzlib lossless data-compression library\n"
                                + "libpng\t1.6.43\tgraphics\tPNG image library\n"
                                + "zlib\t9.9\tother\tduplicate\n", "", false)));

        List<PortSearchHit> hits = service(runner).search("z").join();

        assertEquals(List.of("zlib", "libpng"), hits.stream().map(PortSearchHit::name).toList());
        assertEquals("archivers", hits.get(0).categories().get(0));
        assertEquals("PNG image library", hits.get(1).description());
        ProcessRequest request = runner.requests.get(0);
        assertEquals(MacPortsCommands.searchDetailed("z"), request.args());
        assertEquals("C", request.environment().get("LC_ALL"));
    }

    @Test
    void categoryBrowseRunsOneRepeatedFlagCommandAndCountsDistinctPorts() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "search", new ProcessOutput(0,
                        "git\t2.47\tdevel\tVersion control\n"
                                + "python313\t3.13\tlang\tInterpreter\n"
                                + "git\t2.47\tdevel\tVersion control\n"
                                + "Warning: index is stale\n", "", false)));

        CategoryBrowse browse = service(runner)
                .categoryBrowse(List.of("devel", "lang")).join();

        assertEquals(2, browse.total());
        assertEquals(List.of("git", "python313"),
                browse.hits().stream().map(PortSearchHit::name).toList());
        assertEquals(Set.of("git", "python313"), browse.names());
        assertEquals(1, runner.requests.size());
        ProcessRequest request = runner.requests.get(0);
        assertEquals(MacPortsCommands.categoryBrowse(List.of("devel", "lang")), request.args());
        assertEquals("C", request.environment().get("LC_ALL"));
    }

    @Test
    void failingSearchFailsTheFutureWithThePortMessage() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "search", new ProcessOutput(1, "", "Error: port index is locked\n", false)));

        CompletionException error = assertThrows(CompletionException.class,
                () -> service(runner).search("zl").join());

        assertTrue(error.getCause().getMessage().contains("index is locked"));
    }

    @Test
    void descriptionsUseOneAnchoredRegexSearchAndSkipBlankNames() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0,
                "zlib\t1.3.1\tarchivers\tzlib lossless data-compression library\n", "", false));

        Map<String, String> descriptions = service(runner)
                .descriptions(new java.util.LinkedHashSet<>(List.of("zlib"))).join();

        assertEquals(Map.of("zlib", "zlib lossless data-compression library"), descriptions);
        assertEquals(List.of("search", "--name", "--line", "--regex", "^(zlib)$"),
                runner.lastRequest.args());
        assertEquals("C", runner.lastRequest.environment().get("LC_ALL"));

        FakeRunner untouched = new FakeRunner(new ProcessOutput(0, "", "", false));
        assertTrue(service(untouched).descriptions(Set.of()).join().isEmpty());
        assertTrue(untouched.lastRequest.args().isEmpty(), "blank names run no process");
    }

    @Test
    void warmDescriptionsRunNoProcessAndOnlyMissesReachTheCli() {
        PortMetadataStore store = new PortMetadataStore() {
            @Override
            public Optional<PortMetadata> find(String name) {
                return Optional.empty();
            }

            @Override
            public List<String> dependents(String dependency) {
                return List.of();
            }

            @Override
            public Map<String, String> descriptions(Set<String> names) {
                return names.contains("zlib") ? Map.of("zlib", "cached summary") : Map.of();
            }
        };
        FakeRunner untouched = new FakeRunner(new ProcessOutput(0, "", "", false));

        Map<String, String> warm = new MacPortsService(PORT, untouched, Runnable::run, store)
                .descriptions(Set.of("zlib")).join();

        assertEquals(Map.of("zlib", "cached summary"), warm);
        assertTrue(untouched.lastRequest.args().isEmpty(), "a warm cache runs no process");

        FakeRunner runner = new FakeRunner(new ProcessOutput(0,
                "xz\t5.8.4\tcompression\txz summary\n", "", false));
        Map<String, String> mixed = new MacPortsService(PORT, runner, Runnable::run, store)
                .descriptions(Set.of("zlib", "xz")).join();

        assertEquals(Map.of("zlib", "cached summary", "xz", "xz summary"), mixed);
        assertEquals(List.of("search", "--name", "--line", "--regex", "^(xz)$"),
                runner.lastRequest.args(), "only cache misses are queried");
    }

    @Test
    void failingLicenseIsToleratedWithAnEmptyValue() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "info", new ProcessOutput(0, "https://example.org\nsummary\n", "", false),
                "license", new ProcessOutput(1, "", "Error: no license\n", false)));

        PortDetails details = service(runner).details("zlib").join();

        assertEquals("", details.info().license());
        assertEquals("summary", details.info().description());
    }

    @Test
    void selectGroupsUsesTheSummaryAndChildLocale() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "select", new ProcessOutput(0,
                        "python    python314  python314 none\n", "", false)));

        List<SelectGroup> groups = service(runner).selectGroups().join();

        assertEquals(List.of(new SelectGroup("python", "python314",
                List.of("python314", "none"))), groups);
        ProcessRequest request = runner.requests.get(runner.requests.size() - 1);
        assertEquals(MacPortsCommands.selectSummary(), request.args());
        assertEquals("C", request.environment().get("LC_ALL"));
    }

    @Test
    void selectGroupsFailureFailsTheFuture() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "select", new ProcessOutput(1, "", "Error: select unavailable\n", false)));

        CompletionException error = assertThrows(CompletionException.class,
                () -> service(runner).selectGroups().join());

        assertTrue(error.getCause().getMessage().contains("select unavailable"));
    }

    @Test
    void leavesUsesTheQuietEchoCommandAndDropsBlankLines() {
        FakeRunner runner = new FakeRunner(new ProcessOutput(0,
                "aom\n\n  zlib  \n", "", false));

        Set<String> leaves = service(runner).leaves().join();

        assertEquals(Set.of("aom", "zlib"), leaves);
        assertEquals(MacPortsCommands.leaves(), runner.lastRequest.args());
        assertEquals("C", runner.lastRequest.environment().get("LC_ALL"));
        assertEquals(Duration.ofSeconds(5), runner.lastRequest.timeout());
    }

    @Test
    void leavesFailureAndTimeoutFailTheFuture() {
        FakeRunner failed = new FakeRunner(
                new ProcessOutput(1, "", "Error: database is locked\n", false));
        CompletionException error = assertThrows(CompletionException.class,
                () -> service(failed).leaves().join());
        assertTrue(error.getCause().getMessage().contains("database is locked"));

        FakeRunner timedOut = new FakeRunner(new ProcessOutput(-1, "", "", true));
        CompletionException timeout = assertThrows(CompletionException.class,
                () -> service(timedOut).leaves().join());
        assertTrue(timeout.getCause().getMessage().contains("timed out"));
        assertTrue(timeout.getCause().getCause()
                instanceof java.util.concurrent.TimeoutException);
    }

    @Test
    void timedOutInfoFailsTheDetailsFuture() {
        RoutingRunner runner = new RoutingRunner(Map.of(
                "info", new ProcessOutput(-1, "", "", true)));

        CompletionException error = assertThrows(CompletionException.class,
                () -> service(runner).details("zlib").join());

        assertTrue(error.getCause().getMessage().contains("timed out"));
    }

    @Test
    void unavailableGatewayFailsDetailsHonestly() {
        UnavailablePortsGateway gateway = new UnavailablePortsGateway();

        CompletionException error = assertThrows(CompletionException.class,
                () -> gateway.details("zlib").join());

        assertEquals("MacPorts is not available on this host", error.getCause().getMessage());
    }

    @Test
    void unavailableGatewayFailsSelectGroupsHonestly() {
        UnavailablePortsGateway gateway = new UnavailablePortsGateway();

        CompletionException error = assertThrows(CompletionException.class,
                () -> gateway.selectGroups().join());

        assertEquals("MacPorts is not available on this host", error.getCause().getMessage());
    }

    @Test
    void cachedDetailsSpendCallsOnlyOnVariantsAndInstalledBuilds() {
        PortMetadataStore store = new FakeStore(new PortMetadata("zlib", "1.3.1", "0",
                List.of("archivers"), List.of("darwin"), "https://zlib.net", "Zlib",
                List.of("nobody"), "zlib is a compression library", "long text",
                List.of("universal"), List.of("gmake"), List.of("bzip2")), List.of("aom"));
        RoutingRunner runner = new RoutingRunner(Map.of(
                "variants", new ProcessOutput(0,
                        "[+]universal: Build for multiple architectures\n", "", false),
                "installed", new ProcessOutput(0, "  zlib @1.3.1_0 (active)\n", "", false)));
        MacPortsService service = new MacPortsService(PORT, runner, Runnable::run, store);

        PortDetails details = service.details("zlib").join();

        assertEquals("https://zlib.net", details.info().homepage());
        assertEquals("Zlib", details.info().license());
        assertEquals(List.of("gmake"), details.dependencies().build());
        assertEquals(List.of("bzip2"), details.dependencies().runtime());
        assertEquals(List.of("aom"), details.dependents());
        assertEquals(1, details.variants().size());
        assertTrue(details.variants().get(0).defaultVariant());
        assertEquals(1, details.installedVersions().size());

        for (ProcessRequest request : runner.requests) {
            assertFalse(request.args().contains("--homepage"), "info should come from the cache");
            assertFalse(request.args().contains("--license"));
            assertFalse(request.args().contains("--maintainers"));
            assertFalse(request.args().contains("--long_description"));
            assertFalse(request.args().contains("deps"));
            assertFalse(request.args().contains("dependents"));
        }
    }

    @Test
    void installedBuildsComeFromTheLastFullListWithoutAProcess() {
        PortMetadataStore store = new FakeStore(new PortMetadata("zlib", "1.3.1", "0",
                List.of("archivers"), List.of("darwin"), "https://zlib.net", "Zlib",
                List.of("nobody"), "zlib is a compression library", "long text",
                List.of("universal"), List.of(), List.of()), List.of());
        RoutingRunner runner = new RoutingRunner(Map.of(
                "installed", new ProcessOutput(0,
                        "  zlib @1.3.1_0 (active)\n  zlib @1.3.0_0\n", "", false),
                "variants", new ProcessOutput(0, "", "", false)));
        MacPortsService service = new MacPortsService(PORT, runner, Runnable::run, store);
        service.installed(false).join();
        int before = runner.requests.size();

        PortDetails details = service.details("zlib").join();

        assertEquals(2, details.installedVersions().size());
        assertTrue(details.installedVersions().get(0).active());
        assertFalse(runner.requests.subList(before, runner.requests.size()).stream()
                .anyMatch(request -> request.args().contains("installed")),
                "a loaded list answers without another process");
    }

    @Test
    void installSizeIsReadOnceAndDroppedByTheNextFullListRefresh() {
        PortMetadataStore store = new FakeStore(new PortMetadata("zlib", "1.3.1", "0",
                List.of("archivers"), List.of("darwin"), "https://zlib.net", "Zlib",
                List.of("nobody"), "zlib is a compression library", "long text",
                List.of("universal"), List.of(), List.of()), List.of());
        RoutingRunner runner = new RoutingRunner(Map.of(
                "installed", new ProcessOutput(0, "  zlib @1.3.1_0 (active)\n", "", false),
                "variants", new ProcessOutput(0, "", "", false),
                "contents", new ProcessOutput(0, "1024 /opt/local/bin/zlib\n", "", false)));
        MacPortsService service = new MacPortsService(PORT, runner, Runnable::run, store);
        service.installed(false).join();

        String first = service.preview("zlib").join().installSize();
        String second = service.preview("zlib").join().installSize();

        assertEquals(first, second);
        assertFalse(first.isBlank());
        assertEquals(1, contentsReads(runner), "a repeated preview reuses the cached size");

        service.installed(false).join();
        service.preview("zlib").join();

        assertEquals(2, contentsReads(runner), "a full list refresh drops the cached size");
    }

    private static long contentsReads(RoutingRunner runner) {
        return runner.requests.stream()
                .filter(request -> request.args().contains("contents"))
                .count();
    }

    @Test
    void warmedVariantsSkipTheCliAndAreParsedOnce() {
        PortMetadata metadata = new PortMetadata("zlib", "1.3.1", "0",
                List.of("archivers"), List.of("darwin"), "https://zlib.net", "Zlib",
                List.of("nobody"), "summary", "long", List.of("universal"),
                List.of(), List.of());
        PortMetadataStore store = new PortMetadataStore() {
            @Override
            public Optional<PortMetadata> find(String name) {
                return metadata.name().equals(name) ? Optional.of(metadata) : Optional.empty();
            }

            @Override
            public List<String> dependents(String dependency) {
                return List.of();
            }

            @Override
            public Optional<String> variantsText(String name) {
                return Optional.of("[+]universal: Build for multiple architectures");
            }
        };
        RoutingRunner runner = new RoutingRunner(Map.of(
                "installed", new ProcessOutput(0, "  zlib @1.3.1_0 (active)\n", "", false)));
        MacPortsService service = new MacPortsService(PORT, runner, Runnable::run, store);
        service.installed(false).join();

        PortDetails details = service.details("zlib").join();

        assertEquals(List.of(new PortVariant("universal",
                "Build for multiple architectures", true)), details.variants());
        assertFalse(runner.requests.stream()
                .anyMatch(request -> request.args().contains("variants")),
                "the warmed text answers without a process");
    }

    @Test
    void cachedPreviewKeepsItsVersionCategoriesAndPlatforms() {
        PortMetadataStore store = new FakeStore(new PortMetadata("zlib", "1.3.1", "0",
                List.of("archivers"), List.of("darwin"), "https://zlib.net", "Zlib",
                List.of("nobody"), "zlib is a compression library", "long text",
                List.of("universal"), List.of(), List.of()), List.of());
        RoutingRunner runner = new RoutingRunner(Map.of(
                "variants", new ProcessOutput(0, "", "", false),
                "installed", new ProcessOutput(0, "", "", false)));
        MacPortsService service = new MacPortsService(PORT, runner, Runnable::run, store);

        InstallPreview preview = service.preview("zlib").join();

        assertEquals("1.3.1", preview.version());
        assertEquals(List.of("archivers"), preview.categories());
        assertEquals(List.of("darwin"), preview.platforms());
        assertEquals("long text", preview.details().info().longDescription());
    }

    private record FakeStore(PortMetadata metadata, List<String> dependents)
            implements PortMetadataStore {

        @Override
        public Optional<PortMetadata> find(String name) {
            return metadata.name().equals(name) ? Optional.of(metadata) : Optional.empty();
        }

        @Override
        public List<String> dependents(String dependency) {
            return dependents;
        }
    }

    private static MacPortsService service(ProcessRunner runner) {
        return service(PORT, runner);
    }

    private static MacPortsService service(Path executable, ProcessRunner runner) {
        return new MacPortsService(executable, runner, Runnable::run);
    }

    /** Routes each invocation to an output based on its first non-flag argument. */
    private static final class RoutingRunner implements ProcessRunner {

        private final Map<String, ProcessOutput> outputs;
        private final List<ProcessRequest> requests = new ArrayList<>();

        private RoutingRunner(Map<String, ProcessOutput> outputs) {
            this.outputs = outputs;
        }

        @Override
        public ProcessOutput run(ProcessRequest request) {
            requests.add(request);
            return outputs.getOrDefault(actionOf(request),
                    new ProcessOutput(1, "", "Error: unexpected command\n", false));
        }

        @Override
        public RunningProcess startStreaming(ProcessRequest request) {
            throw new UnsupportedOperationException();
        }

        private static String actionOf(ProcessRequest request) {
            if (request.args().contains("--long_description")) {
                return "longDescription";
            }
            if (request.args().contains("--index")) {
                return "previewInfo";
            }
            if (request.args().contains("--license")) {
                return "license";
            }
            if (request.args().contains("--maintainers")) {
                return "maintainers";
            }
            for (String arg : request.args()) {
                if (!arg.startsWith("-")) {
                    return arg;
                }
            }
            return "";
        }
    }

    private static final class FakeRunner implements ProcessRunner {

        private final ProcessOutput output;
        private ProcessRequest lastRequest = ProcessRequest.capture(
                "port", List.of(), java.time.Duration.ZERO, 0, 0);
        private ProcessRequest lastStreaming;

        private FakeRunner(ProcessOutput output) {
            this.output = output;
        }

        @Override
        public ProcessOutput run(ProcessRequest request) {
            lastRequest = request;
            return output;
        }

        @Override
        public RunningProcess startStreaming(ProcessRequest request) {
            lastStreaming = request;
            return new RunningProcess() {
                private final CompletableFuture<RunResult> completion =
                        CompletableFuture.completedFuture(new RunResult(0, false, false));

                @Override
                public CompletableFuture<RunResult> completion() {
                    return completion;
                }

                @Override
                public void cancel() {
                    // finished
                }
            };
        }
    }
}
