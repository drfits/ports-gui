package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.event.Event;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.PickResult;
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
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class OutdatedViewUiTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-outdated");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void updatesViewUsesTheFourPrototypeColumnsAndVersionArrow(FxRobot robot) throws Exception {
        awaitLoaded(robot);
        ToggleButton updates = robot.lookup("#outdatedViewButton").queryAs(ToggleButton.class);
        robot.interact(updates::fire);

        TableView<?> table = awaitRows(robot, 1);
        PortRow row = (PortRow) table.getItems().get(0);
        assertEquals("zlib", row.name());
        assertEquals("1.3.1_0", row.port().baseVersion());
        assertEquals("1.3.2_0", row.latestVersion());

        assertEquals(3, table.getColumns().size());
        assertEquals("Port", column(robot, 0).getText());
        assertEquals("Version", column(robot, 1).getText());
        assertEquals("1.3.1_0 → 1.3.2_0", column(robot, 1).getCellData(0));
        assertEquals("Installed", column(robot, 2).getText());
        for (int i = 0; i < 3; i++) {
            assertTrue(column(robot, i).isVisible(), "updates view keeps column " + i);
        }
        assertEquals("Updates 1", updates.getText());

        robot.interact(() -> robot.lookup("#installedViewButton").queryAs(ToggleButton.class)
                .fire());
        awaitRows(robot, 2);
        assertEquals(3, table.getColumns().size());
        for (int i = 0; i < 3; i++) {
            assertTrue(column(robot, i).isVisible());
        }
    }

    @Test
    void zeroUpdatesShowsAnExplicitUpToDateState(FxRobot robot) throws Exception {
        FakePortsGateway noUpdates = FakePortsGateway.standard();
        noUpdates.setUpdates(Map.of());
        restart(robot, noUpdates);

        robot.interact(() -> robot.lookup("#outdatedViewButton").queryAs(ToggleButton.class)
                .fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "All ports are up to date".equals(emptyTitle(robot).getText()));
        assertEquals("MacPorts reports no newer version for any installed port.",
                robot.lookup("#emptyStateText").queryAs(Label.class).getText());
    }

    @Test
    void failedOutdatedReadNeverClaimsUpToDate(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.outdatedFailure());

        robot.interact(() -> robot.lookup("#outdatedViewButton").queryAs(ToggleButton.class)
                .fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "Could not check for updates".equals(emptyTitle(robot).getText()));
        assertTrue(context.state().updateCheckFailed().get());
        assertTrue(context.state().outdatedRows().isEmpty());
    }

    @Test
    void rowUpgradeRunsOnlyThePrivilegedUpgrade(FxRobot robot) throws Exception {
        awaitLoaded(robot);
        robot.interact(() -> robot.lookup("#outdatedViewButton").queryAs(ToggleButton.class)
                .fire());
        TableView<?> table = awaitRows(robot, 1);
        TableRow<?> row = tableRow(robot, "zlib");

        ContextMenu menu = open(robot, row);
        robot.interact(() -> item(menu, "ctxUpgrade").fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> chains(gateway).size() == 1);
        assertEquals(List.of(List.of("upgrade", "zlib")), chains(gateway).get(0));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationTitle").tryQuery().isPresent());
    }

    @Test
    void dependencyUpdateIsListedDespiteTheAppsOnlyScope(FxRobot robot) throws Exception {
        FakePortsGateway dependency = FakePortsGateway.dependency();
        dependency.setUpdates(Map.of("libpng@1.6.43_0", "1.6.44_0"));
        restart(robot, dependency);

        robot.interact(() -> robot.lookup("#outdatedViewButton").queryAs(ToggleButton.class)
                .fire());

        TableView<?> table = awaitRows(robot, 1);
        PortRow row = (PortRow) table.getItems().get(0);
        assertEquals("libpng", row.name(), "libpng is installed but not requested");
        assertEquals("1.6.44_0", row.latestVersion());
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

    private void awaitLoaded(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static TableView<?> awaitRows(FxRobot robot, int size) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == size;
        });
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }

    private static TableColumn<?, ?> column(FxRobot robot, int index) {
        return (TableColumn<?, ?>) robot.lookup("#portsTable").queryAs(TableView.class)
                .getColumns().get(index);
    }

    private static TableRow<?> tableRow(FxRobot robot, String name) {
        return robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(row -> row.getItem() instanceof PortRow port && port.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing row " + name));
    }

    private ContextMenu open(FxRobot robot, TableRow<?> row) throws Exception {
        robot.interact(() -> Event.fireEvent(row, new ContextMenuEvent(
                ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 40, 40, false,
                new PickResult(row, 0, 0))));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> contextMenu() != null);
        return contextMenu();
    }

    private static ContextMenu contextMenu() {
        return Window.getWindows().stream()
                .filter(ContextMenu.class::isInstance)
                .filter(Window::isShowing)
                .map(ContextMenu.class::cast)
                .findFirst()
                .orElse(null);
    }

    private static MenuItem item(ContextMenu menu, String id) {
        return menu.getItems().stream()
                .filter(menuItem -> id.equals(menuItem.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing menu item " + id));
    }

    private static Label emptyTitle(FxRobot robot) {
        return robot.lookup("#emptyStateTitle").queryAs(Label.class);
    }

    private static List<List<List<String>>> chains(FakePortsGateway gateway) {
        synchronized (gateway.privilegedCommands) {
            return List.copyOf(gateway.privilegedCommands);
        }
    }
}
