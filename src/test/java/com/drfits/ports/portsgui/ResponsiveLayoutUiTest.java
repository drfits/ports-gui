package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.config.AppPaths;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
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
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #124: the Installed view holds its 308 px table budget down to the 560 px window minimum. */
@ExtendWith(ApplicationExtension.class)
class ResponsiveLayoutUiTest {

    private static final double EPS = 0.5;

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-responsive");
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        stage.setWidth(1000);
        stage.setHeight(660);
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void everyBreakpointKeepsTheFourColumnsAndTheInspector(FxRobot robot) throws Exception {
        awaitRows(robot);
        assertColumnsFit(robot);
        assertTrue(robot.lookup("#inspectorPane").queryAs(VBox.class).isVisible());
        assertToolbarFits(robot);

        resize(robot, 760, 505);
        assertColumnsFit(robot);
        assertTrue(robot.lookup("#inspectorPane").queryAs(VBox.class).isVisible(),
                "compact keeps the inspector open without a shell sidebar");
        assertFalse(robot.lookup("#inspectorRail").queryAs(VBox.class).isVisible());

        resize(robot, 600, 480);
        assertColumnsFit(robot);
        assertTrue(robot.lookup("#inspectorPane").queryAs(VBox.class).isVisible());
        assertToolbarFits(robot);

        resize(robot, 1000, 660);
        assertColumnsFit(robot);
        assertTrue(robot.lookup("#inspectorPane").queryAs(VBox.class).isVisible());

        resize(robot, 1200, 820);
        assertEquals(320.0, UiTestSupport.onFx(
                () -> robot.lookup("#inspectorPane").queryAs(VBox.class).getWidth()), 1.0,
                "the inspector honours its 320 px pref at 1200");
        assertEquals(28.0, UiTestSupport.onFx(
                () -> robot.lookup("#updateAllButton").queryAs(Button.class).getHeight()), 0.5,
                "the accent primary is 28 px tall");
    }

    @Test
    void scopeRowAndInspectorShareTheRowBelowTheToolbar(FxRobot robot) throws Exception {
        awaitRows(robot);
        Node toolbar = robot.lookup("#portsToolbar").query();
        Node scope = robot.lookup("#scopeRow").query();
        Node table = robot.lookup("#portsTable").query();
        Node inspector = robot.lookup("#inspectorPane").query();
        Bounds toolbarBounds = UiTestSupport.onFx(
                () -> toolbar.localToScene(toolbar.getBoundsInLocal()));
        Bounds scopeBounds = UiTestSupport.onFx(
                () -> scope.localToScene(scope.getBoundsInLocal()));
        Bounds tableBounds = UiTestSupport.onFx(
                () -> table.localToScene(table.getBoundsInLocal()));
        Bounds inspectorBounds = UiTestSupport.onFx(
                () -> inspector.localToScene(inspector.getBoundsInLocal()));

        assertEquals(0.0, scopeBounds.getMinY() - toolbarBounds.getMaxY(), 1.0,
                "no second chrome row between the toolbar and the filter checkboxes");
        assertEquals(0.0, inspectorBounds.getMinY() - toolbarBounds.getMaxY(), 1.0,
                "the inspector starts at the toolbar edge");
        assertTrue(scopeBounds.getMaxX() <= tableBounds.getMaxX() + 1,
                "the scope row stops at the table, never under the inspector");
        assertTrue(scopeBounds.getMaxX() <= inspectorBounds.getMinX() + 0.5,
                "the checkboxes stop at the inspector edge: " + scopeBounds);
    }

    @Test
    void narrowRoundTripKeepsFilterAndSelection(FxRobot robot) throws Exception {
        awaitRows(robot);
        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        robot.interact(() -> filter.setText("zl"));
        awaitRows(robot);
        robot.interact(() -> table(robot).getSelectionModel().select(0));
        String selected = UiTestSupport.onFx(() -> selectedName(robot));
        resize(robot, 760, 505);
        assertEquals("zl", UiTestSupport.onFx(filter::getText), "filter text survives");
        assertEquals(selected, UiTestSupport.onFx(() -> selectedName(robot)),
                "selection survives");
        resize(robot, 1000, 660);
        assertEquals(selected, UiTestSupport.onFx(() -> selectedName(robot)));
    }

