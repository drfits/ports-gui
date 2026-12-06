package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure mapping of the #91 snapshot onto the six Guard Environment rows (#126). */
class EnvironmentRowsTest {

    private static final Instant NOW = Instant.parse("2026-11-26T12:00:00Z");

    @Test
    void mapsEveryPresentValueInDisplayOrderWithMonoFlags() {
        List<EnvironmentRows.Row> rows = EnvironmentRows.of(fullSnapshot(), Messages.english(), NOW);

        assertEquals(EnvironmentRows.ROW_COUNT, rows.size());
        assertEquals(List.of(
                EnvironmentRows.LABEL_MAC_OS,
                EnvironmentRows.LABEL_MAC_PORTS,
                EnvironmentRows.LABEL_XCODE,
                EnvironmentRows.LABEL_PORT_INDEX,
                EnvironmentRows.LABEL_TCL,
                EnvironmentRows.LABEL_SHELL),
                rows.stream().map(EnvironmentRows.Row::labelKey).toList());
        assertEquals(List.of(
                "macOS 15.2 · arm64",
                "2.12.7 · /opt/local",
                "16.2 · /Library/Developer/CommandLineTools",
                "2 d ago · rsync tarball",
                "8.6.17",
                "/bin/zsh · zsh"),
                rows.stream().map(EnvironmentRows.Row::value).toList());
        assertEquals(List.of(false, true, true, false, true, true),
                rows.stream().map(EnvironmentRows.Row::mono).toList());
    }

    @Test
    void emptySnapshotUsesTheNotDetectedStateOnEveryRow() {
        List<EnvironmentRows.Row> rows = EnvironmentRows.of(emptySnapshot(), Messages.english(), NOW);

        assertEquals(List.of("not detected", "not detected", "not detected",
                        "not detected", "not detected", "not detected"),
                rows.stream().map(EnvironmentRows.Row::value).toList());
    }

    @Test
    void singleMissingFieldsUseTheLocalizedUnknownState() {
        EnvironmentProbe.Snapshot partial = new EnvironmentProbe.Snapshot(
                new EnvironmentProbe.MacOs(Optional.empty(), Optional.of("15.2"), Optional.empty()),
                new EnvironmentProbe.MacPorts(Optional.of("2.12.7"), Optional.empty()),
                new EnvironmentProbe.Xcode(Optional.empty(), Optional.empty()),
                new EnvironmentProbe.PortIndex(Optional.of(NOW.minus(Duration.ofDays(2))),
                        Optional.empty(), PortIndexStamp.Source.UNKNOWN),
                new EnvironmentProbe.Tcl(Optional.of("8.6.17")),
                new EnvironmentProbe.Shell(Optional.of("/bin/zsh"), Optional.empty()));

        List<EnvironmentRows.Row> rows = EnvironmentRows.of(partial, Messages.english(), NOW);

        assertEquals("15.2 · unknown", rows.get(0).value());
        assertEquals("2.12.7 · unknown", rows.get(1).value());
        assertEquals("not detected", rows.get(2).value());
        assertEquals("2 d ago · unknown", rows.get(3).value());
        assertEquals("/bin/zsh · unknown", rows.get(5).value());
    }

    @Test
    void portIndexStaleMarkerFollowsTheThreeDayRule() {
        EnvironmentProbe.Snapshot twoDays = indexSnapshot(NOW.minus(Duration.ofDays(2)));
        EnvironmentProbe.Snapshot fourDays = indexSnapshot(NOW.minus(Duration.ofDays(4)));

        assertEquals("2 d ago · rsync tarball",
                EnvironmentRows.of(twoDays, Messages.english(), NOW).get(3).value());
        assertEquals("4 d ago (stale) · rsync tarball",
                EnvironmentRows.of(fourDays, Messages.english(), NOW).get(3).value());
    }

    @Test
    void localizedFallbacksFollowTheMessagesLocale() {
        List<EnvironmentRows.Row> rows = EnvironmentRows.of(emptySnapshot(),
                new Messages(Locale.GERMAN), NOW);

        assertTrue(rows.stream().allMatch(row -> "nicht erkannt".equals(row.value())));
    }

    private static EnvironmentProbe.Snapshot indexSnapshot(Instant modified) {
        return new EnvironmentProbe.Snapshot(
                new EnvironmentProbe.MacOs(Optional.of("macOS"), Optional.of("15.2"),
                        Optional.of("arm64")),
                new EnvironmentProbe.MacPorts(Optional.of("2.12.7"), Optional.of("/opt/local")),
                new EnvironmentProbe.Xcode(Optional.of("16.2"),
                        Optional.of("/Library/Developer/CommandLineTools")),
                new EnvironmentProbe.PortIndex(Optional.of(modified), Optional.empty(),
                        PortIndexStamp.Source.RSYNC_TARBALL),
                new EnvironmentProbe.Tcl(Optional.of("8.6.17")),
                new EnvironmentProbe.Shell(Optional.of("/bin/zsh"),
                        Optional.of(ShellPathAnalyzer.Shell.ZSH)));
    }

    private static EnvironmentProbe.Snapshot fullSnapshot() {
        return indexSnapshot(NOW.minus(Duration.ofDays(2)));
    }

    private static EnvironmentProbe.Snapshot emptySnapshot() {
        return new EnvironmentProbe.Snapshot(EnvironmentProbe.MacOs.empty(),
                EnvironmentProbe.MacPorts.empty(), EnvironmentProbe.Xcode.empty(),
                EnvironmentProbe.PortIndex.empty(), EnvironmentProbe.Tcl.empty(),
                EnvironmentProbe.Shell.empty());
    }
}
