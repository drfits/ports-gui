package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Right-click menu on an installed row: selection, prototype items, dismissal and copying. */
@ExtendWith(ApplicationExtension.class)
class PortContextMenuUiTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-context-menu");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void rightClickSelectsTheRowAndShowsThePrototypeMenu(FxRobot robot) throws Exception {
        TableView<?> table = table(robot);
        TableRow<?> row = rowFor(robot, "zlib", true);
        ContextMenu menu = open(robot, row);

        assertSame(row.getItem(), table.getSelectionModel().getSelectedItem());
        assertEquals(8, menu.getItems().size(), "6 items and 2 separators (no Activate)");
        assertEquals(List.of("ctxUpgrade", "ctxUninstall", "ctxMark",
                        "ctxCopyName", "ctxCopyBuild", "ctxReveal"),
                menu.getItems().stream()
                        .filter(item -> !(item instanceof SeparatorMenuItem))
                        .map(MenuItem::getId)
                        .toList());
        assertTrue(menu.getItems().get(2) instanceof SeparatorMenuItem);
        assertTrue(menu.getItems().get(6) instanceof SeparatorMenuItem);

        MenuItem upgrade = item(menu, "ctxUpgrade");
        assertEquals("Upgrade to 1.3.2_0", upgrade.getText());
        assertFalse(upgrade.isDisable());
        MenuItem mark = item(menu, "ctxMark");
        assertEquals("Mark as Dependency", mark.getText());
        CustomMenuItem copyName = (CustomMenuItem) item(menu, "ctxCopyName");
        assertEquals("Copy Port Name", copyName.getContent().getAccessibleText());
        assertEquals("⌘C", ((Label) ((HBox) copyName.getContent()).getChildren().get(2)).getText());
    }

    @Test
    void secondRightClickReplacesTheMenuInsteadOfStacking(FxRobot robot) throws Exception {
        ContextMenu first = open(robot, rowFor(robot, "aom", true));
        assertEquals(List.of("ctxUninstall", "ctxMark", "ctxCopyName", "ctxCopyBuild", "ctxReveal"),
                first.getItems().stream()
                        .filter(entry -> !(entry instanceof SeparatorMenuItem))
                        .map(MenuItem::getId)
                        .toList(),
                "aom 3.15.3_0 is up to date and active: no Upgrade or Activate row");

        ContextMenu second = open(robot, rowFor(robot, "zlib", true));
        assertNotSame(first, second);
        assertEquals(1, showingMenus().size(), "exactly one popup may exist");
        assertSame(second, showingMenus().get(0));
        assertEquals("Upgrade to 1.3.2_0", item(second, "ctxUpgrade").getText());
        assertFalse(first.isShowing(), "the previous menu is hidden");
        assertTrue(rowFor(robot, "zlib", true).isSelected());
    }

    @Test
    void realPressThenContextMenuRequestKeepsOnlyTheNewMenu(FxRobot robot) throws Exception {
        ContextMenu first = open(robot, rowFor(robot, "aom", true));
        TableRow<?> target = rowFor(robot, "zlib", true);
        press(robot, target);
        assertFalse(first.isShowing(), "the capture filter hides the old menu on the press");
        robot.interact(() -> Event.fireEvent(target, new ContextMenuEvent(
                ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 40, 40, false,
                new PickResult(target, 0, 0))));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> contextMenu() != null);
        assertEquals(1, showingMenus().size());
        assertTrue(item(contextMenu(), "ctxUpgrade").getText().startsWith("Upgrade to"));
    }

    @Test
    void outsidePressHidesTheMenuAcrossTheWindow(FxRobot robot) throws Exception {
        for (String target : List.of("#checkUpdatesButton", "#filterField", "#inspectorScroll",
                "#statusBar")) {
            open(robot, rowFor(robot, "zlib", true));
            press(robot, robot.lookup(target).query());
            assertNull(contextMenu(), target + " must dismiss the row menu");
        }
    }

    @Test
    void scrollHidesTheMenu(FxRobot robot) throws Exception {
        open(robot, rowFor(robot, "zlib", true));
        TableView<?> table = table(robot);
        robot.interact(() -> Event.fireEvent(table, new ScrollEvent(ScrollEvent.SCROLL,
                10, 10, 10, 10, false, false, false, false, false, false,
                0, 40, 0, 40, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null)));
        assertNull(contextMenu(), "a table scroll dismisses the row menu");
    }

    @Test
    void escapeHidesTheMenu(FxRobot robot) throws Exception {
        open(robot, rowFor(robot, "zlib", true));
        robot.interact(() -> table(robot).fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.ESCAPE, false, false, false, false)));
        assertNull(contextMenu(), "Escape runs the shell overlay chain");
    }

    @Test
    void keyboardMenuOpensOnTheSelectionAndDismissesTheSameWay(FxRobot robot) throws Exception {
        TableRow<?> row = rowFor(robot, "zlib", true);
        robot.interact(() -> {
            row.getTableView().getSelectionModel().select(row.getIndex());
            Event.fireEvent(table(robot), new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                    KeyCode.F10, true, false, false, false));
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> contextMenu() != null);
        assertTrue(item(contextMenu(), "ctxUpgrade").getText().startsWith("Upgrade to"));

        press(robot, robot.lookup("#statusBar").query());
        assertNull(contextMenu());
    }

    @Test
    void routeSwitchHidesTheMenuAndHooksSurviveTheRoundTrip(FxRobot robot) throws Exception {
        open(robot, rowFor(robot, "zlib", true));
        robot.interact(() -> robot.lookup("#searchButton")
                .queryAs(javafx.scene.control.Button.class).fire());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> contextMenu() == null);

        robot.interact(() -> robot.lookup("#portsButton")
                .queryAs(javafx.scene.control.Button.class).fire());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#portsTable").tryQuery().isPresent());
        assertNull(contextMenu(), "returning to Installed keeps the menu closed");
        open(robot, rowFor(robot, "zlib", true));
        press(robot, robot.lookup("#statusBar").query());
        assertNull(contextMenu(), "the re-attached hooks still dismiss");
    }

    @Test
    void repeatedRightClicksKeepAtMostOneMenuAndLeaveNoPopupBehind(FxRobot robot) throws Exception {
        for (int i = 0; i < 10; i++) {
            open(robot, rowFor(robot, i % 2 == 0 ? "zlib" : "aom", true));
            assertEquals(1, showingMenus().size(), "open #" + i + " stacked a popup");
        }
        press(robot, robot.lookup("#statusBar").query());
        assertEquals(0, showingMenus().size());
    }

    @Test
    void copyItemsPutTheExactTextOnTheClipboardAndFocusReturns(FxRobot robot) throws Exception {
        ContextMenu menu = open(robot, rowFor(robot, "zlib", true));
        robot.interact(() -> {
            item(menu, "ctxCopyName").fire();
            menu.hide();
        });
        assertEquals("zlib", clipboardText(robot));

        ContextMenu build = open(robot, rowFor(robot, "zlib", true));
        robot.interact(() -> {
            item(build, "ctxCopyBuild").fire();
            build.hide();
        });
        assertEquals("zlib @1.3.1_0", clipboardText(robot));

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table(robot).isFocused());
    }

    private static String clipboardText(FxRobot robot) {
        String[] text = new String[1];
        robot.interact(() -> text[0] = Clipboard.getSystemClipboard().getString());
        return text[0];
    }

    @Test
    void markRunsUnsetRequestedForARequestedPort(FxRobot robot) throws Exception {
        ContextMenu menu = open(robot, rowFor(robot, "zlib", true));
        assertEquals("Mark as Dependency", item(menu, "ctxMark").getText());

        robot.interact(() -> item(menu, "ctxMark").fire());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !gateway.privilegedCommands.isEmpty());

        assertEquals(List.of(List.of("unsetrequested", "zlib")),
                gateway.privilegedCommands.get(0));
    }

    private ContextMenu open(FxRobot robot, TableRow<?> row) throws Exception {
        ContextMenu previous = contextMenu();
        robot.interact(() -> Event.fireEvent(row, new ContextMenuEvent(
                ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 40, 40, false,
                new PickResult(row, 0, 0))));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            ContextMenu now = contextMenu();
            return now != null && now != previous;
        });
        return contextMenu();
    }

    private static void press(FxRobot robot, Node target) {
        robot.interact(() -> Event.fireEvent(target, new MouseEvent(MouseEvent.MOUSE_PRESSED,
                0, 0, 40, 40, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, false, false, true, null)));
    }

    private static List<ContextMenu> showingMenus() {
        return Window.getWindows().stream()
                .filter(ContextMenu.class::isInstance)
                .filter(Window::isShowing)
                .map(ContextMenu.class::cast)
                .toList();
    }

    private static ContextMenu contextMenu() {
        return showingMenus().stream().findFirst().orElse(null);
    }

    private static MenuItem item(ContextMenu menu, String id) {
        return menu.getItems().stream()
                .filter(item -> id.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing menu item " + id));
    }

    private static TableView<?> table(FxRobot robot) {
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }

    private static TableRow<?> rowFor(FxRobot robot, String name, boolean active) {
        return robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(row -> row.getItem() instanceof PortRow port
                        && port.name().equals(name) && port.active() == active)
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing row " + name + " " + active));
    }
}
