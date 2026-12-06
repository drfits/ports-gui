package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.components.ModalShell;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class MigrationGuardTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-migration");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void refreshMismatchShowsBannerAndLocksAllMutatingActions(FxRobot robot) throws Exception {
        awaitLoaded();
        gateway.failInstalled(FakePortsGateway.PLATFORM_MISMATCH);
        fireRefresh(robot);

        UiTestSupport.awaitFx(() -> banner() != null && banner().isVisible());
        assertTrue(UiTestSupport.onFx(banner()::isManaged));
        assertEquals("macOS Upgrade Detected – Migration Required",
                text(".migration-title"));
        assertFalse(text("#migrationReasonLabel").isBlank());
        assertFalse(UiTestSupport.onFx(() -> rows().getItems().isEmpty()),
                "reads stay usable after a failed refresh");

        selectPort(robot, "zlib");

        Button updateAll = (Button) node("#updateAllButton");
        Button clean = (Button) node("#cleanButton");
        assertTrue(UiTestSupport.onFx(clean::isDisabled));
        assertFalse(UiTestSupport.onFx(updateAll::isDisabled),
                "Update All must stay enabled so download-only stays reachable");
        assertTrue(UiTestSupport.onFx(
                () -> updateAll.getStyleClass().contains("migration-locked")));
        assertNotNull(UiTestSupport.onFx(updateAll::getTooltip));
        assertEquals("Migration required – run migration first",
                UiTestSupport.onFx(() -> updateAll.getTooltip().getText()));
        assertTrue(UiTestSupport.onFx(() -> updateAll.getTooltip().isWrapText()),
                "lock tooltip must wrap");
        assertEquals(340, UiTestSupport.onFx(() -> updateAll.getTooltip().getMaxWidth()),
                0.001);

        UiTestSupport.awaitFx(() -> node("#inspectorInstalledVersions") != null);
        assertTrue(UiTestSupport.onFx(() -> node("#inspectorInstalledVersions").isDisabled()),
                "inspector version radios and uninstall buttons are locked");

        UiTestSupport.awaitFx(() -> node("#variant-support") != null);
        // Fire on the FX thread: a plain click re-queries the node off-thread while the inspector
        // may still be rebuilding, which detaches the checkbox mid-query.
        robot.interact(() -> ((javafx.scene.control.CheckBox) node("#variant-support")).fire());
        UiTestSupport.awaitFx(() -> node("#inspectorApplyButton").isVisible());
        Button apply = (Button) node("#inspectorApplyButton");
        assertTrue(UiTestSupport.onFx(apply::isDisabled));
        assertNull(UiTestSupport.onFx(apply::getTooltip));

        assertFalse(UiTestSupport.onFx(updateAll::isDisabled),
                "the download-only path stays reachable");
    }

    @Test
    void genericFailureShowsNoBannerAndLeavesActionsEnabled(FxRobot robot) throws Exception {
        awaitLoaded();
        gateway.failInstalled("Error: database corrupted");
        fireRefresh(robot);

        UiTestSupport.awaitFx(() -> !context.state().loading().get());
        assertFalse(UiTestSupport.onFx(banner()::isVisible));
        assertFalse(UiTestSupport.onFx(banner()::isManaged));

        UiTestSupport.awaitFx(() -> !((Button) node("#cleanButton")).isDisabled());
        assertFalse(UiTestSupport.onFx(() -> ((Button) node("#updateAllButton")).isDisabled()));
        assertFalse(UiTestSupport.onFx(() -> ((Button) node("#cleanButton")).isDisabled()));
        assertFalse(UiTestSupport.onFx(() -> ((Button) node("#cleanButton"))
                .getTooltip().getText().contains("Migration")));
    }

    @Test
    void privilegedFailureSetsBannerAndKeepsFailureTail(FxRobot robot) throws Exception {
        awaitLoaded();
        gateway.privilegedExitsWith(1);
        gateway.privilegedOutput(FakePortsGateway.PLATFORM_MISMATCH,
                "port migrate: cannot continue");

        Button updateAll = (Button) node("#updateAllButton");
        assertFalse(UiTestSupport.onFx(updateAll::isDisabled));
        UiTestSupport.confirmUpdateAll(robot, false);

        UiTestSupport.awaitFx(() -> banner().isVisible()
                && context.state().operation().phase().get()
                        == com.drfits.ports.portsgui.ui.operation.OperationState.Phase.FAILED);
        String detail = context.state().operation().detail().get();
        assertTrue(detail.contains("does not match expected platform"), detail);
        assertTrue(detail.contains("cannot continue"), detail);

        // A routine refresh never clears a flag set by a privileged failure.
        int callsBefore = gateway.installedCallCount();
        fireRefresh(robot);
        UiTestSupport.awaitFx(() -> gateway.installedCallCount() > callsBefore);
        UiTestSupport.awaitFx(() -> !context.state().loading().get());
        assertTrue(UiTestSupport.onFx(banner()::isVisible));
        assertTrue(UiTestSupport.onFx(() -> context.state().migrationRequired().get()));
    }

    @Test
    void recheckClearsAfterTheMismatchDisappears(FxRobot robot) throws Exception {
        awaitLoaded();
        gateway.failInstalled(FakePortsGateway.PLATFORM_MISMATCH);
        fireRefresh(robot);
        UiTestSupport.awaitFx(() -> banner().isVisible());

        gateway.clearInstalledFailure();
        int callsBefore = gateway.installedCallCount();
        robot.interact(((Button) node("#recheckButton"))::fire);

        UiTestSupport.awaitFx(() -> gateway.installedCallCount() > callsBefore);
        UiTestSupport.awaitFx(() -> !banner().isVisible());
        assertFalse(UiTestSupport.onFx(banner()::isManaged));
        UiTestSupport.awaitFx(() -> !((Button) node("#cleanButton")).isDisabled());
        Button updateAll = (Button) node("#updateAllButton");
        assertFalse(UiTestSupport.onFx(updateAll::isDisabled));
        assertFalse(UiTestSupport.onFx(
                () -> updateAll.getStyleClass().contains("migration-locked")));
        assertNotNull(UiTestSupport.onFx(updateAll::getTooltip),
                "the normal tooltip returns after unlock");
        assertEquals("Update All (1)",
                UiTestSupport.onFx(() -> updateAll.getTooltip().getText()));
    }

    @Test
    void recheckKeepsTheBannerWhileTheMismatchPersists(FxRobot robot) throws Exception {
        awaitLoaded();
        gateway.failInstalled(FakePortsGateway.PLATFORM_MISMATCH);
        fireRefresh(robot);
        UiTestSupport.awaitFx(() -> banner().isVisible());

        int callsBefore = gateway.installedCallCount();
        robot.interact(((Button) node("#recheckButton"))::fire);
        UiTestSupport.awaitFx(() -> gateway.installedCallCount() > callsBefore);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(UiTestSupport.onFx(banner()::isVisible));
        assertTrue(UiTestSupport.onFx(() -> context.state().migrationRequired().get()));
    }

    @Test
    void migrateCancelRunsNoCommandAndIsNotDefault(FxRobot robot) throws Exception {
        openBannerThroughMismatch(robot);

        openDialog(robot, (Button) node("#migrateButton"));
        ModalShell dialog = waitForDialog(robot);
        Button migrate = (Button) dialog.lookup("#migrateConfirm");
        Button cancel = (Button) dialog.lookup("#migrateCancel");
        assertNotNull(migrate);
        assertNotNull(cancel);
        assertFalse(UiTestSupport.onFx(cancel::isDefaultButton),
                "Cancel must not be the default action");
        assertTrue(UiTestSupport.onFx(migrate::isDefaultButton),
                "Migrate must be the default action");
        assertTrue(UiTestSupport.onFx(() -> migrate.getStyleClass().contains("accent")),
                "the verb action carries the accent");
        assertEquals("Migrate", UiTestSupport.onFx(migrate::getText));

        robot.interact(cancel::fire);
        UiTestSupport.awaitFx(() -> stage.getScene().lookup("#migrateModal") == null);

        assertTrue(commands().isEmpty(), "Cancel must not run a command");
        assertTrue(UiTestSupport.onFx(banner()::isVisible));
    }

    @Test
    void migrateExitZeroClearsTheBannerAndRefreshes(FxRobot robot) throws Exception {
        openBannerThroughMismatch(robot);
        gateway.clearInstalledFailure();
        gateway.privilegedExitsWith(0);
        int callsBefore = gateway.installedCallCount();

        openDialog(robot, (Button) node("#migrateButton"));
        ModalShell dialog = waitForDialog(robot);
        Platform.runLater(((Button) dialog.lookup("#migrateConfirm"))::fire);

        UiTestSupport.awaitFx(() -> !banner().isVisible());
        List<List<List<String>>> commands = commands();
        assertFalse(commands.isEmpty());
        assertEquals(List.of(List.of("-N", "migrate")), commands.get(commands.size() - 1));
        UiTestSupport.awaitFx(() -> gateway.installedCallCount() > callsBefore);
        assertFalse(UiTestSupport.onFx(() -> context.state().migrationRequired().get()));
    }

    @Test
    void migrateNonZeroKeepsTheBannerAndShowsTheTail(FxRobot robot) throws Exception {
        openBannerThroughMismatch(robot);
        gateway.clearInstalledFailure();
        gateway.privilegedExitsWith(1);
        gateway.privilegedOutput(FakePortsGateway.PLATFORM_MISMATCH,
                "port migrate: cannot continue");

        openDialog(robot, (Button) node("#migrateButton"));
        ModalShell dialog = waitForDialog(robot);
        Platform.runLater(((Button) dialog.lookup("#migrateConfirm"))::fire);

        UiTestSupport.awaitFx(() -> context.state().operation().phase().get()
                        == com.drfits.ports.portsgui.ui.operation.OperationState.Phase.FAILED
                && context.state().operation().detail().get().contains("cannot continue"));
        assertTrue(UiTestSupport.onFx(banner()::isVisible));
        assertTrue(UiTestSupport.onFx(() -> context.state().migrationRequired().get()));
    }

    @Test
    void migrateCancellationKeepsTheBannerAndIsNotAFailure(FxRobot robot) throws Exception {
        openBannerThroughMismatch(robot);
        gateway.privilegedExitsWith(1);
        gateway.privilegedOutput("execution error: User canceled. (-128)");

        openDialog(robot, (Button) node("#migrateButton"));
        ModalShell dialog = waitForDialog(robot);
        Platform.runLater(((Button) dialog.lookup("#migrateConfirm"))::fire);

        UiTestSupport.awaitFx(() -> context.state().operation().phase().get()
                == com.drfits.ports.portsgui.ui.operation.OperationState.Phase.CANCELED);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(UiTestSupport.onFx(banner()::isVisible));
        assertTrue(UiTestSupport.onFx(() -> context.state().migrationRequired().get()));
    }

    @Test
    void prefetchStaysReachableWhileUpdateAllActionIsLocked(FxRobot robot) throws Exception {
        openBannerThroughMismatch(robot);
        Button updateAll = (Button) node("#updateAllButton");
        assertFalse(UiTestSupport.onFx(updateAll::isDisabled),
                "the download-only path stays reachable");

        int callsBefore = gateway.installedCallCount();
        UiTestSupport.confirmUpdateAll(robot, true);
        UiTestSupport.awaitFx(() -> hasArgv(gateway, List.of("fetch", "outdated")));
        UiTestSupport.awaitFx(() -> gateway.installedCallCount() > callsBefore);
        UiTestSupport.awaitFx(() -> !updateAll.isDisabled());

        int before = commands().size();
        UiTestSupport.confirmUpdateAll(robot, false);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(before, commands().size(),
                "the Update All action must stay locked");
        assertFalse(hasArgv(gateway, List.of("upgrade", "outdated")));
    }

    @Test
    void unboundLockedHandlersStillRunNoCommand(FxRobot robot) throws Exception {
        openBannerThroughMismatch(robot);
        selectPort(robot, "zlib");
        UiTestSupport.awaitFx(() -> node("#portsTable") != null);
        int before = commands().size();

        ContextMenu menu = openRowMenu(robot, tableRow(robot, "zlib"));
        MenuItem upgrade = item(menu, "ctxUpgrade");
        assertTrue(UiTestSupport.onFx(upgrade::isDisable),
                "migration locks the row-menu Upgrade item");
        robot.interact(() -> {
            upgrade.setDisable(false);
            upgrade.fire();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(before, commands().size(),
                "the Upgrade handler must refuse while locked");
        robot.interact(menu::hide);

        selectPort(robot, "aom");
        UiTestSupport.awaitFx(() -> node("#versionRadio-3-15-1-0") != null);
        Node versions = node("#inspectorInstalledVersions");
        RadioButton inactive = (RadioButton) node("#versionRadio-3-15-1-0");
        int beforeActivate = commands().size();
        robot.interact(() -> {
            versions.disableProperty().unbind();
            versions.setDisable(false);
            inactive.fire();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(beforeActivate, commands().size(),
                "the inspector Activate handler must refuse while locked");
    }

    private ContextMenu openRowMenu(FxRobot robot, TableRow<?> row) throws Exception {
        robot.interact(() -> Event.fireEvent(row, new ContextMenuEvent(
                ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 40, 40, false,
                new PickResult(row, 0, 0))));
        UiTestSupport.awaitFx(() -> rowContextMenu() != null);
        return rowContextMenu();
    }

    private static ContextMenu rowContextMenu() {
        return Window.getWindows().stream()
                .filter(ContextMenu.class::isInstance)
                .filter(Window::isShowing)
                .map(ContextMenu.class::cast)
                .findFirst()
                .orElse(null);
    }

    private static MenuItem item(ContextMenu menu, String id) {
        return menu.getItems().stream()
                .filter(entry -> id.equals(entry.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing menu item " + id));
    }

    private static TableRow<?> tableRow(FxRobot robot, String name) {
        return robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(row -> row.getItem() instanceof PortRow port && port.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing row " + name));
    }

    @Test
    void downloadedInstallIsDisabledAndRefusesWhileMigrationIsLocked(FxRobot robot) throws Exception {
        openBannerThroughMismatch(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        UiTestSupport.awaitFx(
                () -> context.state().prefetchedKeys().contains("zlib@1.3.1_0"));

        selectPort(robot, "zlib");
        UiTestSupport.awaitFx(() -> node("#inspectorInstallButton") != null);
        Button install = (Button) node("#inspectorInstallButton");
        assertTrue(UiTestSupport.onFx(install::isDisabled),
                "Install is locked with the other mutations");

        int before = commands().size();
        robot.interact(() -> {
            install.disableProperty().unbind();
            install.setDisable(false);
            install.fire();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(before, commands().size(),
                "the Install handler must refuse while locked");
        assertFalse(hasArgv(gateway, List.of("upgrade", "zlib")));
    }

    @Test
    void downloadedInstallIsDisabledAndRefusesWhileARefreshIsLoading(FxRobot robot) throws Exception {
        awaitLoaded();
        gateway.privilegedOutput("--->  Fetching archive for zlib");
        UiTestSupport.confirmUpdateAll(robot, true);
        UiTestSupport.awaitFx(
                () -> context.state().prefetchedKeys().contains("zlib@1.3.1_0"));

        selectPort(robot, "zlib");
        UiTestSupport.awaitFx(() -> node("#inspectorInstallButton") != null);
        Button install = (Button) node("#inspectorInstallButton");

        gateway.gateNextInstalled();
        fireRefresh(robot);
        UiTestSupport.awaitFx(install::isDisabled);

        int before = commands().size();
        robot.interact(() -> {
            install.disableProperty().unbind();
            install.setDisable(false);
            install.fire();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(before, commands().size(),
                "the Install handler must refuse while the refresh is loading");
        assertFalse(hasArgv(gateway, List.of("upgrade", "zlib")));

        gateway.releaseInstalled();
        UiTestSupport.awaitFx(() -> !context.state().loading().get());
    }

    @Test
    void recheckQueuedDuringRefreshKeepsExplicitFlag(FxRobot robot) throws Exception {
        awaitLoaded();
        gateway.failInstalled(FakePortsGateway.PLATFORM_MISMATCH);
        fireRefresh(robot);
        UiTestSupport.awaitFx(() -> banner().isVisible());

        gateway.clearInstalledFailure();
        gateway.gateNextInstalled();
        fireRefresh(robot);
        UiTestSupport.awaitFx(() -> context.state().loading().get());
        robot.interact(((Button) node("#recheckButton"))::fire);
        gateway.releaseInstalled();

        UiTestSupport.awaitFx(() -> !banner().isVisible());
        assertFalse(UiTestSupport.onFx(() -> context.state().migrationRequired().get()));
    }

    @Test
    void migrateExitZeroReflagsWhenTheFollowUpRefreshStillMatches(FxRobot robot) throws Exception {
        openBannerThroughMismatch(robot);
        boolean[] sawClear = {false};
        robot.interact(() -> context.state().migrationRequired().addListener(
                (obs, old, value) -> {
                    if (!value) {
                        sawClear[0] = true;
                    }
                }));
        gateway.privilegedExitsWith(0);
        int callsBefore = gateway.installedCallCount();

        openDialog(robot, (Button) node("#migrateButton"));
        ModalShell dialog = waitForDialog(robot);
        Platform.runLater(((Button) dialog.lookup("#migrateConfirm"))::fire);

        UiTestSupport.awaitFx(() -> gateway.installedCallCount() > callsBefore);
        UiTestSupport.awaitFx(() -> sawClear[0] && banner().isVisible()
                && context.state().migrationRequired().get());
        assertTrue(hasArgv(gateway, List.of("-N", "migrate")));
    }

    private void openBannerThroughMismatch(FxRobot robot) throws Exception {
        awaitLoaded();
        gateway.failInstalled(FakePortsGateway.PLATFORM_MISMATCH);
        fireRefresh(robot);
        UiTestSupport.awaitFx(() -> banner().isVisible());
    }

    private void awaitLoaded() throws Exception {
        UiTestSupport.awaitFx(() -> context.state().refreshedAt().get() != null);
        UiTestSupport.awaitFx(() -> rows().getItems().size() == 2);
        UiTestSupport.awaitFx(() -> !((Button) node("#cleanButton")).isDisabled());
    }

    private void fireRefresh(FxRobot robot) {
        robot.interact(() -> context.actions().refreshInstalled());
    }

    private void selectPort(FxRobot robot, String name) {
        TableView<?> table = rows();
        robot.interact(() -> {
            for (int i = 0; i < table.getItems().size(); i++) {
                if (table.getItems().get(i) instanceof PortRow row && row.name().equals(name)) {
                    table.getSelectionModel().select(i);
                    return;
                }
            }
        });
    }

    private static void openDialog(FxRobot robot, Button button) {
        robot.interact(() -> Platform.runLater(button::fire));
    }

    private ModalShell waitForDialog(FxRobot robot) throws Exception {
        UiTestSupport.awaitFx(() -> stage.getScene().lookup("#migrateModal") != null);
        return (ModalShell) UiTestSupport.node(stage, "#migrateModal");
    }

    private static boolean hasArgv(FakePortsGateway gateway, List<String> argv) {
        synchronized (gateway.privilegedCommands) {
            return gateway.privilegedCommands.stream()
                    .anyMatch(chain -> chain.stream().anyMatch(argv::equals));
        }
    }

    /** Copies on the FX thread: the lock-free reads raced with a privileged start. */
    private List<List<List<String>>> commands() {
        return UiTestSupport.onFx(() -> {
            synchronized (gateway.privilegedCommands) {
                return List.copyOf(gateway.privilegedCommands);
            }
        });
    }

    private String text(String selector) {
        return UiTestSupport.text(stage, selector);
    }

    private VBox banner() {
        return (VBox) node("#migrationBanner");
    }

    private TableView<?> rows() {
        return (TableView<?>) node("#portsTable");
    }

    private Node node(String selector) {
        return UiTestSupport.node(stage, selector);
    }
}
