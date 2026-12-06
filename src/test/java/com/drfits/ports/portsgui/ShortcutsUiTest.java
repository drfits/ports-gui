package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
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
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless contract for #86: global shortcut routing, the text-field guard and Escape order. */
@ExtendWith(ApplicationExtension.class)
class ShortcutsUiTest {

    private Path home;
    private Stage stage;
    private AppContext context;
    private FakePortsGateway gateway;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-shortcuts");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        WaitForAsyncUtils.waitForFxEvents();
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void everyRouteChordWorksFromAnyView(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#filterField");

        fire(robot, KeyCode.DIGIT2);
        UiTestSupport.awaitNode(stage, "#queryField");

        fire(robot, KeyCode.DIGIT3);
        UiTestSupport.awaitNode(stage, "#guardScreen");

        fire(robot, KeyCode.COMMA);
        UiTestSupport.awaitNode(stage, "#settingsScreen");

        fire(robot, KeyCode.DIGIT1);
        UiTestSupport.awaitNode(stage, "#filterField");
    }

    @Test
    void cmdFFocusesTheActiveViewSearchInput(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#filterField");
        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        fire(robot, KeyCode.F);
        UiTestSupport.awaitFx(() -> filter.getScene().getFocusOwner() == filter);

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        robot.interact(table::requestFocus);
        fire(robot, KeyCode.DIGIT2);
        UiTestSupport.awaitNode(stage, "#queryField");
        TextField query = robot.lookup("#queryField").queryAs(TextField.class);
        fire(robot, KeyCode.F);
        UiTestSupport.awaitFx(() -> query.getScene().getFocusOwner() == query);
    }

    @Test
    void shiftCmdRunsTheUpdateCheckOnce(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null);
        int before = gateway.installedCallCount();

        fireAsync(robot, KeyCode.R, true);
        UiTestSupport.confirmSyncConsent(robot);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.installedCallCount() > before);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.privilegedCommands.size() == 1);
        assertEquals(java.util.List.of(java.util.List.of("sync")),
                gateway.privilegedCommands.get(0),
                "Shift+Cmd+R runs exactly one privileged check");
    }

    @Test
    void focusedTextFieldAllowsRouteChordsAndBlocksTableActions(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#filterField");
        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        robot.interact(() -> {
            filter.requestFocus();
            filter.setText("zlib");
        });
        int installs = gateway.installedCallCount();

        fire(robot, KeyCode.DIGIT2);
        UiTestSupport.awaitNode(stage, "#queryField");
        assertEquals("zlib", UiTestSupport.onFx(filter::getText),
                "routing leaves the typed query untouched");
        TextField query = robot.lookup("#queryField").queryAs(TextField.class);
        assertTrue(UiTestSupport.onFx(() -> query.getScene().getFocusOwner() == query),
                "Search entry keeps the field focused");

        fire(robot, KeyCode.BACK_SPACE);
        fire(robot, KeyCode.R);
        UiTestSupport.awaitFx(() -> query.getText().isEmpty());
        assertEquals(installs, gateway.installedCallCount(),
                "destructive table chords stay inert inside a text field");
        assertNull(UiTestSupport.node(stage, "#operationDialog"));
        assertNull(UiTestSupport.onFx(() -> menuItem(robot, "menuInstalled").getAccelerator()),
                "the native menu key equivalent is dropped while a field owns the key");

        fire(robot, KeyCode.DIGIT1);
        UiTestSupport.awaitNode(stage, "#portsTable");
        assertNull(UiTestSupport.node(stage, "#queryField"), "Cmd+1 routes back from Search");
        UiTestSupport.awaitFx(() -> menuItem(robot, "menuInstalled").getAccelerator() != null);
        assertEquals(new KeyCodeCombination(KeyCode.DIGIT1, KeyCombination.SHORTCUT_DOWN),
                UiTestSupport.onFx(() -> menuItem(robot, "menuInstalled").getAccelerator()));
    }

    private static MenuItem menuItem(FxRobot robot, String id) {
        MenuBar bar = robot.lookup("#menuBar").queryAs(MenuBar.class);
        return bar.getMenus().stream()
                .flatMap(menu -> menu.getItems().stream())
                .filter(item -> id.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing menu item " + id));
    }

    @Test
    void escapeClosesTheDialogThenTheToast(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");
        robot.interact(() -> context.state().toasts().progress("escape-toast", "busy"));
        UiTestSupport.awaitNode(stage, "#toast-escape-toast");
        robot.interact(() -> context.actions().about());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> UiTestSupport.node(stage, "#aboutShell") != null);

        fire(robot, KeyCode.ESCAPE);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> UiTestSupport.node(stage, "#aboutShell") == null);
        assertNotNull(UiTestSupport.node(stage, "#toast-escape-toast"),
                "the toast waits until the dialog is gone");

        fire(robot, KeyCode.ESCAPE);
        UiTestSupport.awaitFx(() -> UiTestSupport.node(stage, "#toast-escape-toast") == null);
    }

    @Test
    void escapeClosesTheContextMenuThenTheToast(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");
        robot.interact(() -> context.state().toasts().progress("ctx-toast", "busy"));
        UiTestSupport.awaitNode(stage, "#toast-ctx-toast");
        openRowMenu(robot);

        fire(robot, KeyCode.ESCAPE);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> liveContextMenu() == null);
        assertNotNull(UiTestSupport.node(stage, "#toast-ctx-toast"));

        fire(robot, KeyCode.ESCAPE);
        UiTestSupport.awaitFx(() -> UiTestSupport.node(stage, "#toast-ctx-toast") == null);
    }

    @Test
    void cmdCCopiesThePortNameWhileTheRowMenuIsOpen(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");
        ContextMenu menu = openRowMenu(robot);

        robot.interact(() -> Event.fireEvent(menu.getScene(), shortcutEvent(KeyCode.C, false)));

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> liveContextMenu() == null);
        assertEquals("zlib", UiTestSupport.onFx(
                () -> Clipboard.getSystemClipboard().getString()));
    }

    private void fire(FxRobot robot, KeyCode code) {
        fire(robot, code, false);
    }

    /** Headless-safe: the chord is delivered to the shell scene, no real keyboard needed. */
    private void fire(FxRobot robot, KeyCode code, boolean shift) {
        robot.interact(() -> {
            Scene scene = stage.getScene();
            Event.fireEvent(scene, shortcutEvent(code, shift));
        });
    }

    /** Fire a chord that opens a modal confirmation; the caller drives the dialog next. */
    private void fireAsync(FxRobot robot, KeyCode code, boolean shift) {
        javafx.application.Platform.runLater(() -> Event.fireEvent(stage.getScene(),
                shortcutEvent(code, shift)));
    }

    private static KeyEvent shortcutEvent(KeyCode code, boolean shift) {
        boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, shift, !mac, false, mac);
    }

    private ContextMenu openRowMenu(FxRobot robot) throws Exception {
        robot.lookup("#portsTable").queryAs(TableView.class);
        TableRow<?> row = robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(cell -> cell.getItem() instanceof PortRow)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no port row"));
        robot.interact(() -> Event.fireEvent(row, new ContextMenuEvent(
                ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 40, 40, false,
                new PickResult(row, 0, 0))));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> liveContextMenu() != null);
        return liveContextMenu();
    }

    private static ContextMenu liveContextMenu() {
        return Window.getWindows().stream()
                .filter(ContextMenu.class::isInstance)
                .filter(Window::isShowing)
                .map(ContextMenu.class::cast)
                .findFirst()
                .orElse(null);
    }

}
