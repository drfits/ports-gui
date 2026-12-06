package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.AppState;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class DiskUsageFooterTest {

    private static final String FOOTER =
            "MacPorts: 2.12.7•Apps: 2 (3 total)•Disk used: 4.5 GB";

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private FakeDiskUsagePort diskUsage;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-disk");
        gateway = FakePortsGateway.standard();
        diskUsage = FakeDiskUsagePort.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway, diskUsage);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void footerConcatenatesVersionRequestedCountAndDiskUsed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> footerText().equals(FOOTER));

        assertEquals(FOOTER, footerText());
        assertEquals("Disk used: 4.5 GB", ((Label) node("#diskLabel")).getText());
    }

    @Test
    void cleanShowsReclaimableSizeAndBreaksDownTheTooltip(FxRobot robot) throws Exception {
        Button clean = waitForEnabledClean();

        assertEquals("Reclaim Space…", clean.getText());
        String tooltip = clean.getTooltip().getText();
        assertTrue(tooltip.startsWith("Free disk space (3.40 GB)"), tooltip);
        assertTrue(tooltip.contains("Inactive builds: 1.20 GB"), tooltip);
        assertTrue(tooltip.contains("Cached distfiles: 2.20 GB"), tooltip);
        assertFalse(tooltip.contains("lower bound"));
    }

    @Test
    void cleanIsDisabledWhenNothingIsReclaimable(FxRobot robot) throws Exception {
        reopen(robot, FakeDiskUsagePort.empty(),
                "MacPorts: 2.12.7•Apps: 2 (3 total)•Disk used: 0 B");

        Button clean = (Button) node("#cleanButton");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, clean::isDisabled);
        assertEquals("Reclaim Space…", clean.getText());
    }

    @Test
    void cleanIsDisabledWhenDiskUsageIsUnavailable(FxRobot robot) throws Exception {
        reopen(robot, FakeDiskUsagePort.unavailable(),
                "MacPorts: 2.12.7•Apps: 2 (3 total)•Disk used: –");

        Button clean = (Button) node("#cleanButton");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, clean::isDisabled);
        assertEquals("Reclaim Space…", clean.getText());
        assertEquals("Disk usage is unavailable", clean.getTooltip().getText());
    }

    @Test
    void confirmationNamesBothSizesDefaultsToCancelAndRunsReclaimOnOk(FxRobot robot)
            throws Exception {
        Button clean = waitForEnabledClean();
        int scansBefore = diskUsage.scanCount();

        openConfirmation(robot, clean);
        Node modal = waitForModal(robot);
        Button cancel = (Button) modal.lookup("#cleanCancel");
        Button reclaim = (Button) modal.lookup("#cleanReclaim");
        assertEquals("Cancel", cancel.getText());
        assertEquals("Reclaim 3.40 GB", reclaim.getText());
        assertNotNull(reclaim);
        assertTrue(cancel.isDefaultButton(), "Cancel must be the default action");
        assertFalse(reclaim.isDefaultButton(), "Reclaim must not be the default action");
        assertTrue(reclaim.getStyleClass().contains("accent"));
        String subtitle = ((Label) modal.lookup("#cleanModalSubtitle")).getText();
        assertTrue(subtitle.startsWith("Remove inactive builds"), subtitle);
        Label total = (Label) modal.lookup("#cleanSummaryTotal");
        assertNotNull(total);
        assertEquals("3.40 GB", total.getText());
        assertEquals("1.20 GB", ((Label) modal.lookup("#cleanBuildsSize")).getText());
        assertEquals("2.20 GB", ((Label) modal.lookup("#cleanDistfilesSize")).getText());
        assertTrue(((Label) modal.lookup("#cleanPrivileges")).getText()
                .contains("Administrator rights are required"));

        robot.interact(cancel::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> modalNode(robot) == null);
        assertTrue(gateway.privilegedCommands.isEmpty(), "Cancel must not run a command");
        assertEquals(scansBefore, diskUsage.scanCount(), "Cancel must not rescan");

        openConfirmation(robot, clean);
        Node second = waitForModal(robot);
        robot.interact(((Button) second.lookup("#cleanReclaim"))::fire);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> hasReclaimCommand(gateway));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> diskUsage.scanCount() > scansBefore);
        assertTrue(hasReclaimCommand(gateway));
    }

    @Test
    void failedScanKeepsRowsAndShowsUnknownDiskAndDisabledClean(FxRobot robot) throws Exception {
        FakeDiskUsagePort failing = FakeDiskUsagePort.failing();
        reopen(robot, failing, "MacPorts: 2.12.7•Apps: 2 (3 total)•Disk used: –");

        waitForRows(2);
        Button clean = (Button) node("#cleanButton");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, clean::isDisabled);
        assertEquals("Reclaim Space…", clean.getText());
        assertTrue(gateway.privilegedCommands.isEmpty());
    }

    @Test
    void incompleteScanShowsLowerBoundNumbersAndWarns(FxRobot robot) throws Exception {
        // Same footer text as the previous context, so reopen also gates on this fake's scan.
        reopen(robot, FakeDiskUsagePort.incomplete(), FOOTER);
        waitForRows(2);

        Button clean = waitForEnabledClean();
        assertEquals("Reclaim Space…", clean.getText());
        String tooltip = clean.getTooltip().getText();
        assertTrue(tooltip.startsWith("Free disk space (3.40 GB)"), tooltip);
        assertTrue(tooltip.contains("Inactive builds: 1.20 GB"), tooltip);
        assertTrue(tooltip.contains("Cached distfiles: 2.20 GB"), tooltip);
        assertTrue(tooltip.contains("\n"), "the incomplete warning stays on its own line");
        assertTrue(tooltip.endsWith("Scan stopped early; sizes are a lower bound."), tooltip);
    }

    @Test
    void requestedScopeFailureShowsAllRowsWithUnknownApps(FxRobot robot) throws Exception {
        FakePortsGateway requestedFailure = FakePortsGateway.requestedFailure();
        reopen(robot, requestedFailure, FakeDiskUsagePort.standard(),
                "MacPorts: 2.12.7•Apps: – (3 total)•Disk used: 4.5 GB");

        TableView<?> table = waitForRows(2);
        assertEquals(AppState.UNKNOWN_TOTAL, context.state().requestedTotal().get());
        assertEquals("Apps: – (3 total)",
                ((Label) node("#installedLabel")).getText());
        // BUG-7-03: the empty state lives in the TableView placeholder, which is detached from
        // the scene while rows exist. Assert on the placeholder tree, never on a scene lookup.
        Node placeholder = table.getPlaceholder();
        assertNotNull(placeholder, "the table keeps its placeholder while rows are present");
        Node emptyState = ((Parent) placeholder).lookup("#emptyState");
        assertNotNull(emptyState, "the placeholder tree still exposes the empty state");
        assertFalse(emptyState.isVisible(), "rows present, the empty state must not be shown");
    }

    @Test
    void refreshRequestsAnotherScan(FxRobot robot) throws Exception {
        waitForEnabledClean();
        int scansBefore = diskUsage.scanCount();

        robot.interact(() -> context.actions().refreshInstalled());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> diskUsage.scanCount() > scansBefore);
    }

    /**
     * Swaps the context, then waits for signals owned by the new one plus the new scene's deferred
     * view before any row or placeholder lookup. The old context has rows and a footer too, so
     * waiting on those alone can race the swap.
     */
    private void reopen(FxRobot robot, FakeDiskUsagePort replacement, String expectedFooter)
            throws Exception {
        reopen(robot, FakePortsGateway.standard(), replacement, expectedFooter);
    }

    private void reopen(FxRobot robot, FakePortsGateway replacementGateway,
                        FakeDiskUsagePort replacementDiskUsage, String expectedFooter)
            throws Exception {
        context = UiTestSupport.swap(robot, stage, context, home, UiTestSupport.MAIN_VIEW,
                replacementGateway, replacementDiskUsage);
        gateway = replacementGateway;
        diskUsage = replacementDiskUsage;
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitNode(stage, "#portsTable");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> footerText().equals(expectedFooter));
        if (expectedFooter.equals(FOOTER)) {
            // Same footer as the old context: use the new fake instance as the unique signal.
            WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                    () -> replacementDiskUsage.scanCount() > 0);
        }
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Opens the modal dialog without blocking the test thread on {@code showAndWait}. */
    private static void openConfirmation(FxRobot robot, Button clean) {
        robot.interact(() -> Platform.runLater(clean::fire));
    }

    /** Current scene root only: never a window left behind by a previous test or context swap. */
    private Parent root() {
        Scene scene = stage.getScene();
        return scene == null ? null : scene.getRoot();
    }

    private Node node(String selector) {
        Parent root = root();
        return root == null ? null : root.lookup(selector);
    }

    private TableView<?> waitForRows(int expected) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = (TableView<?>) node("#portsTable");
            return table != null && table.getItems().size() == expected;
        });
        return (TableView<?>) node("#portsTable");
    }

    private Button waitForEnabledClean() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> node("#cleanButton") != null);
        Button clean = (Button) node("#cleanButton");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !clean.isDisabled());
        return clean;
    }

    private static Node waitForModal(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> modalNode(robot) != null);
        return modalNode(robot);
    }

    private static Node modalNode(FxRobot robot) {
        return robot.lookup("#cleanModal").tryQuery().orElse(null);
    }

    private String footerText() {
        return ((Label) node("#macPortsLabel")).getText()
                + "•" + ((Label) node("#installedLabel")).getText()
                + "•" + ((Label) node("#diskLabel")).getText();
    }

    private static boolean hasReclaimCommand(FakePortsGateway gateway) {
        synchronized (gateway.privilegedCommands) {
            return gateway.privilegedCommands.stream()
                    .anyMatch(chain -> chain.size() == 1
                            && chain.get(0).equals(List.of("-N", "reclaim")));
        }
    }
}
