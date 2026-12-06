package com.drfits.ports.portsgui.ui.tray;

import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.Messages;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Precedence and text of the menu-bar snapshot. No toolkit, no AWT. */
class TrayModelTest {

    private static final MacPortsStatus AVAILABLE =
            new MacPortsStatus.Available("2.9.2", Path.of("/opt/local/bin/port"));

    @Test
    void prefetchingOutranksLoadingAndTheUpdateCount() {
        TrayModel model = TrayModel.of(true, true, AVAILABLE, false, 7);

        assertEquals("Ports GUI", model.title());
        assertEquals("Downloading…", model.text());
        assertEquals("Downloading…", model.summary().statusLine());
        assertEquals(TrayStatus.DOWNLOADING, model.status());
    }

    @Test
    void loadingMeansChecking() {
        TrayModel model = TrayModel.of(false, true, AVAILABLE, false, 7);

        assertEquals("Checking…", model.text());
        assertEquals("Checking…", model.summary().statusLine());
        assertEquals(TrayStatus.CHECKING, model.status());
    }

    @Test
    void probingMacPortsMeansChecking() {
        TrayModel model = TrayModel.of(false, false, new MacPortsStatus.Checking(), false, 0);

        assertEquals("Checking…", model.text());
        assertEquals(TrayStatus.CHECKING, model.status());
    }

    @Test
    void missingMacPortsIsUnavailable() {
        TrayModel model = TrayModel.of(false, false, new MacPortsStatus.NotFound(), false, 0);

        assertEquals("MacPorts unavailable", model.text());
        assertEquals("MacPorts unavailable", model.summary().statusLine());
        assertEquals(TrayStatus.UNAVAILABLE, model.status());
    }

    @Test
    void failedMacPortsIsUnavailableWithoutTheDiagnostic() {
        TrayModel model = TrayModel.of(false, false,
                new MacPortsStatus.Failed("permission denied"), false, 3);

        assertEquals("MacPorts unavailable", model.text());
        assertFalse(model.text().contains("permission"));
        assertEquals(TrayStatus.UNAVAILABLE, model.status());
    }

