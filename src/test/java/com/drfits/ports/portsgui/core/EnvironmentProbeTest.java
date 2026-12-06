package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnvironmentProbeTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Duration TIMEOUT = Duration.ofMillis(50);
    private static final EnvironmentProbe.CommandResult MISSING =
            new EnvironmentProbe.CommandResult(-1, "", false);

    @TempDir
    Path temp;

    private final Map<String, EnvironmentProbe.CommandResult> results = new HashMap<>();
    private final List<String> invoked = new ArrayList<>();
    private final List<Duration> timeouts = new ArrayList<>();

    @Test
    void capturesEveryValueOnAHealthyMac() throws IOException {
        Path port = temp.resolve("bin/port");
        stub("/usr/bin/sw_vers", "ProductName:\tmacOS\nProductVersion:\t15.2\nBuildVersion:\t24C101\n");
        stub("/usr/bin/uname", "arm64\n", "-m");
        stub("/usr/bin/xcode-select", "/Library/Developer/CommandLineTools\n", "-p");
        stub("/usr/sbin/pkgutil", "package-id: com.apple.pkg.CLTools_Executables\n"
                + "version: 16.2.0.16.2.8.5.11\nvolume: /\n",
                "--pkg-info=com.apple.pkg.CLTools_Executables");
        writeTclConfig("TCL_VERSION='8.6'\nTCL_PATCH_LEVEL='.17'\n");

        EnvironmentProbe.Snapshot snapshot = probe(
                new MacPortsStatus.Available("2.12.7", port),
                Optional.of(new PortIndexStamp(NOW.minus(Duration.ofDays(4)),
                        PortIndexStamp.Source.RSYNC_TARBALL)),
                Map.of("SHELL", "/bin/zsh")).capture();

        assertEquals(Optional.of("macOS"), snapshot.macOs().name());
        assertEquals(Optional.of("15.2"), snapshot.macOs().version());
        assertEquals(Optional.of("arm64"), snapshot.macOs().architecture());
        assertEquals(Optional.of("2.12.7"), snapshot.macPorts().version());
        assertEquals(Optional.of(temp.toString()), snapshot.macPorts().prefix());
        assertEquals(Optional.of("16.2"), snapshot.xcode().version());
        assertEquals(Optional.of("/Library/Developer/CommandLineTools"), snapshot.xcode().path());
        assertEquals(Optional.of(NOW.minus(Duration.ofDays(4))), snapshot.portIndex().modified());
        assertEquals(Optional.of(Duration.ofDays(4)), snapshot.portIndex().age());
        assertEquals(PortIndexStamp.Source.RSYNC_TARBALL, snapshot.portIndex().source());
        assertEquals(Optional.of("8.6.17"), snapshot.tcl().version());
        assertEquals(Optional.of("/bin/zsh"), snapshot.shell().path());
        assertEquals(Optional.of(ShellPathAnalyzer.Shell.ZSH), snapshot.shell().type());

        assertEquals(List.of(
                "/usr/bin/sw_vers ",
                "/usr/bin/uname -m",
                "/usr/bin/xcode-select -p",
                "/usr/sbin/pkgutil --pkg-info=com.apple.pkg.CLTools_Executables"), invoked);
        assertEquals(List.of(TIMEOUT, TIMEOUT, TIMEOUT, TIMEOUT), timeouts);
    }

    @Test
    void missingEverythingStaysExplicitlyUnknown() {
        EnvironmentProbe.Snapshot snapshot = probe(new MacPortsStatus.NotFound(),
                Optional.empty(), Map.of()).capture();

        assertTrue(snapshot.macOs().name().isEmpty());
        assertTrue(snapshot.macOs().version().isEmpty());
        assertTrue(snapshot.macOs().architecture().isEmpty());
        assertTrue(snapshot.macPorts().version().isEmpty());
        assertTrue(snapshot.macPorts().prefix().isEmpty());
        assertTrue(snapshot.xcode().version().isEmpty());
        assertTrue(snapshot.xcode().path().isEmpty());
        assertTrue(snapshot.portIndex().modified().isEmpty());
        assertTrue(snapshot.portIndex().age().isEmpty());
        assertEquals(PortIndexStamp.Source.UNKNOWN, snapshot.portIndex().source());
        assertTrue(snapshot.tcl().version().isEmpty());
        assertTrue(snapshot.shell().path().isEmpty());
        assertTrue(snapshot.shell().type().isEmpty());
    }

    @Test
    void timedOutCommandOnlyBlanksItsOwnSection() {
        results.put("/usr/bin/sw_vers ",
                new EnvironmentProbe.CommandResult(-1, "ProductName: macOS", true));
        stub("/usr/sbin/pkgutil", "version: 16.2.0.16.2.8.5.11\n",
                "--pkg-info=com.apple.pkg.CLTools_Executables");

        EnvironmentProbe.Snapshot snapshot = probe(new MacPortsStatus.NotFound(),
                Optional.empty(), Map.of()).capture();

        assertTrue(snapshot.macOs().name().isEmpty());
        assertTrue(snapshot.macOs().version().isEmpty());
        assertEquals(Optional.of("16.2"), snapshot.xcode().version());
        assertEquals(List.of(TIMEOUT, TIMEOUT, TIMEOUT, TIMEOUT), timeouts);
    }

    @Test
    void lenientSwVersParsingAndFailedXcodeSelect() {
        stub("/usr/bin/sw_vers", "warning: not a field\nProductName:\tmacOS\n"
                + "ProductVersion:\t15.2\n");
        results.put("/usr/bin/xcode-select -p",
                new EnvironmentProbe.CommandResult(1, "/Applications/Xcode.app/Contents/Developer\n",
                        false));
        stub("/usr/sbin/pkgutil", "version: 26.6.0.0.1781586589\n",
                "--pkg-info=com.apple.pkg.CLTools_Executables");

        EnvironmentProbe.Snapshot snapshot = probe(new MacPortsStatus.NotFound(),
                Optional.empty(), Map.of()).capture();

        assertEquals(Optional.of("macOS"), snapshot.macOs().name());
        assertEquals(Optional.of("15.2"), snapshot.macOs().version());
        assertTrue(snapshot.xcode().path().isEmpty());
        assertEquals(Optional.of("26.6"), snapshot.xcode().version());
    }

    @Test
    void tclVersionHandlesConfigShapes() {
        assertEquals(Optional.of("8.6.17"), EnvironmentProbe.tclVersion(List.of(
                "TCL_VERSION='8.6'", "TCL_PATCH_LEVEL='.17'")));
        assertEquals(Optional.of("8.6.17"), EnvironmentProbe.tclVersion(List.of(
                "TCL_MAJOR_VERSION='8'", "TCL_MINOR_VERSION='6'", "TCL_PATCH_LEVEL='.17'")));
        assertEquals(Optional.of("8.6.17"), EnvironmentProbe.tclVersion(List.of(
                "TCL_VERSION='8.6'", "TCL_PATCH_LEVEL='8.6.17'")));
        assertEquals(Optional.of("8.6"), EnvironmentProbe.tclVersion(List.of(
                "TCL_VERSION='8.6'")));
        assertTrue(EnvironmentProbe.tclVersion(List.of("# comment", "garbage")).isEmpty());
        assertTrue(EnvironmentProbe.tclVersion(List.of()).isEmpty());
    }

    @Test
    void xcodeVersionUsesTheReleasePrefix() {
        assertEquals(Optional.of("16.2"), EnvironmentProbe.xcodeVersion(
                "package-id: clt\nversion: 16.2.0.16.2.8.5.11\nvolume: /\n"));
        assertEquals(Optional.of("16.2.1"), EnvironmentProbe.xcodeVersion("version: 16.2.1"));
        assertTrue(EnvironmentProbe.xcodeVersion("package-id: clt").isEmpty());
        assertTrue(EnvironmentProbe.xcodeVersion(null).isEmpty());
    }

    @Test
    void futurePortIndexStampClampsAgeToZero() {
        EnvironmentProbe.Snapshot snapshot = probe(new MacPortsStatus.NotFound(),
                Optional.of(new PortIndexStamp(NOW.plus(Duration.ofHours(1)),
                        PortIndexStamp.Source.SOURCES_TREE)),
                Map.of()).capture();

        assertEquals(Optional.of(Duration.ZERO), snapshot.portIndex().age());
        assertEquals(PortIndexStamp.Source.SOURCES_TREE, snapshot.portIndex().source());
    }

    @Test
    void shellPathKeepsUnrecognisedFlavoursAndBlankShellIsUnknown() {
        EnvironmentProbe.Snapshot bash = probe(new MacPortsStatus.NotFound(), Optional.empty(),
                Map.of("SHELL", "/bin/bash")).capture();
        assertEquals(Optional.of("/bin/bash"), bash.shell().path());
        assertEquals(Optional.of(ShellPathAnalyzer.Shell.BASH), bash.shell().type());

        EnvironmentProbe.Snapshot dash = probe(new MacPortsStatus.NotFound(), Optional.empty(),
                Map.of("SHELL", " /bin/dash ")).capture();
        assertEquals(Optional.of("/bin/dash"), dash.shell().path());
        assertTrue(dash.shell().type().isEmpty());

        EnvironmentProbe.Snapshot none = probe(new MacPortsStatus.NotFound(), Optional.empty(),
                Map.of()).capture();
        assertTrue(none.shell().path().isEmpty());
    }

    @Test
    void throwingSourcesDegradeWithoutEscaping() {
        stub("/usr/bin/sw_vers", "ProductName: macOS\nProductVersion: 15.2\n");
        EnvironmentProbe probe = new EnvironmentProbe(
                (executable, args, timeout) -> results.getOrDefault(
                        executable + " " + String.join(" ", args), MISSING),
                timeout -> {
                    throw new IllegalStateException("gateway down");
                },
                timeout -> {
                    throw new IllegalStateException("index down");
                },
                Map.of(), CLOCK, TIMEOUT);

        EnvironmentProbe.Snapshot snapshot = probe.capture();

        assertEquals(Optional.of("macOS"), snapshot.macOs().name());
        assertTrue(snapshot.macPorts().version().isEmpty());
        assertTrue(snapshot.portIndex().modified().isEmpty());
    }

    private EnvironmentProbe probe(MacPortsStatus status, Optional<PortIndexStamp> stamp,
                                   Map<String, String> env) {
        return new EnvironmentProbe(
                (executable, args, timeout) -> {
                    invoked.add(executable + " " + String.join(" ", args));
                    timeouts.add(timeout);
                    return results.getOrDefault(executable + " " + String.join(" ", args), MISSING);
                },
                timeout -> status,
                timeout -> stamp,
                env, CLOCK, TIMEOUT);
    }

    private void stub(String executable, String stdout, String... args) {
        results.put(executable + " " + String.join(" ", List.of(args)),
                new EnvironmentProbe.CommandResult(0, stdout, false));
    }

    private void writeTclConfig(String text) throws IOException {
        Path config = temp.resolve("libexec/macports/lib/tclConfig.sh");
        Files.createDirectories(config.getParent());
        Files.writeString(config, text);
    }
}
