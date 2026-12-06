package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.Typography;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.skin.TableColumnHeader;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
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
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class PortsTableUiTest {

    private Path home;
    private Stage stage;
    private AppContext context;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-table");
    }

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void singleLineRowShowsTileNameMarkersAndVersion(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of("zlib"));

        awaitRow(robot, "zlib", true);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                label(row(robot, "zlib", true), ".row-marker-homebrew").isVisible());
        TableRow<?> zlib = awaitRow(robot, "zlib", true);
        assertEquals(34, UiTestSupport.onFx(() -> table(robot).getFixedCellSize()));
        assertEquals("Z", label(zlib, ".port-row-avatar").getText());
        assertEquals("zlib", label(zlib, ".port-row-name").getText());
        assertEquals("zlib", label(zlib, ".port-row-name").getTooltip().getText());
        assertNull(zlib.lookup(".port-row-desc"), "descriptions live in the inspector only");
        assertTrue(label(zlib, ".row-marker-homebrew").isVisible());
        assertEquals("HB", label(zlib, ".row-marker-homebrew").getText());
        assertTrue(label(zlib, ".row-marker-update").isVisible(), "an update shows U");
        assertEquals("U", label(zlib, ".row-marker-update").getText());
        assertEquals("Update available: 1.3.1_0 -> 1.3.2_0",
                label(zlib, ".row-marker-update").getTooltip().getText());
        assertEquals("Also installed via Homebrew",
                label(zlib, ".row-marker-homebrew").getTooltip().getText());
        assertEquals("1.3.1_0 → 1.3.2_0", label(zlib, ".version-label").getText());
        assertEquals("1.3.1_0 → 1.3.2_0", label(zlib, ".version-label").getTooltip().getText());

        TableRow<?> aom = awaitRow(robot, "aom", true);
        assertFalse(label(aom, ".row-marker-homebrew").isVisible());
        assertFalse(label(aom, ".row-marker-update").isVisible(),
                "an active current build carries no marker");
        assertFalse(label(aom, ".row-marker-inactive").isVisible());
    }

    @Test
    void rowsSpeakOneSentenceWithNameVersionAndState(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of("zlib"));

        TableRow<?> zlib = awaitRow(robot, "zlib", true);
        assertEquals("zlib, version 1.3.1_0, update available to 1.3.2_0",
                zlib.getAccessibleText());
        TableRow<?> aom = awaitRow(robot, "aom", true);
        assertEquals("aom, version 3.15.3_0, active and up to date",
                aom.getAccessibleText());
    }

    @Test
    void inactiveBuildsShowTheGrayMarker(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.dependency(), Set.of());

        robot.interact(() -> {
            robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class).setSelected(false);
            robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class).setSelected(false);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table(robot).getItems().size() == 4);

        TableRow<?> libpng = awaitRow(robot, "libpng", true);
        assertFalse(label(libpng, ".row-marker-inactive").isVisible());
        assertNull(libpng.lookup(".row-badge.dep-chip"), "the Type column is gone");

        TableRow<?> inactiveAom = awaitRow(robot, "aom", false);
        assertTrue(label(inactiveAom, ".row-marker-inactive").isVisible());
        assertEquals("N/A", label(inactiveAom, ".row-marker-inactive").getText());
        assertEquals("Inactive build kept for rollback.",
                label(inactiveAom, ".row-marker-inactive").getTooltip().getText());
    }

    @Test
    void keyboardDrivesSelectionInspectorAndRowMenu(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of());
        TableView<?> table = table(robot);
        awaitRow(robot, "zlib", true);
        robot.interact(() -> {
            table.requestFocus();
            context.state().inspectorOpen().set(false);
        });
        UiTestSupport.awaitFx(table::isFocused);

        robot.push(KeyCode.DOWN);
        assertEquals(0, selectedIndex(robot));
        robot.push(KeyCode.DOWN);
        assertEquals(1, selectedIndex(robot));
        int last = UiTestSupport.onFx(() -> table.getItems().size() - 1);
        robot.push(KeyCode.END);
        assertEquals(last, selectedIndex(robot));
        robot.push(KeyCode.DOWN);
        assertEquals(last, selectedIndex(robot), "Down clamps at the last row");
        robot.push(KeyCode.HOME);
        assertEquals(0, selectedIndex(robot));
        robot.push(KeyCode.UP);
        assertEquals(0, selectedIndex(robot), "Up clamps at the first row");
        assertTrue(UiTestSupport.onFx(() -> table.getPseudoClassStates()
                .contains(PseudoClass.getPseudoClass("focused"))));

        PortRow first = UiTestSupport.onFx(
                () -> (PortRow) table.getSelectionModel().getSelectedItem());
        robot.push(KeyCode.SPACE);
        UiTestSupport.awaitFx(() -> context.state().inspectorOpen().get());
        UiTestSupport.awaitFx(() -> first.name().equals(
                ((Label) robot.lookup("#inspectorName").query()).getText()));
        robot.interact(() -> context.state().inspectorOpen().set(false));
        robot.push(KeyCode.ENTER);
        UiTestSupport.awaitFx(() -> context.state().inspectorOpen().get());

        fireMenuKey(robot, table, KeyCode.F10, true);
        ContextMenu menu = awaitContextMenu();
        assertSame(first, table.getSelectionModel().getSelectedItem());
        assertTrue(menu.getItems().stream().anyMatch(item -> "ctxUpgrade".equals(item.getId())));
        robot.interact(menu::hide);

        fireMenuKey(robot, table, KeyCode.CONTEXT_MENU, false);
        awaitContextMenu();
        robot.interact(() -> List.copyOf(Window.getWindows()).stream()
                .filter(ContextMenu.class::isInstance)
                .forEach(Window::hide));
    }

    @Test
    void markersHugTheirTextInsideTheCell(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of("zlib"));

        TableRow<?> zlib = awaitRow(robot, "zlib", true);
        Label update = label(zlib, ".row-marker-update");
        assertNotNull(update);
        assertTrue(update.getStyleClass().contains("row-marker"));
        assertTrue(compactInsideCell(update), "U must not stretch");

        Label homebrew = label(zlib, ".row-marker-homebrew");
        assertTrue(compactInsideCell(homebrew), "HB must not stretch");
    }

    @Test
    void tableHasThreeColumnsWithThePrototypeWidths(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of("zlib"));
        awaitRow(robot, "zlib", true);
        TableView<?> table = table(robot);

        assertEquals(3, UiTestSupport.onFx(() -> table.getColumns().size()));
        assertEquals(List.of("Port", "Version", "Installed"),
                UiTestSupport.onFx(() -> table.getColumns().stream()
                        .map(TableColumn::getText).toList()));
        assertEquals(List.of(340.0, 190.0, 130.0),
                UiTestSupport.onFx(() -> table.getColumns().stream()
                        .map(TableColumn::getPrefWidth).toList()));
        assertEquals(List.of(54.0, 190.0, 130.0),
                UiTestSupport.onFx(() -> table.getColumns().stream()
                        .map(TableColumn::getMinWidth).toList()));
    }

    @Test
    void cornerClipIsAnInsetArcTenRectangleThatFollowsResize(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of("zlib"));
        awaitRow(robot, "zlib", true);
        TableView<?> table = table(robot);

        javafx.scene.shape.Rectangle clip =
                (javafx.scene.shape.Rectangle) UiTestSupport.onFx(table::getClip);
        assertNotNull(clip);
        assertEquals(10, UiTestSupport.onFx(clip::getArcWidth));
        assertEquals(10, UiTestSupport.onFx(clip::getArcHeight));
        assertEquals(1, UiTestSupport.onFx(clip::getX));
        assertEquals(1, UiTestSupport.onFx(clip::getY));
        assertEquals(UiTestSupport.onFx(table::getWidth) - 2,
                UiTestSupport.onFx(clip::getWidth), 1.0);

        double before = UiTestSupport.onFx(clip::getWidth);
        double tableBefore = UiTestSupport.onFx(table::getWidth);
        robot.interact(() -> {
            table.setMaxWidth(tableBefore - 120);
            table.setPrefWidth(tableBefore - 120);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitFx(() -> table.getWidth() < tableBefore);
        robot.interact(() -> stage.getScene().getRoot().layout());
        assertTrue(UiTestSupport.onFx(clip::getWidth) < before,
                "the clip follows the table width on resize");
        assertEquals(UiTestSupport.onFx(table::getWidth) - 2,
                UiTestSupport.onFx(clip::getWidth), 1.0);
    }

    @Test
    void versionUsesTheResolvedMonoTokenAndInstalledIsRightAligned(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of("zlib"));
        TableRow<?> zlib = awaitRow(robot, "zlib", true);

        String mono = UiTestSupport.onFx(() -> Typography.families().mono());
        String family = UiTestSupport.onFx(() -> label(zlib, ".version-label")
                .getFont().getFamily());
        assertEquals(mono, family);
        assertEquals("1.3.1_0 → 1.3.2_0", label(zlib, ".version-label").getText());

        TableCell<?, ?> date = UiTestSupport.onFx(() -> {
            Node node = zlib.lookup(".installed-date");
            return node instanceof TableCell<?, ?> cell ? cell : null;
        });
        assertNotNull(date);
        assertEquals(javafx.geometry.Pos.CENTER_RIGHT,
                UiTestSupport.onFx(date::getAlignment));
    }

    @Test
    void headerClickCyclesAscendingAndDescendingWithAVisibleArrow(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of("zlib"));
        awaitRow(robot, "zlib", true);
        TableView<?> table = table(robot);
        TableColumn<?, ?> port = table.getColumns().get(0);
        TableColumnHeader header = header(robot, port);

        robot.clickOn(header);
        UiTestSupport.awaitFx(() -> !table.getSortOrder().isEmpty()
                && port.getSortType() == TableColumn.SortType.ASCENDING);
        Node arrow = UiTestSupport.onFx(() -> header.lookup(".arrow"));
        assertNotNull(arrow);
        assertTrue(UiTestSupport.onFx(arrow::isVisible));
        assertEquals("aom", firstItem(robot));

        robot.clickOn(header);
        UiTestSupport.awaitFx(() -> port.getSortType() == TableColumn.SortType.DESCENDING);
        assertTrue(UiTestSupport.onFx(arrow::isVisible));
        assertEquals("zlib", firstItem(robot));

        robot.clickOn(header);
        UiTestSupport.awaitFx(() -> !table.getSortOrder().isEmpty()
                && port.getSortType() == TableColumn.SortType.ASCENDING);
        assertEquals("aom", firstItem(robot));
    }

    @Test
    void hoverRevealsRowActionsWhichOpensTheSameMenuAsRightClick(FxRobot robot) throws Exception {
        open(robot, FakePortsGateway.standard(), Set.of("zlib"));
        TableRow<?> zlib = awaitRow(robot, "zlib", true);

        int rightClickItems = UiTestSupport.onFx(() -> {
            Event.fireEvent(zlib, new javafx.scene.input.ContextMenuEvent(
                    javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                    0, 0, 40, 40, false,
                    new javafx.scene.input.PickResult(zlib, 0, 0)));
            return awaitContextMenuNow().getItems().size();
        });
        robot.interact(() -> List.copyOf(Window.getWindows()).stream()
                .filter(ContextMenu.class::isInstance)
                .forEach(Window::hide));

        Button actions = UiTestSupport.onFx(() -> (Button) zlib.lookup(".row-actions"));
        assertNotNull(actions);
        robot.moveTo(zlib);
        UiTestSupport.awaitFx(actions::isVisible);
        assertTrue(UiTestSupport.onFx(() -> actions.getWidth() >= 20
                && actions.getHeight() >= 20));
        assertFalse(UiTestSupport.onFx(() -> actions.getAccessibleText().isBlank()));

        robot.interact(actions::fire);
        ContextMenu menu = awaitContextMenu();
        assertEquals(rightClickItems, UiTestSupport.onFx(() -> menu.getItems().size()));
        robot.interact(menu::hide);
    }

    private static ContextMenu awaitContextMenuNow() {
        return Window.getWindows().stream()
                .filter(ContextMenu.class::isInstance)
                .map(ContextMenu.class::cast)
                .filter(Window::isShowing)
                .findFirst()
                .orElseThrow();
    }

    private static boolean compactInsideCell(Label marker) {
        double width = UiTestSupport.onFx(marker::getWidth);
        double pref = UiTestSupport.onFx(() -> marker.prefWidth(-1));
        return width > 0 && width + 0.5 >= pref;
    }

    private static TableColumnHeader header(FxRobot robot, TableColumn<?, ?> column) {
        return robot.lookup(".column-header").queryAll().stream()
                .filter(TableColumnHeader.class::isInstance)
                .map(TableColumnHeader.class::cast)
                .filter(candidate -> candidate.getTableColumn() == column)
                .findFirst()
                .orElseThrow();
    }

    private static String firstItem(FxRobot robot) {
        return UiTestSupport.onFx(() -> {
            Object item = table(robot).getItems().get(0);
            return item instanceof PortRow row ? row.name() : null;
        });
    }

    private static int selectedIndex(FxRobot robot) {
        return UiTestSupport.onFx(
                () -> table(robot).getSelectionModel().getSelectedIndex());
    }

    private static void fireMenuKey(FxRobot robot, TableView<?> table, KeyCode code,
                                    boolean shift) {
        robot.interact(() -> Event.fireEvent(table, new KeyEvent(
                KeyEvent.KEY_PRESSED, "", "", code, shift, false, false, false)));
    }

    private static ContextMenu awaitContextMenu() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> Window.getWindows().stream()
                .anyMatch(window -> window instanceof ContextMenu && window.isShowing()));
        return Window.getWindows().stream()
                .filter(ContextMenu.class::isInstance)
                .map(ContextMenu.class::cast)
                .filter(Window::isShowing)
                .findFirst()
                .orElseThrow();
    }

    private void open(FxRobot robot, FakePortsGateway gateway, Set<String> homebrew) {
        gateway.setHomebrewConflicts(homebrew);
        robot.interact(() -> context =
                UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway));
    }

    private static TableView<?> table(FxRobot robot) {
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }

    private static TableRow<?> awaitRow(FxRobot robot, String name, boolean active)
            throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> row(robot, name, active) != null);
        WaitForAsyncUtils.waitForFxEvents();
        return row(robot, name, active);
    }

    private static TableRow<?> row(FxRobot robot, String name, boolean active) {
        return robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(candidate -> candidate.getItem() instanceof PortRow port
                        && port.name().equals(name) && port.active() == active)
                .findFirst()
                .orElse(null);
    }

    private static Label label(TableRow<?> row, String selector) {
        return (Label) row.lookup(selector);
    }

}