    @Test
    void failedUpdateCheckIsUnknownAndOutranksAStaleCount() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, true, 7);

        assertEquals("Update check failed", model.text());
        assertEquals("Update check failed", model.summary().statusLine());
        assertEquals(TrayStatus.UNKNOWN, model.status());
    }

    @Test
    void unavailableMacPortsOutranksAFailedUpdateCheck() {
        TrayModel model = TrayModel.of(false, false, new MacPortsStatus.NotFound(), true, 7);

        assertEquals("MacPorts unavailable", model.text());
        assertEquals(TrayStatus.UNAVAILABLE, model.status());
    }

    @Test
    void refreshingOutranksAFailedUpdateCheck() {
        TrayModel model = TrayModel.of(false, true, AVAILABLE, true, 7);

        assertEquals("Checking…", model.text());
        assertEquals(TrayStatus.CHECKING, model.status());
    }

    @Test
    void oneUpdateKeepsTheAgreedPluralisedText() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, false, 1);

        assertEquals("Updates available: 1", model.text());
        assertEquals(TrayStatus.UPDATES_AVAILABLE, model.status());
    }

    @Test
    void noUpdatesMeansUpToDate() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, false, 0);

        assertEquals("Up to date", model.text());
        assertEquals(TrayStatus.UP_TO_DATE, model.status());
    }

    @Test
    void tooltipJoinsTitleAndText() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, false, 0);

        assertEquals("Ports GUI – Up to date", model.tooltip());
    }

    @Test
    void blankTextFallsBackToTheTitleAlone() {
        TrayModel model = new TrayModel("Ports GUI", "", TrayStatus.UNAVAILABLE);

        assertEquals("Ports GUI", model.tooltip());
    }

    @Test
    void nullStatusIsUnavailableEvenWithPendingUpdates() {
        TrayModel model = TrayModel.of(false, false, null, false, 5);

        assertEquals("MacPorts unavailable", model.text());
        assertEquals(TrayStatus.UNAVAILABLE, model.status());
    }

    @Test
    void nullStatusStillShowsAnActiveDownload() {
        TrayModel model = TrayModel.of(true, false, null, false, 0);

        assertEquals(TrayStatus.DOWNLOADING, model.status());
    }

    @Test
    void nullFieldsAreDefaultedInsteadOfThrowing() {
        TrayModel model = new TrayModel(null, null, null);

        assertEquals("Ports GUI", model.title());
        assertEquals("", model.text());
        assertEquals(TrayStatus.UNAVAILABLE, model.status());
        assertTrue(model.tooltip().startsWith("Ports GUI"));
    }

    @Test
    void hiddenOperationShowsTheIndicatorAndTheShowLogEntry() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, false, 0,
                true, "Upgrade zlib", Messages.english());

        assertEquals("⚙ Upgrade zlib…", model.text());
        assertEquals("⚙ Upgrade zlib…", model.summary().statusLine());
        assertTrue(model.summary().statusVisible());
        assertTrue(model.showLog());
        assertEquals("Show Log", model.labels().showLog());
    }

    @Test
    void finishedOperationClearsTheShowLogEntry() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, false, 0,
                false, "Upgrade zlib", Messages.english());

        assertEquals("Up to date", model.text());
        assertFalse(model.showLog());
    }

    @Test
    void legacyConstructorsKeepShowLogOff() {
        assertFalse(new TrayModel("Ports GUI", "Up to date", TrayStatus.UP_TO_DATE).showLog());
        assertFalse(TrayModel.of(false, false, AVAILABLE, false, 0).showLog());
        assertEquals("Show Log", TrayModel.Labels.english().showLog());
    }

    @Test
    void summaryShowsLiveCountsAndEnablesUpdateAll() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, false, 3,
                120, 0, true, false, "", Messages.english());

        assertEquals("Ports installed: 120 • Updates available: 3", model.summary().statusLine());
        assertTrue(model.summary().statusVisible());
        assertTrue(model.summary().updateAllEnabled());
        assertEquals("Update All (3)", model.summary().updateAllLine());
        assertFalse(model.summary().conflictVisible());
    }

    @Test
    void zeroUpdatesDisableUpdateAll() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, false, 0,
                12, 0, true, false, "", Messages.english());

        assertEquals("Update All (0)", model.summary().updateAllLine());
        assertFalse(model.summary().updateAllEnabled());
        assertTrue(model.summary().statusVisible());
        assertFalse(TrayModel.of(true, false, AVAILABLE, false, 3, 120, 0, true, false, "", Messages.english()).summary().updateAllEnabled());
        assertFalse(TrayModel.of(false, false, new MacPortsStatus.NotFound(), false, 3, 120, 0, true, false, "", Messages.english()).summary().updateAllEnabled());
    }

    @Test
    void upToDateStatusNamesTheInstalledCount() {
        assertEquals("Ports installed: 23 • All ports up to date", TrayModel.of(false, false, AVAILABLE, false, 0, 23, 0, true, false, "", Messages.english()).summary().statusLine());
        assertEquals("Ports installed: 1 • Updates available: 1", TrayModel.of(false, false, AVAILABLE, false, 1, 1, 0, true, false, "", Messages.english()).summary().statusLine());
    }

    @Test
    void failedUpdateCheckKeepsCheckAsTheRetryAndDisablesUpdateAll() {
        TrayModel.Summary failed = TrayModel.of(false, false, AVAILABLE, true, 3, 23, 2, true, false, "", Messages.english()).summary();

        assertEquals("Update check failed", failed.statusLine());
        assertTrue(failed.actionsEnabled());
        assertFalse(failed.updateAllEnabled());
        assertTrue(failed.conflictVisible());
        assertFalse(TrayModel.of(false, false, new MacPortsStatus.NotFound(), false, 0, 5, 2, true, false, "", Messages.english()).summary().conflictVisible());
    }

    @Test
    void countsStayHiddenBeforeTheFirstRefresh() {
        TrayModel model = TrayModel.of(false, false, AVAILABLE, false, 0,
                0, 0, false, false, "", Messages.english());

        assertFalse(model.summary().statusVisible());
        assertEquals("", model.summary().statusLine());
        assertFalse(model.summary().actionsEnabled());
    }

    @Test
    void actionsFollowAvailabilityIdleAndTheFirstRefresh() {
        assertTrue(TrayModel.of(false, false, AVAILABLE, false, 0, 23, 0, true, false, "", Messages.english()).summary().actionsEnabled());
        assertFalse(TrayModel.of(false, false, new MacPortsStatus.NotFound(), false, 0, 0, 0, true, false, "", Messages.english()).summary().actionsEnabled());
        assertFalse(TrayModel.of(false, true, AVAILABLE, false, 0, 23, 0, true, false, "", Messages.english()).summary().actionsEnabled());
        assertFalse(TrayModel.of(true, false, AVAILABLE, false, 0, 23, 0, true, false, "", Messages.english()).summary().actionsEnabled());
        assertFalse(TrayModel.of(false, false, AVAILABLE, false, 0, 23, 0, true, true, "Upgrade zlib", Messages.english()).summary().actionsEnabled());
    }

    @Test
    void missingSummaryDefaultsToHidden() {
        TrayModel model = new TrayModel("Ports GUI", "Up to date", TrayStatus.UP_TO_DATE);

        assertFalse(model.summary().statusVisible());
        assertFalse(model.summary().actionsEnabled());
        assertFalse(model.summary().updateAllEnabled());
        assertFalse(model.summary().conflictVisible());
    }
}
