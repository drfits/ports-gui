package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.BuildLine;
import com.drfits.ports.portsgui.core.MessageRef;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.ui.operation.OperationTitles;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Subtitle wording matrix; no JavaFX toolkit needed. */
class PortsSubtitleTest {

    @Test
    void filteredShowsVisibleOfTotal() {
        assertEquals("Showing 2 of 3 entries", PortsController.subtitle(2, 3, true));
        assertEquals("Showing 1 of 3 entries", PortsController.subtitle(1, 3, true));
        assertEquals("Showing 0 of 3 entries", PortsController.subtitle(0, 3, true));
    }

    @Test
    void filteredUsesSingularForOneTotal() {
        assertEquals("Showing 1 of 1 entry", PortsController.subtitle(1, 1, true));
    }

    @Test
    void unfilteredShowsTotalOnly() {
        assertEquals("3 entries", PortsController.subtitle(3, 3, false));
        assertEquals("1 entry", PortsController.subtitle(1, 1, false));
    }

    @Test
    void zeroTotalStaysHonest() {
        assertEquals("0 entries", PortsController.subtitle(0, 0, true));
        assertEquals("0 entries", PortsController.subtitle(0, 0, false));
    }

    @Test
    void headerSummaryPluralisesEachSegmentIndependently() {
        assertEquals("1 port · 1 My App · 1 total in /opt/local",
                PortsController.headerSummary(1, 1, 1, "/opt/local", false));
        assertEquals("2 ports · 2 My Apps · 3 total in /opt/local",
                PortsController.headerSummary(2, 2, 3, "/opt/local", false));
        assertEquals("2 ports · 1 My App · 3 total in /opt/local",
                PortsController.headerSummary(2, 1, 3, "/opt/local", true));
    }

    @Test
    void headerSummaryKeepsZeroHonest() {
        assertEquals("0 ports · 0 My Apps · 0 total in /opt/local",
                PortsController.headerSummary(0, 0, 0, "/opt/local", false));
    }

    @Test
    void unknownAppsGetTheirOwnLocalizedSegment() {
        assertEquals("2 ports · My Apps unknown · 3 total in /opt/local",
                PortsController.headerSummary(2, -1, 3, "/opt/local", false));
    }

    @Test
    void missingPrefixFallsBackToEntriesWording() {
        assertEquals("Showing 2 of 3 entries",
                PortsController.headerSummary(2, 2, 3, null, true));
        assertEquals("0 entries",
                PortsController.headerSummary(0, 0, 0, "", false));
    }

    @Test
    void headerSummaryFollowsTheLocale() {
        Messages german = new Messages(Locale.GERMAN);
        assertEquals("2 Ports · 2 Meine Apps · 3 insgesamt in /opt/local",
                PortsController.headerSummary(2, 2, 3, "/opt/local", false, german));
    }

    @Test
    void perBuildUninstallWordingNamesTheBuildAndWhatIsKept() {
        Messages english = Messages.english();
        assertEquals("Uninstall aom", english.t("dialog.operation.uninstall.title", "aom"));
        assertEquals("aom @3.15.1_0",
                BuildLine.of("aom", "3.15.1_0"));
        assertEquals("Other builds stay installed.",
                english.t("dialog.operation.otherBuilds"));
    }

    @Test
    void toolbarRequestTargetsTheSelectedVariantBuildOnly() {
        PortRow row = new PortRow(new PortEntry("ffmpeg", "9.0.2_3+gpl2+nonfree+vmaf", false),
                null);
        PortsController.UninstallRequest request = PortsController.uninstallRequest(row);
        assertEquals(List.of("uninstall", "ffmpeg", "@9.0.2_3+gpl2+nonfree+vmaf"),
                request.argv());
        assertFalse(request.argv().contains("--follow-dependencies"));
        assertEquals("ffmpeg @9.0.2_3",
                BuildLine.of(request.name(), request.version()));
    }

    @Test
    void singleBuildRequestKeepsTheFullSpecifierAndPerBuildHeader() {
        PortRow row = new PortRow(new PortEntry("zlib", "1.3.1_0", true), null);
        PortsController.UninstallRequest request = PortsController.uninstallRequest(row);
        assertEquals(List.of("uninstall", "zlib", "@1.3.1_0"), request.argv());
        assertEquals("zlib @1.3.1_0",
                BuildLine.of(request.name(), request.version()));
    }

    @Test
    void noSelectionHasNoRequest() {
        assertNull(PortsController.uninstallRequest((PortRow) null));
    }

    @Test
    void everyOperationMapsToItsConciseActionName() {
        Map<String, String> expected = Map.ofEntries(
                Map.entry("operation.uninstallVersion", "Uninstall Port"),
                Map.entry("operation.upgrade", "Upgrade Port"),
                Map.entry("operation.clean", "Clean Disk Space"),
                Map.entry("operation.activate", "Activate Port"),
                Map.entry("operation.updateAll", "Update Ports"),
                Map.entry("operation.prefetch", "Download Updates"),
                Map.entry("operation.applyVariants", "Apply Variants"),
                Map.entry("operation.migrate", "Migrate Ports"),
                Map.entry("operation.installNew", "Install"),
                Map.entry("operation.select", "Select Version"));

        for (Map.Entry<String, String> entry : expected.entrySet()) {
            String title = OperationTitles.action(MessageRef.of(entry.getKey()))
                    .format(Messages.english());
            assertEquals(entry.getValue(), title, entry.getKey());
        }
    }

    @Test
    void unknownOrEmptyTargetFallsBackToTheTargetText() {
        MessageRef unknown = MessageRef.of("operation.unknown", "aom");
        assertEquals(unknown, OperationTitles.action(unknown));
        assertEquals("", OperationTitles.action(MessageRef.empty())
                .format(Messages.english()));
        assertEquals(MessageRef.empty(), OperationTitles.action(null));
    }
}
