package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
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
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Row-menu Uninstall must target the selected build, after a confirm that can be cancelled. */
@ExtendWith(ApplicationExtension.class)
class RowUninstallUiTest {

    private static final String INACTIVE_SPEC = "9.0.2_3+gpl2+nonfree+vmaf";
    private static final List<String> EXPECTED_ARGV =
            List.of("uninstall", "ffmpeg", "@" + INACTIVE_SPEC);

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-row-uninstall");
        gateway = FakePortsGateway.variantBuilds();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void cancelRunsNothingAndConfirmUninstallsOnlyTheSelectedBuild(FxRobot robot)
            throws Exception {
        awaitLoaded();
        robot.interact(() -> activeOnly().setSelected(false));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> rows().getItems().size() == 3);

        ContextMenu menu = open(robot, rowFor(INACTIVE_SPEC));
        Platform.runLater(() -> {
            item(menu, "ctxUninstall").fire();
            menu.hide();
        });
        awaitOperationDialog(robot);
        Button cancel = (Button) node("#operationCancel");
        assertEquals("Uninstall ffmpeg", text("#operationDialogTitle"));
        Parent facts = (Parent) ((ScrollPane) node("#operationDialogBody")).getContent();
        assertEquals("ffmpeg @9.0.2_3",
                ((Label) facts.lookup("#operationFactBuildValue")).getText());
        assertEquals("Other builds stay installed.",
                ((Label) facts.lookup("#operationOtherBuilds")).getText());
        assertNull(facts.lookup("#operationCommand"), "uninstall shows no command card");
        assertFalse(cancel.isDefaultButton(), "Cancel is neutral, not the default");
        Button confirm = (Button) node("#operationApply");
        assertEquals("Uninstall", confirm.getText(), "the accent verb names the action, never OK");
        assertTrue(confirm.isDefaultButton(), "Uninstall is the accent default");
        assertTrue(confirm.getStyleClass().contains("accent"));
        robot.interact(cancel::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !operationDialogPresent(robot));
        synchronized (gateway.privilegedCommands) {
            assertTrue(gateway.privilegedCommands.isEmpty(), "Cancel must not run a command");
        }

        ContextMenu secondMenu = open(robot, rowFor(INACTIVE_SPEC));
        Platform.runLater(() -> {
            item(secondMenu, "ctxUninstall").fire();
            secondMenu.hide();
        });
        awaitOperationDialog(robot);
        robot.interact(((Button) node("#operationApply"))::fire);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> hasArgv(gateway, EXPECTED_ARGV));
        List<List<List<String>>> commands = gateway.privilegedCommands;
        assertEquals(1, commands.size(), "exactly one command chain");
        assertFalse(commands.get(0).get(0).contains("--follow-dependencies"));
    }

    private void awaitLoaded() throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> rows().getItems().size() == 2);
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
                .filter(entry -> id.equals(entry.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing menu item " + id));
    }

    private TableRow<?> rowFor(String version) {
        return UiTestSupport.onFx(() -> rows().lookupAll(".table-row-cell").stream()
                .filter(TableRow.class::isInstance)
                .map(TableRow.class::cast)
                .filter(cell -> cell.getItem() instanceof PortRow row
                        && row.name().equals("ffmpeg")
                        && row.port().version().equals(version))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row for " + version)));
    }

    private static void awaitOperationDialog(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> operationDialogPresent(robot));
    }

    private static boolean operationDialogPresent(FxRobot robot) {
        return robot.lookup("#operationDialog").tryQuery().isPresent();
    }

    private static boolean hasArgv(FakePortsGateway gateway, List<String> argv) {
        synchronized (gateway.privilegedCommands) {
            return gateway.privilegedCommands.stream()
                    .anyMatch(chain -> chain.stream().anyMatch(argv::equals));
        }
    }

    private CheckBox activeOnly() {
        return (CheckBox) node("#activeOnlyCheck");
    }

    private TableView<?> rows() {
        return (TableView<?>) node("#portsTable");
    }

    private javafx.scene.Node node(String selector) {
        Parent root = root();
        return root == null ? null : root.lookup(selector);
    }

    private String text(String selector) {
        javafx.scene.Node node = node(selector);
        return node instanceof Label label ? label.getText() : "";
    }

    private Parent root() {
        Scene scene = stage.getScene();
        return scene == null ? null : scene.getRoot();
    }
}