    @Test
    void minimumWidthHasNoHorizontalScrollbarAndNoClippedInspectorText(FxRobot robot)
            throws Exception {
        awaitRows(robot);
        robot.interact(() -> {
            robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class).setSelected(false);
            robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class).setSelected(false);
        });
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () ->
                table(robot).getItems().size() == 3);
        robot.interact(() -> context.i18n().setLocale(Locale.forLanguageTag("ru")));
        WaitForAsyncUtils.waitForFxEvents();
        resize(robot, 560, 700);

        TableView<?> table = table(robot);
        assertTrue(UiTestSupport.onFx(table::isVisible));
        List<ScrollBar> tableBars = UiTestSupport.onFx(() -> table.lookupAll(".scroll-bar").stream()
                .filter(ScrollBar.class::isInstance)
                .map(ScrollBar.class::cast)
                .toList());
        assertFalse(tableBars.stream().anyMatch(bar ->
                        bar.getOrientation() == Orientation.HORIZONTAL && bar.isVisible()),
                "no horizontal table scrollbar at 560 px");

        ScrollPane scroll = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        assertEquals(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER,
                UiTestSupport.onFx(scroll::getHbarPolicy));
        assertTrue(UiTestSupport.onFx(scroll::isVisible), "the 220 px inspector stays open");
        assertColumnsFit(robot);
        assertInstalledCellInsideTable(robot);
        assertNarrowCellsReadable(robot);
        Node description = robot.lookup("#inspectorDescription").query();
        assertTrue(UiTestSupport.onFx(description::isVisible));

        VBox pane = robot.lookup("#inspectorPane").queryAs(VBox.class);
        double maxTextRight = UiTestSupport.onFx(() -> description.localToScene(
                description.getBoundsInLocal()).getMaxX());
        double paneRight = UiTestSupport.onFx(
                () -> pane.localToScene(pane.getBoundsInLocal()).getMaxX());
        assertTrue(maxTextRight <= paneRight - 16,
                "text keeps the 18 px right inset plus gutter: " + maxTextRight
                        + " vs " + paneRight);
        assertToolbarFits(robot);
    }

    @Test
    void narrowAutoHidesTheSidebarAndTheHeaderToggleRestoresIt(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW,
                    FakePortsGateway.standard());
        });
        VBox sidebar = robot.lookup("#sidebar").queryAs(VBox.class);
        Button toggle = robot.lookup("#sidebarToggle").queryAs(Button.class);
        assertTrue(UiTestSupport.onFx(toggle::getWidth) >= 20, "toggle stays clickable");
        assertTrue(UiTestSupport.onFx(sidebar::isVisible), "wide keeps the sidebar");

        resize(robot, 600, 480);
        UiTestSupport.awaitFx(() -> !context.state().sidebarVisible().get());
        // Collapsed but not narrow keeps the icon rail; the narrow breakpoint still hides it so the
        // inspector keeps its width.
        assertFalse(UiTestSupport.onFx(sidebar::isVisible), "narrow hides the sidebar");
        assertFalse(UiTestSupport.onFx(sidebar::isManaged), "hidden sidebar frees its width");

        robot.interact(toggle::fire);
        UiTestSupport.awaitFx(() -> context.state().sidebarVisible().get());
        assertTrue(UiTestSupport.onFx(sidebar::isVisible), "a manual toggle wins");
    }

    /** At any width every column is at least its floor and the three widths fit the viewport. */
    private void assertColumnsFit(FxRobot robot) {
        TableView<?> table = table(robot);
        double viewport = UiTestSupport.onFx(() -> table.getWidth()
                - table.getInsets().getLeft() - table.getInsets().getRight());
        double sum = 0;
        for (int index = 0; index < 3; index++) {
            TableColumn<?, ?> column = column(robot, index);
            double width = UiTestSupport.onFx(column::getWidth);
            double min = UiTestSupport.onFx(column::getMinWidth);
            assertTrue(width > 0, "column " + index + " has no width");
            assertTrue(width + 0.5 >= min,
                    "column " + index + " width " + width + " is below its min " + min);
            sum += width;
        }
        assertTrue(sum <= viewport + 1.0,
                "columns sum " + sum + " exceeds the table viewport " + viewport);
    }

    @Test
    void launchAt1200FitsVersionInstalledAndRowMarkers(FxRobot robot) throws Exception {
        Path launchHome = Files.createTempDirectory("ports-gui-launch1200");
        Stage[] holder = new Stage[1];
        AppContext fresh = UiTestSupport.onFx(() -> {
            Stage launch = new Stage();
            holder[0] = launch;
            AppContext context = new AppContext(
                    new AppPaths(OsPlatform.MAC, Map.of(), launchHome),
                    FakePortsGateway.standard(), FakeDiskUsagePort.standard(), null,
                    Locale.ENGLISH, null, null, null);
            context.themeManager().applyInitial();
            Parent root = context.loadView(UiTestSupport.MAIN_VIEW);
            Scene scene = new Scene(root, 1200, 820);
            scene.getStylesheets().add(UiTestSupport.stylesheet());
            launch.setScene(scene);
            launch.show();
            return context;
        });
        Stage launch = holder[0];
        try {
            WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS, () -> {
                TableView<?> table = launch.getScene().getRoot().lookup("#portsTable")
                        instanceof TableView<?> value ? value : null;
                return table != null && table.getItems().size() == 2;
            });
            WaitForAsyncUtils.waitForFxEvents();
            layoutStage(launch);
            TableView<?> table = UiTestSupport.onFx(() -> (TableView<?>) launch.getScene()
                    .getRoot().lookup("#portsTable"));
            assertTrue(UiTestSupport.onFx(() -> table.getColumns().get(1).getWidth()) >= 189.5,
                    "Version keeps its preferred width");
            assertTrue(UiTestSupport.onFx(() -> table.getColumns().get(2).getWidth()) >= 90,
                    "Installed keeps at least 90 px");
            assertTrue(UiTestSupport.onFx(() -> table.getColumns().get(0).getWidth()) >= 240,
                    "Port takes the remainder");
            assertStatusTextFits(labelInRow(launch, "zlib", ".row-marker-update"));
            assertWideDateFits(labelInRow(launch, "zlib", ".installed-date-text"));

            UiTestSupport.onFx(() -> {
                launch.setWidth(1080);
                launch.setHeight(720);
                layoutStage(launch);
                return null;
            });
            WaitForAsyncUtils.waitForFxEvents();
            layoutStage(launch);
            assertStatusTextFits(labelInRow(launch, "zlib", ".row-marker-update"));
            assertWideDateFits(labelInRow(launch, "zlib", ".installed-date-text"));
        } finally {
            UiTestSupport.onFx(() -> {
                fresh.close();
                launch.close();
                return null;
            });
            UiTestSupport.deleteRecursively(launchHome);
        }
    }

    private static void assertStatusTextFits(Label label) {
        double width = UiTestSupport.onFx(label::getWidth);
        double pref = UiTestSupport.onFx(() -> label.prefWidth(-1));
        assertTrue(width + EPS >= pref,
                "status \"" + label.getText() + "\" is ellipsized: label " + width
                        + " < pref " + pref);
    }

    private static void assertWideDateFits(Label label) {
        double width = UiTestSupport.onFx(label::getWidth);
        double pref = UiTestSupport.onFx(() -> label.prefWidth(-1));
        assertTrue(width + EPS >= pref,
                "Installed \"" + label.getText() + "\" is ellipsized: label " + width
                        + " < pref " + pref);
        javafx.scene.control.TableCell<?, ?> cell = UiTestSupport.onFx(() -> {
            Node node = label;
            while (node != null && !(node instanceof javafx.scene.control.TableCell<?, ?>)) {
                node = node.getParent();
            }
            return (javafx.scene.control.TableCell<?, ?>) node;
        });
        assertNotNull(cell, "Installed label is not inside a table cell");
        assertTrue(UiTestSupport.onFx(() -> cell.getText() == null || cell.getText().isEmpty()),
                "Installed cell paints a duplicate text: " + cell.getText());
        assertEquals(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY,
                UiTestSupport.onFx(cell::getContentDisplay));
        assertEquals(1, UiTestSupport.onFx(() -> cell.lookupAll(".installed-date-text").size()),
                "Installed cell must expose exactly one date node");
    }

    private static Label labelInRow(Stage stage, String portName, String selector) {
        return UiTestSupport.onFx(() -> stage.getScene().getRoot()
                .lookupAll(".table-row-cell").stream()
                .filter(javafx.scene.control.TableRow.class::isInstance)
                .map(javafx.scene.control.TableRow.class::cast)
                .filter(row -> row.getItem() instanceof PortRow port
                        && port.name().equals(portName))
                .map(row -> row.lookup(selector))
                .filter(Label.class::isInstance)
                .map(Label.class::cast)
                .findFirst().orElseThrow());
    }

    private static void layoutStage(Stage stage) {
        UiTestSupport.onFx(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            return null;
        });
    }

    /** A real Installed-cell value paints inside the table bounds at 560 px. */
    private static void assertInstalledCellInsideTable(FxRobot robot) {
        Node value = robot.lookup(".installed-date-text").tryQuery().orElse(null);
        assertNotNull(value, "a real row exposes the Installed value");
        Bounds cell = UiTestSupport.onFx(
                () -> value.localToScene(value.getBoundsInLocal()));
        Bounds tableBounds = UiTestSupport.onFx(() -> {
            TableView<?> table = table(robot);
            return table.localToScene(table.getBoundsInLocal());
        });
        assertTrue(cell.getMinX() >= tableBounds.getMinX() - EPS
                        && cell.getMaxX() <= tableBounds.getMaxX() + EPS,
                "Installed value paints outside the table: " + cell + " vs " + tableBounds);
    }

    /** Every rendered cell stays inside its column and never clips without ellipsis + tooltip. */
    private static void assertNarrowCellsReadable(FxRobot robot) {
        TableView<?> table = table(robot);
        double portWidth = column(robot, 0).getWidth();
        List<javafx.scene.control.TableRow> rows = UiTestSupport.onFx(() -> table
                .lookupAll(".table-row-cell").stream()
                .filter(javafx.scene.control.TableRow.class::isInstance)
                .map(javafx.scene.control.TableRow.class::cast)
                .filter(row -> row.getItem() != null && row.isVisible())
                .toList());
        assertFalse(rows.isEmpty(), "no rendered rows at 560 px");
        for (javafx.scene.control.TableRow<?> row : rows) {
            Label name = (Label) row.lookup(".port-row-name");
            assertNotNull(name, "rendered row has no port name");
            assertFalse(UiTestSupport.onFx(name::getText).isBlank(),
                    "rendered port name is empty");
            assertTrue(UiTestSupport.onFx(name::getWidth) > 0,
                    "rendered port name has zero width for " + name.getText());
            assertTrue(UiTestSupport.onFx(name::getWidth) <= portWidth + EPS,
                    "port name overflows its column: " + name.getWidth() + " > " + portWidth);
            assertNotSilentlyClipped(name);

            for (Node marker : row.lookupAll(".row-marker")) {
                if (!UiTestSupport.onFx(marker::isVisible)) {
                    continue;
                }
                assertTrue(UiTestSupport.onFx(() -> marker.getBoundsInParent().getWidth())
                                <= portWidth + EPS,
                        "marker " + marker.getBoundsInParent().getWidth()
                                + " exceeds its " + portWidth + " px column");
                assertStatusTextFits((Label) marker);
            }

            Label version = (Label) row.lookup(".version-label");
            assertNotNull(version);
            assertNotSilentlyClipped(version);
            Label installed = (Label) row.lookup(".installed-date-text");
            assertNotNull(installed);
            assertNotSilentlyClipped(installed);
        }
    }

    private static void assertNotSilentlyClipped(Label label) {
        double width = UiTestSupport.onFx(label::getWidth);
        double pref = UiTestSupport.onFx(() -> label.prefWidth(-1));
        if (width + EPS >= pref) {
            return;
        }
        assertEquals(javafx.scene.control.OverrunStyle.ELLIPSIS,
                UiTestSupport.onFx(label::getTextOverrun),
                label.getId() + " clips without an ellipsis");
        assertTrue(hasTooltip(label), label.getId() + " is clipped without a tooltip");
    }

    private static boolean hasTooltip(Node node) {
        for (Node parent = node; parent != null; parent = parent.getParent()) {
            if (parent instanceof javafx.scene.control.Control control
                    && control.getTooltip() != null) {
                return true;
            }
        }
        return false;
    }

    private void resize(FxRobot robot, double width, double height) {
        robot.interact(() -> {
            stage.setWidth(width);
            stage.setHeight(height);
            layout();
        });
        WaitForAsyncUtils.waitForFxEvents(1);
        robot.interact(this::layout);
    }

    private void layout() {
        Parent root = stage.getScene().getRoot();
        root.applyCss();
        root.layout();
    }

    private static void awaitRows(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(UiTestSupport.TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS,
                () -> {
                    TableView<?> table = robot.lookup("#portsTable").tryQuery()
                            .map(node -> (TableView<?>) node)
                            .orElse(null);
                    return table != null && !table.getItems().isEmpty();
                });
    }

    private static TableView<?> table(FxRobot robot) {
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }

    private static TableColumn<?, ?> column(FxRobot robot, int index) {
        return (TableColumn<?, ?>) table(robot).getColumns().get(index);
    }

    private static String selectedName(FxRobot robot) {
        return table(robot).getSelectionModel().getSelectedItem() instanceof PortRow row
                ? row.name()
                : null;
    }

    /** No toolbar child may paint outside the toolbar, and no two children overlap. */
    private static void assertToolbarFits(FxRobot robot) {
        FlowPane toolbar = robot.lookup("#portsToolbar").queryAs(FlowPane.class);
        Bounds parent = toolbar.localToScene(toolbar.getBoundsInLocal());
        List<Node> children = toolbar.getChildren().stream()
                .filter(child -> child.isVisible() && child.isManaged())
                .toList();
        for (Node child : children) {
            Bounds bounds = child.localToScene(child.getBoundsInLocal());
            assertTrue(bounds.getMinX() >= parent.getMinX() - EPS
                            && bounds.getMaxX() <= parent.getMaxX() + EPS,
                    "toolbar child paints outside its row: " + bounds + " vs " + parent);
        }
        for (int i = 0; i < children.size(); i++) {
            Bounds left = children.get(i).localToScene(children.get(i).getBoundsInLocal());
            for (int j = i + 1; j < children.size(); j++) {
                Bounds right = children.get(j).localToScene(children.get(j).getBoundsInLocal());
                boolean apartHorizontally = left.getMaxX() <= right.getMinX() + EPS
                                || right.getMaxX() <= left.getMinX() + EPS;
                boolean apartVertically = left.getMaxY() <= right.getMinY() + EPS
                                || right.getMaxY() <= left.getMinY() + EPS;
                assertTrue(apartHorizontally || apartVertically,
                        "toolbar children overlap: " + left + " vs " + right);
            }
        }
        assertTrue(toolbar.getWidth() > 0);
    }
}
