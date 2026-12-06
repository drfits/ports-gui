package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.MacPortsService;
import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.backend.ProcessOutput;
import com.drfits.ports.portsgui.backend.ProcessRequest;
import com.drfits.ports.portsgui.backend.ProcessRunner;
import com.drfits.ports.portsgui.backend.RunResult;
import com.drfits.ports.portsgui.backend.RunningProcess;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.ui.operation.OperationState;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.Parent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class PrefetchUiTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-prefetch");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void primaryActionRunsSelfupdateThenUpgradeOutdated(FxRobot robot) throws Exception {
        waitForActions(robot);

        UiTestSupport.confirmUpdateAll(robot, false);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> chains(gateway).size() == 1);
        assertEquals(List.of(List.of("selfupdate"), List.of("upgrade", "outdated")),
                chains(gateway).get(0));
    }

    @Test
    void downloadOnlyCheckboxRunsExactlyFetchOutdated(FxRobot robot) throws Exception {
        waitForActions(robot);

        UiTestSupport.confirmUpdateAll(robot, true);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> chains(gateway).size() == 1);
        assertEquals(List.of(List.of("fetch", "outdated")), chains(gateway).get(0));
    }

    @Test
    void successfulFetchMarksOnlyFetchedOutdatedPorts(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput(
                "--->  Fetching archive for zlib",
                "--->  Fetching distfiles for aom");

        UiTestSupport.confirmUpdateAll(robot, true);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().contains("zlib@1.3.1_0"));
        assertEquals(Set.of("zlib@1.3.1_0"), context.state().prefetchedKeys());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> badgeFor(robot, "zlib") != null);

        Label badge = badgeFor(robot, "zlib");
        assertEquals("Ready to install", badge.getText());
        assertEquals("Version 1.3.2_0 is downloaded and cached locally. "
                + "Click Upgrade to apply immediately.", badge.getTooltip().getText());
        assertEquals("Ready to install zlib 1.3.2_0", badge.getAccessibleText());
        assertNull(badgeFor(robot, "aom"), "only fetched, outdated rows get the badge");
    }

    @Test
    void prefetchedInactiveRowShowsReadyAndInactiveMarkers(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.setUpdates(Map.of("aom@3.15.1_0", "3.15.4_0"));
        int before = gateway.installedCallCount();
        refresh(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.installedCallCount() > before);
        robot.interact(() -> robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class)
                .setSelected(false));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#portsTable").queryAs(TableView.class).getItems().stream()
                        .anyMatch(item -> item instanceof PortRow row
                                && "aom".equals(row.name()) && !row.active()));

        gateway.privilegedOutput("--->  Fetching archive for aom");
        UiTestSupport.confirmUpdateAll(robot, true);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> badgeFor(robot, "aom") != null);
        assertEquals("Ready to install", badgeFor(robot, "aom").getText());
        assertTrue(robot.lookup(".row-marker-inactive").queryAllAs(Label.class).stream()
                        .anyMatch(Label::isVisible),
                "the inactive build keeps its N/A marker next to Ready");
    }

    @Test
    void retainedPrefetchKeysClearWhenTheUpdateDisappears(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");

        UiTestSupport.confirmUpdateAll(robot, true);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().contains("zlib@1.3.1_0"));
        dismissProgress(robot);

        gateway.setUpdates(Map.of());
        int before = gateway.installedCallCount();
        refresh(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.installedCallCount() > before);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().isEmpty());
    }

    @Test
    void inspectorShowsTheDownloadedRowAboveTheInstalledRadios(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        awaitPrefetchedStatus(robot);

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        robot.interact(() -> selectByName(table, "zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#inspectorDownloadedVersion").tryQuery().isPresent());

        Label version = robot.lookup("#inspectorDownloadedVersion").queryAs(Label.class);
        assertEquals("1.3.2_0", version.getText());
        assertEquals("Downloaded version 1.3.2_0", version.getAccessibleText());
        assertEquals("Downloaded", robot.lookup("#inspectorDownloadedBadge")
                .queryAs(Label.class).getText());
        Button install = robot.lookup("#inspectorInstallButton").queryAs(Button.class);
        assertEquals("Install", install.getText());
        assertEquals("Install zlib 1.3.2_0", install.getAccessibleText());

        HBox row = robot.lookup("#downloadedVersionRow").queryAs(HBox.class);
        assertTrue(row.getStyleClass().contains("downloaded-version"));
        assertNull(row.lookup(".radio-button"), "the downloaded entry has no radio");
        assertTrue(robot.lookup("#versionRadio-1-3-1-0").tryQuery().isPresent(),
                "installed radios stay listed");
        VBox versions = robot.lookup("#inspectorInstalledVersions").queryAs(VBox.class);
        assertEquals("downloadedVersionRow", versions.getChildren().get(1).getId(),
                "downloaded entry is the first row under the section title");
    }

    @Test
    void longDownloadedVersionWrapsAndKeepsInstallInsideThePane(FxRobot robot) throws Exception {
        waitForActions(robot);
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);

        gateway.setUpdates(Map.of("zlib@1.3.1_0", "2024.12.31_99"));
        int before = gateway.installedCallCount();
        refresh(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.installedCallCount() > before);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table.getItems().stream()
                .anyMatch(item -> item instanceof PortRow row
                        && "2024.12.31_99".equals(row.latestVersion())));

        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        awaitPrefetchedStatus(robot);

        robot.interact(() -> selectByName(table, "zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#inspectorDownloadedVersion").tryQuery().isPresent());
        layout(robot);

        Label version = robot.lookup("#inspectorDownloadedVersion").queryAs(Label.class);
        assertEquals("2024.12.31_99", version.getText());
        assertTrue(version.isWrapText(), "a long downloaded version must wrap");
        assertEquals(0.0, version.getMinWidth(), "the value must be allowed to shrink");

        Button install = robot.lookup("#inspectorInstallButton").queryAs(Button.class);
        HBox row = robot.lookup("#downloadedVersionRow").queryAs(HBox.class);
        assertTrue(install.isVisible(), "Install stays visible next to a long version");
        assertTrue(install.getBoundsInParent().getMaxX() <= row.getWidth() + 0.5,
                "Install overflows the downloaded row: "
                        + install.getBoundsInParent().getMaxX() + " > " + row.getWidth());

        ScrollPane scroll = inspector(robot);
        assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getHbarPolicy());
        assertTrue(row.getWidth() <= scroll.getViewportBounds().getWidth() + 0.5,
                "downloaded row is wider than the inspector viewport");
    }

    @Test
    void installConfirmsThenRunsThePrivilegedUpgradeAndClearsTheSelection(FxRobot robot)
            throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        awaitPrefetchedStatus(robot);

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        robot.interact(() -> selectByName(table, "zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#inspectorInstallButton").tryQuery().isPresent());

        gateway.gatePrivileged();
        Button install = robot.lookup("#inspectorInstallButton").queryAs(Button.class);
        robot.interact(() -> javafx.application.Platform.runLater(install::fire));

        awaitOperationDialog(robot);
        assertEquals("Install zlib",
                robot.lookup("#operationDialogTitle").queryAs(Label.class).getText());
        assertEquals("zlib @1.3.2_0",
                robot.lookup("#operationFactBuildValue").queryAs(Label.class).getText());
        assertNull(robot.lookup("#operationVariantBadges").tryQuery().orElse(null),
                "a pure version upgrade has no changed row");
        assertEquals("sudo /opt/local/bin/port upgrade zlib", dialogText(robot, "#operationCommand"));
        Button confirm = robot.lookup("#operationApply").queryAs(Button.class);
        assertEquals("Install", confirm.getText());
        assertTrue(confirm.isDefaultButton());
        robot.interact(confirm::fire);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> chains(gateway).size() == 2);
        assertEquals(List.of(List.of("upgrade", "zlib")), chains(gateway).get(1));
        assertEquals("Install", robot.lookup("#operationTitle").queryAs(Label.class).getText());

        gateway.releasePrivileged();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table.getSelectionModel().getSelectedItem() == null);
    }

    @Test
    void variantSummaryIsReadOnlyAndEveryDismissalRunsNothing(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        awaitPrefetchedStatus(robot);

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        robot.interact(() -> selectByName(table, "zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#inspectorInstallButton").tryQuery().isPresent());

        Button install = robot.lookup("#inspectorInstallButton").queryAs(Button.class);
        CheckBox universal = robot.lookup("#variant-universal").queryAs(CheckBox.class);
        robot.interact(() -> universal.setSelected(true));
        WaitForAsyncUtils.waitForFxEvents();
        robot.interact(() -> javafx.application.Platform.runLater(install::fire));
        awaitOperationDialog(robot);
        assertNull(robot.lookup("#operationVariantsField").tryQuery().orElse(null),
                "the confirmation offers no editable variant field");
        assertNull(robot.lookup(".dialog-pane").tryQuery().orElse(null),
                "no native DialogPane is shown");
        assertEquals(1, chains(gateway).size(), "nothing has run yet");

        assertEquals("Install zlib",
                robot.lookup("#operationDialogTitle").queryAs(Label.class).getText());
        assertEquals("zlib @1.3.2_0",
                robot.lookup("#operationFactBuildValue").queryAs(Label.class).getText());
        FlowPane badges = robot.lookup("#operationVariantBadges").queryAs(FlowPane.class);
        assertEquals(1, badges.getChildren().size());
        Label badge = (Label) badges.getChildren().get(0);
        assertEquals("+universal", badge.getText());
        assertTrue(badge.getStyleClass().contains("badge-success"),
                "added variants use the success tone");
        assertEquals("sudo /opt/local/bin/port upgrade zlib +universal",
                dialogText(robot, "#operationCommand"));
        assertTrue(dialogLookup(robot, "#operationCommand").getStyleClass().contains("mono"));

        robot.interact(robot.lookup("#operationCancel").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !operationDialogPresent(robot));
        assertEquals(1, chains(gateway).size(), "Cancel must not start a command");

        reopenInstall(robot, install);
        robot.interact(() -> robot.lookup("#operationDialog").query().fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                        false, false, false, false)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !operationDialogPresent(robot));
        assertEquals(1, chains(gateway).size(), "Escape must not start a command");

        reopenInstall(robot, install);
        assertNull(robot.lookup("#operationDialogClose").tryQuery().orElse(null),
                "no corner close control remains");
        robot.interact(robot.lookup("#operationCancel").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !operationDialogPresent(robot));
        assertEquals(1, chains(gateway).size(), "the footer dismiss must not start a command");

        reopenInstall(robot, install);
        robot.interact(() -> Event.fireEvent(robot.lookup("#operationDialogBackdrop").query(),
                new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                        false, false, false, false, true, false, false, true, false, false,
                        null)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !operationDialogPresent(robot));
        assertEquals(1, chains(gateway).size(), "the backdrop must not start a command");

        reopenInstall(robot, install);
        robot.interact(robot.lookup("#operationApply").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> chains(gateway).size() == 2);
        assertEquals(List.of(List.of("upgrade", "zlib", "+universal")), chains(gateway).get(1),
                "Apply runs exactly the argv shown in the mono card");
    }


    @Test
    void inspectorHasNoDownloadedRowForANonPrefetchedPort(FxRobot robot) throws Exception {
        waitForActions(robot);
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);

        robot.interact(() -> selectByName(table, "aom"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#versionRadio-3-15-1-0").tryQuery().isPresent());

        assertFalse(robot.lookup("#inspectorDownloadedVersion").tryQuery().isPresent());
        assertFalse(robot.lookup("#inspectorInstallButton").tryQuery().isPresent());
    }

    @Test
    void failedInstallKeepsTheDownloadedRowAndKeys(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        awaitPrefetchedStatus(robot);

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        robot.interact(() -> selectByName(table, "zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#inspectorInstallButton").tryQuery().isPresent());

        gateway.privilegedExitsWith(1);
        gateway.privilegedOutput("Error: upgrade failed");
        Button install = robot.lookup("#inspectorInstallButton").queryAs(Button.class);
        robot.interact(() -> javafx.application.Platform.runLater(install::fire));
        awaitOperationDialog(robot);
        robot.interact(robot.lookup("#operationApply").queryAs(Button.class)::fire);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().operation().phase().get() == OperationState.Phase.FAILED
                        && context.state().operation().detail().get().contains("upgrade failed"));
        assertTrue(context.state().prefetchedKeys().contains("zlib@1.3.1_0"));        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#inspectorDownloadedVersion").tryQuery().isPresent());
        assertEquals("1.3.2_0", robot.lookup("#inspectorDownloadedVersion")
                .queryAs(Label.class).getText());
    }

    @Test
    void readyBadgeKeepsVersionTextReadableAtTheWideMinimum(FxRobot robot) throws Exception {
        waitForActions(robot);
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);

        resize(robot, 940, 560);
        robot.interact(() -> selectByName(table, "zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> inspector(robot).isVisible());

        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> badgeFor(robot, "zlib") != null);

        // The successful operation clears the selection, which returns the aside to its empty
        // state; reselect so the badge and the open inspector are measured in the same layout.
        robot.interact(() -> selectByName(table, "zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> inspector(robot).isVisible());
        layout(robot);

        assertVersionTextFits(robot, "zlib", "940x560, inspector open, Ready badge");
        assertVersionTextFits(robot, "aom", "940x560, inspector open, no badge");

        resize(robot, 1080, 720);
        layout(robot);
        assertVersionTextFits(robot, "zlib", "1080x720, inspector open, Ready badge");

        resize(robot, 940, 560);
        robot.interact(() -> table.getSelectionModel().clearSelection());
        // Fired directly: at a resized headless stage a coordinate click can miss the icon button.
        robot.interact(() -> ((Button) robot.lookup("#inspectorCollapseButton").query())
                .fire());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> !inspector(robot).isVisible());
        layout(robot);
        assertVersionTextFits(robot, "zlib", "940x560, inspector closed, Ready badge");
    }

    @Test
    void foreignFetchedNameMarksNothing(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("--->  Fetching archive for aom");

        UiTestSupport.confirmUpdateAll(robot, true);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().isEmpty());
        assertTrue(context.state().prefetchedKeys().isEmpty());
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(robot.lookup(".ready-badge").queryAllAs(Label.class).stream()
                .noneMatch(Label::isVisible));
    }

    @Test
    void failedFetchMarksNothingAndKeepsRows(FxRobot robot) throws Exception {
        waitForActions(robot);
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        gateway.privilegedExitsWith(1);

        UiTestSupport.confirmUpdateAll(robot, true);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().operation().phase().get() == OperationState.Phase.FAILED);
        assertTrue(context.state().prefetchedKeys().isEmpty());
        assertEquals(2, table.getItems().size());
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(robot.lookup(".ready-badge").queryAllAs(Label.class).stream()
                .noneMatch(Label::isVisible));
    }

    @Test
    void cancelledFetchIsNeutralAndMarksNothing(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("execution error: User canceled. (-128)");
        gateway.privilegedExitsWith(1);

        UiTestSupport.confirmUpdateAll(robot, true);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().operation().phase().get() == OperationState.Phase.CANCELED);
        WaitForAsyncUtils.waitForFxEvents();

        assertFalse(context.state().operation().phase().get() == OperationState.Phase.FAILED,
                "cancellation is not a failure");
        assertFalse(context.state().prefetching().get());
        assertTrue(context.state().prefetchedKeys().isEmpty());
    }

    @Test
    void refreshPrunesBadgesWhenTheUpdateDisappears(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().contains("zlib@1.3.1_0"));
        dismissProgress(robot);

        gateway.setUpdates(Map.of());
        refresh(robot);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().isEmpty());
        assertEquals(0, context.state().outdatedTotal().get());
        WaitForAsyncUtils.waitForFxEvents();
        assertNull(badgeFor(robot, "zlib"));
    }

    @Test
    void variantOutdatedRowBecomesReadyThroughTheRealService(FxRobot robot) throws Exception {
        restart(robot, new MacPortsService(Path.of("/opt/local/bin/port"),
                new VariantOutdatedRunner(), Runnable::run));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == 1;
        });

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        PortRow row = (PortRow) table.getItems().get(0);
        assertEquals("python314", row.name());
        // readOutdated normalises 3.14.0_1+lto+... and toRows must look up the same base key.
        assertTrue(row.outdated(), "toRows must look up name@baseVersion, not name@fullVersion");
        assertEquals("python314@3.14.0_1", row.key());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> !UiTestSupport.updateAllButton(robot).isDisabled());
        UiTestSupport.confirmUpdateAll(robot, true);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().contains("python314@3.14.0_1"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                badgeFor(robot, "python314") != null);
        assertEquals(Set.of("python314@3.14.0_1"), context.state().prefetchedKeys());
    }

    @Test
    void notFoundRefreshClearsPrefetchedState(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().contains("zlib@1.3.1_0"));
        dismissProgress(robot);

        gateway.setStatus(new MacPortsStatus.NotFound());
        refresh(robot);

        // NotFound load carries an empty updates map, so the prefetched set and the
        // authoritative outdatedUpdates map both clear on the same successful prune path.
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().prefetchedKeys().isEmpty());
        assertEquals(0, context.state().outdatedTotal().get());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#portsTable").queryAs(TableView.class).getItems().isEmpty());
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(robot.lookup(".ready-badge").queryAllAs(Label.class).stream()
                .noneMatch(Label::isVisible));
    }

    @Test
    void zeroUpdatesKeepsCheckEnabledAndDisablesUpdateAll(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.empty());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null);

        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        assertFalse(check.isDisabled(), "Check for Updates never depends on the count");
        Button updateAll = UiTestSupport.updateAllButton(robot);
        assertTrue(updateAll.isDisabled(), "no accent action without targets");
        assertEquals("Update All", updateAll.getText());
    }

    @Test
    void bothActionsAreDisabledWhileLoading(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.gated());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().loading().get());

        assertTrue(UiTestSupport.updateAllButton(robot).isDisabled());
        assertTrue(robot.lookup("#checkUpdatesButton").queryAs(Button.class).isDisabled());

        gateway.releaseInstalled();
    }

    @Test
    void bothActionsAreDisabledWhileAnOperationRuns(FxRobot robot) throws Exception {
        waitForActions(robot);
        gateway.gatePrivileged();

        UiTestSupport.confirmUpdateAll(robot, false);

        assertTrue(UiTestSupport.updateAllButton(robot).isDisabled());
        assertTrue(robot.lookup("#checkUpdatesButton").queryAs(Button.class).isDisabled());
        gateway.releasePrivileged();
    }

    @Test
    void bothActionsAreDisabledWhilePrefetching(FxRobot robot) throws Exception {
        waitForActions(robot);
        assertFalse(UiTestSupport.updateAllButton(robot).isDisabled());

        robot.interact(() -> context.state().prefetching().set(true));

        assertTrue(UiTestSupport.updateAllButton(robot).isDisabled());
        assertTrue(robot.lookup("#checkUpdatesButton").queryAs(Button.class).isDisabled());

        robot.interact(() -> context.state().prefetching().set(false));
    }

    @Test
    void updateAllConfirmationRunsTheWholeChain(FxRobot robot) throws Exception {
        waitForActions(robot);

        UiTestSupport.confirmUpdateAll(robot, false);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> chains(gateway).size() == 1);
        assertEquals(List.of(List.of("selfupdate"), List.of("upgrade", "outdated")),
                chains(gateway).get(0));
    }

    @Test
    void onlyUpdateAllCarriesTheAccentAndTheSplitCssIsGone(FxRobot robot) throws Exception {
        waitForActions(robot);

        assertTrue(UiTestSupport.updateAllButton(robot).getStyleClass().contains("accent"));
        assertFalse(robot.lookup("#checkUpdatesButton").queryAs(Button.class)
                .getStyleClass().contains("accent"), "neutral actions stay neutral");
        assertFalse(robot.lookup("#cleanButton").queryAs(Button.class)
                .getStyleClass().contains("accent"), "neutral actions stay neutral");
        String css = stylesheet();
        assertFalse(css.contains(".update-split"), "the split control is gone");
        assertTrue(css.contains("-color-fg-emphasis"));
    }

    @Test
    void startupAndRefreshNeverRunFetchImplicitly(FxRobot robot) throws Exception {
        waitForActions(robot);
        assertTrue(chains(gateway).isEmpty());

        int before = gateway.installedCallCount();
        refresh(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.installedCallCount() > before);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(chains(gateway).isEmpty(), "refresh must not start a privileged fetch");
    }


    /** Refresh lives in the menu and ⌘R after #59; the test drives the same AppActions path. */
    private void refresh(FxRobot robot) {
        robot.interact(() -> context.actions().refreshInstalled());
    }

    private static void dismissProgress(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            Button primary = robot.lookup("#operationPrimary").tryQuery()
                    .map(node -> (Button) node)
                    .orElse(null);
            return primary != null && primary.isVisible();
        });
        Button primary = robot.lookup("#operationPrimary").queryAs(Button.class);
        robot.interact(primary::fire);
    }

    private void waitForActions(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == 2
                    && !UiTestSupport.updateAllButton(robot).isDisabled();
        });
    }

    private void restart(FxRobot robot, PortsGateway next) {
        robot.interact(() -> {
            context.close();
            if (next instanceof FakePortsGateway fake) {
                gateway = fake;
            }
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, next);
        });
    }


    private void awaitPrefetchedStatus(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                !context.state().prefetchedKeys().isEmpty());
    }

    private static void selectByName(TableView<?> table, String name) {
        for (int i = 0; i < table.getItems().size(); i++) {
            if (table.getItems().get(i) instanceof PortRow row && row.name().equals(name)) {
                table.getSelectionModel().select(i);
                return;
            }
        }
        throw new AssertionError("no table row for " + name);
    }

    private static Node dialogLookup(FxRobot robot, String selector) {
        // Scope by the confirmation card: the operation sheet reuses #operationCommand by design.
        Node dialog = robot.lookup("#operationDialog").query();
        return dialog.lookup(selector);
    }

    private static String dialogText(FxRobot robot, String selector) {
        Node node = dialogLookup(robot, selector);
        return node instanceof Label label ? label.getText() : null;
    }

    private static void awaitOperationDialog(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationDialog").tryQuery().isPresent());
    }

    private static void reopenInstall(FxRobot robot, Button install) throws Exception {
        robot.interact(() -> javafx.application.Platform.runLater(install::fire));
        awaitOperationDialog(robot);
    }

    private static boolean operationDialogPresent(FxRobot robot) {
        return robot.lookup("#operationDialog").tryQuery().isPresent();
    }

    private void resize(FxRobot robot, double width, double height) {
        robot.interact(() -> {
            stage.setWidth(width);
            stage.setHeight(height);
        });
        layout(robot);
    }

    private void layout(FxRobot robot) {
        robot.interact(() -> {
            Parent root = stage.getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static ScrollPane inspector(FxRobot robot) {
        return robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
    }

    private static void assertVersionTextFits(FxRobot robot, String name, String where) {
        Label label = versionLabelFor(robot, name);
        double[] size = UiTestSupport.onFx(
                () -> new double[]{label.getWidth(), label.prefWidth(-1)});
        assertTrue(size[0] >= size[1] - 1,
                where + ": version text truncated (" + size[0] + " < " + size[1] + ")");
    }

    private static Label versionLabelFor(FxRobot robot, String name) {
        Label label = realizedVersionLabel(robot, name);
        if (label != null) {
            return label;
        }
        // A virtualized table only builds the rows near the viewport, so a row can be absent
        // after a resize or a selection change even though it is still in the items list.
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        robot.interact(() -> {
            for (int index = 0; index < table.getItems().size(); index++) {
                if (table.getItems().get(index) instanceof PortRow port
                        && port.name().equals(name)) {
                    table.scrollTo(index);
                    return;
                }
            }
        });
        WaitForAsyncUtils.waitForFxEvents();
        label = realizedVersionLabel(robot, name);
        if (label == null) {
            throw new AssertionError("no realized row for " + name);
        }
        return label;
    }

    private static Label realizedVersionLabel(FxRobot robot, String name) {
        return robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(row -> row.getItem() instanceof PortRow port
                        && port.name().equals(name))
                .map(row -> row.lookup(".version-label"))
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .findFirst()
                .orElse(null);
    }

    private static List<List<List<String>>> chains(FakePortsGateway gateway) {
        synchronized (gateway.privilegedCommands) {
            return List.copyOf(gateway.privilegedCommands);
        }
    }

    private static Label badgeFor(FxRobot robot, String name) {
        return robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(row -> row.getItem() instanceof PortRow port
                        && port.name().equals(name))
                .map(row -> row.lookup(".ready-badge"))
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .filter(Label::isVisible)
                .findFirst()
                .orElse(null);
    }

    private static String stylesheet() throws IOException {
        try (InputStream stream = PrefetchUiTest.class
                .getResourceAsStream(UiTestSupport.STYLESHEET)) {
            assertNotNull(stream, "app.css must be on the classpath");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Process double for the real {@link MacPortsService}: one installed variant build and one
     * outdated row whose installed version also carries variants.
     */
    private static final class VariantOutdatedRunner implements ProcessRunner {

        @Override
        public ProcessOutput run(ProcessRequest request) {
            List<String> args = request.args();
            if (args.contains("version")) {
                return new ProcessOutput(0, "Version: 2.12.7\n", "", false);
            }
            if (args.contains("outdated")) {
                return new ProcessOutput(0,
                        "python314   3.14.0_1+lto+optimizations < 3.14.1_0\n", "", false);
            }
            if (args.contains("installed")) {
                return new ProcessOutput(0,
                        "  python314 @3.14.0_1+lto+optimizations (active)\n", "", false);
            }
            return new ProcessOutput(1, "", "Error: unexpected command\n", false);
        }

        @Override
        public RunningProcess startStreaming(ProcessRequest request) {
            request.lineConsumer().accept("--->  Fetching archive for python314");
            return new RunningProcess() {
                private final CompletableFuture<RunResult> completion =
                        CompletableFuture.completedFuture(new RunResult(0, false, false));

                @Override
                public CompletableFuture<RunResult> completion() {
                    return completion;
                }

                @Override
                public void cancel() {
                    // already finished
                }
            };
        }
    }
}
