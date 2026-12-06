package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.config.Theme;
import com.drfits.ports.portsgui.ui.AboutModel;
import javafx.application.Application;
import javafx.geometry.Bounds;
import javafx.event.Event;
import javafx.scene.Parent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class ShellTest {

    private Path home;
    private AppContext context;

    @Start
    void start(Stage stage) throws IOException {
        home = Files.createTempDirectory("ports-gui-shell");
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void installedRouteIsActiveAndSearchOpensTheSearchView(FxRobot robot) throws Exception {
        Button installed = robot.lookup("#portsButton").queryAs(Button.class);
        assertFalse(installed.isDisabled());
        assertTrue(installed.getStyleClass().contains("active"));
        Button search = robot.lookup("#searchButton").queryAs(Button.class);
        assertFalse(search.isDisabled());
        assertFalse(robot.lookup("#settingsButton").queryAs(Button.class).isDisabled());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#portsTable").tryQuery().isPresent());

        robot.interact(search::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#queryField").tryQuery().isPresent());
        assertNotNull(robot.lookup("#queryField").queryAs(TextField.class));
        assertTrue(search.getStyleClass().contains("active"));
        assertFalse(installed.getStyleClass().contains("active"));

        robot.interact(installed::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#portsTable").tryQuery().isPresent());
    }

    @Test
    void sidebarShowsLibraryLabelChipsLiveCountsAndTheGuardSeam(FxRobot robot) throws Exception {
        assertEquals("Library", robot.lookup("#libraryLabel").queryAs(Label.class).getText());
        assertTrue(robot.lookup(".nav-hint").tryQuery().isEmpty());

        Button installed = robot.lookup("#portsButton").queryAs(Button.class);
        Button search = robot.lookup("#searchButton").queryAs(Button.class);
        Button guard = robot.lookup("#guardButton").queryAs(Button.class);
        Button settings = robot.lookup("#settingsButton").queryAs(Button.class);
        for (Button button : new Button[]{installed, search, guard, settings}) {
            assertInstanceOf(HBox.class, button.getGraphic());
            assertEquals(FontIcon.class,
                    ((HBox) button.getGraphic()).getChildren().get(0).getClass());
        }
        assertEquals("⌘2", robot.lookup("#searchButtonChip").queryAs(Label.class).getText());
        assertEquals("⌘3", robot.lookup("#guardButtonChip").queryAs(Label.class).getText());
        assertEquals("⌘,", robot.lookup("#settingsButtonChip").queryAs(Label.class).getText());
        assertTrue(robot.lookup("#portsButtonChip").tryQuery().isEmpty());

        Label guardCount = robot.lookup("#guardButtonCount").queryAs(Label.class);
        assertFalse(guardCount.isVisible());
        assertFalse(guardCount.isManaged());
        assertTrue(robot.lookup("#portsButtonCount").tryQuery().isEmpty(),
                "the Installed sidebar row carries no port-count badge");
        assertFalse(guard.isDisabled());
        assertFalse(settings.isDisabled());

        robot.interact(() -> context.state().guardWarningCount().set(2));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, guardCount::isVisible);
        assertEquals("2", guardCount.getText());

        robot.interact(guard::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#guardScreen").tryQuery().isPresent());
        assertTrue(guard.getStyleClass().contains("active"));
        assertFalse(installed.getStyleClass().contains("active"));

        robot.interact(() -> context.state().guardWarningCount().set(0));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !guardCount.isVisible());
    }

    @Test
    void collapsedSidebarKeepsALargeIconRailWithTooltips(FxRobot robot) throws Exception {
        VBox sidebar = robot.lookup("#sidebar").queryAs(VBox.class);
        Button toggle = robot.lookup("#sidebarToggle").queryAs(Button.class);
        Button installed = robot.lookup("#portsButton").queryAs(Button.class);
        assertTrue(UiTestSupport.onFx(() -> installed.lookup(".nav-title").isVisible()));

        robot.interact(toggle::fire);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(UiTestSupport.onFx(() -> sidebar.getStyleClass().contains("rail")));
        assertEquals(56, UiTestSupport.onFx(sidebar::getWidth), 0.5, "56 px icon rail");
        for (String id : new String[]{"#portsButton", "#searchButton", "#guardButton",
                "#settingsButton"}) {
            Button button = robot.lookup(id).queryAs(Button.class);
            assertFalse(UiTestSupport.onFx(() -> button.lookup(".nav-title").isVisible()), id);
            assertTrue(UiTestSupport.onFx(() -> button.lookup(".nav-icon").isVisible()), id);
            assertEquals(20, UiTestSupport.onFx(
                    () -> ((org.kordamp.ikonli.javafx.FontIcon) button.lookup(".nav-icon"))
                            .getIconSize()), id + " keeps a large glyph");
            assertNotNull(UiTestSupport.onFx(button::getTooltip), id + " names itself on hover");
            assertEquals(UiTestSupport.onFx(button::getText),
                    UiTestSupport.onFx(button::getTooltip).getText(), id + " tooltip is the title");
        }
        assertFalse(robot.lookup("#libraryLabel").queryAs(Label.class).isVisible());
        assertFalse(robot.lookup("#sidebarFooterRow").queryAs(HBox.class).isVisible());

        robot.interact(toggle::fire);
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(UiTestSupport.onFx(() -> sidebar.getStyleClass().contains("rail")));
        assertTrue(UiTestSupport.onFx(() -> installed.lookup(".nav-title").isVisible()));
    }

    @Test
    void sidebarFooterShowsTheHintCardAndHidesOnShortWindows(FxRobot robot) throws Exception {
        VBox sidebar = robot.lookup("#sidebar").queryAs(VBox.class);
        VBox card = robot.lookup("#masterDetailCard").queryAs(VBox.class);
        Label title = robot.lookup("#masterDetailTitle").queryAs(Label.class);
        Label body = robot.lookup("#masterDetailBody").queryAs(Label.class);
        Label version = robot.lookup("#sidebarVersionLabel").queryAs(Label.class);

        assertTrue(card.isVisible());
        assertTrue(card.isManaged());
        assertEquals("Master–detail", title.getText());
        assertTrue(body.getText().startsWith("Select a port to inspect builds"));
        assertNotNull(title.getGraphic());
        assertEquals("v" + AboutModel.currentVersion(), version.getText());
        assertEquals("Ports GUI", robot.lookup("#sidebarProductLabel").queryAs(Label.class)
                .getText());

        Stage stage = (Stage) sidebar.getScene().getWindow();
        robot.interact(() -> {
            stage.setWidth(820);
            stage.setHeight(380);
            Parent root = stage.getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !card.isVisible());
        assertFalse(card.isManaged(), "hidden card must not reserve space");
        for (String id : new String[]{"#portsButton", "#searchButton", "#guardButton",
                "#settingsButton"}) {
            Button button = robot.lookup(id).queryAs(Button.class);
            assertEquals(32.0, button.getHeight(), 0.5, id + " stays at its full row height");
            assertTrue(button.getWidth() > 0, id + " keeps a width");
        }
        assertTrue(version.isVisible(), "version row survives a short sidebar");

        robot.interact(() -> {
            stage.setWidth(1080);
            stage.setHeight(720);
            Parent root = stage.getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, card::isVisible);
        assertTrue(card.isManaged());
    }

    @Test
    void sidebarMarkerLegendExplainsTheRowTags(FxRobot robot) throws Exception {
        VBox sidebar = robot.lookup("#sidebar").queryAs(VBox.class);
        VBox legend = robot.lookup("#markerLegendCard").queryAs(VBox.class);
        Label title = robot.lookup("#markerLegendTitle").queryAs(Label.class);

        assertTrue(legend.isVisible(), "the legend sits above the hint card");
        assertTrue(legend.isManaged());
        assertEquals("Status", title.getText());
        assertNotNull(title.getGraphic());
        assertEquals("Update", robot.lookup("#markerLegendUpdate").queryAs(Label.class)
                .getText());
        assertEquals("Also installed via Homebrew",
                robot.lookup("#markerLegendHomebrew").queryAs(Label.class).getText());
        assertEquals("Inactive", robot.lookup("#markerLegendInactive").queryAs(Label.class)
                .getText());
        List<String> markers = legend.lookupAll(".row-marker").stream()
                .map(node -> ((Label) node).getText()).toList();
        assertTrue(markers.containsAll(List.of("U", "HB", "N/A")));
        for (Node node : legend.lookupAll(".row-marker")) {
            Label marker = (Label) node;
            assertTrue(UiTestSupport.onFx(marker::getWidth) + 0.5
                            >= UiTestSupport.onFx(() -> marker.prefWidth(-1)),
                    "legend marker " + marker.getText() + " is ellipsized");
        }

        Stage stage = (Stage) sidebar.getScene().getWindow();
        robot.interact(() -> {
            stage.setWidth(820);
            stage.setHeight(380);
            Parent root = stage.getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !legend.isVisible());
        assertFalse(legend.isManaged(), "the legend collapses before the nav shrinks again");
        for (String id : new String[]{"#portsButton", "#searchButton", "#guardButton",
                "#settingsButton"}) {
            assertEquals(32.0,
                    robot.lookup(id).queryAs(Button.class).getHeight(), 0.5,
                    id + " keeps its row height");
        }

        robot.interact(() -> {
            stage.setHeight(720);
            Parent root = stage.getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, legend::isVisible);
        robot.interact(() -> context.i18n().setLocale(Locale.forLanguageTag("ru")));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "Статус".equals(title.getText()));
        assertEquals("Обнов.", robot.lookup("#markerLegendUpdate").queryAs(Label.class)
                .getText());
    }

    @Test
    void statusBarReportsMacPortsVersionCountsAndDisk(FxRobot robot) throws Exception {        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#macPortsLabel").queryAs(Label.class)
                        .getText().equals("MacPorts: 2.12.7"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#installedLabel").queryAs(Label.class)
                        .getText().equals("Apps: 2 (3 total)"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#diskLabel").queryAs(Label.class)
                        .getText().equals("Disk used: 4.5 GB"));

        assertEquals("MacPorts: 2.12.7",
                robot.lookup("#macPortsLabel").queryAs(Label.class).getText());
        assertEquals("Apps: 2 (3 total)",
                robot.lookup("#installedLabel").queryAs(Label.class).getText());
        assertEquals("Disk used: 4.5 GB",
                robot.lookup("#diskLabel").queryAs(Label.class).getText());
    }

    @Test
    void statusBarMetricsEllipsizeAndCarryFullValueTooltips(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#macPortsLabel").queryAs(Label.class)
                        .getText().equals("MacPorts: 2.12.7"));
        Label macPorts = robot.lookup("#macPortsLabel").queryAs(Label.class);
        Label apps = robot.lookup("#installedLabel").queryAs(Label.class);
        Label disk = robot.lookup("#diskLabel").queryAs(Label.class);

        for (Label metric : List.of(macPorts, apps, disk)) {
            assertEquals(OverrunStyle.ELLIPSIS, metric.getTextOverrun(), metric.getId());
            assertEquals(0.0, metric.getMinWidth(), 0.01, metric.getId());
            assertNotNull(metric.getTooltip(), metric.getId());
        }
        assertEquals(macPorts.getText(), macPorts.getTooltip().getText());
        assertEquals(apps.getText(), apps.getTooltip().getText());
        assertTrue(disk.getTooltip().getText().startsWith(disk.getText() + "\n"));
        assertTrue(disk.getTooltip().getText().contains("Installed archives:"));

        HBox metrics = robot.lookup("#footerMetrics").queryAs(HBox.class);
        HBox bar = robot.lookup("#statusBar").queryAs(HBox.class);
        Stage stage = (Stage) bar.getScene().getWindow();
        robot.interact(() -> {
            stage.setWidth(960);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(metrics.getWidth() <= bar.getWidth(), "metrics stay inside the bar");

        Label prefix = robot.lookup("#prefixLabel").queryAs(Label.class);
        assertEquals("/opt/local", UiTestSupport.onFx(prefix::getText));
        assertEquals(10.0, UiTestSupport.onFx(prefix.getFont()::getSize), 0.1);
    }

    @Test
    void statusBarShowsLocalizedIndexStateAndThePrefix(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#indexSyncButton").queryAs(Button.class)
                        .getText().equals("Index synced: unknown"));
        Button index = robot.lookup("#indexSyncButton").queryAs(Button.class);
        assertEquals("Index synced: unknown", index.getText());

        Label prefix = robot.lookup("#prefixLabel").queryAs(Label.class);
        assertEquals("/opt/local", UiTestSupport.onFx(prefix::getText));
        assertTrue(robot.lookup("#languageGlobe").tryQuery().isEmpty(),
                "the status bar carries no language control");

        robot.interact(() -> context.state().indexStamp()
                .set(Instant.now().minus(Duration.ofDays(4))));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> index.getText().startsWith("Index outdated (4d ago)"));
        assertTrue(index.getStyleClass().contains("warn"));
        assertNotNull(index.getTooltip());
        assertTrue(index.getTooltip().getText().startsWith("PortIndex last updated: "));

        HBox notice = robot.lookup("#baseOutdatedNotice").queryAs(HBox.class);
        assertFalse(notice.isVisible());
        robot.interact(() -> context.state().baseOutdated().set(true));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, notice::isVisible);
        assertTrue(robot.lookup("#baseOutdatedLabel").queryAs(Label.class).getText()
                .startsWith("MacPorts base is outdated."));
    }

    @Test
    void installedTableListsEntriesAndFilterNarrowsThem(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#portsTable").queryAs(TableView.class).getItems().size() == 2);

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        assertEquals(2, table.getItems().size());

        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        robot.interact(() -> filter.setText("zlib"));

        assertEquals(1, table.getItems().size());

        robot.interact(() -> filter.setText("nothing-here"));
        assertEquals(0, table.getItems().size());
        assertTrue(robot.lookup("#emptyStateTitle").queryAs(Label.class).isVisible());
    }

    @Test
    void shellToolbarHasNoThemeToggleOrLanguageControls(FxRobot robot) {
        assertTrue(robot.lookup("#themeToggle").tryQuery().isEmpty(),
                "theme follows macOS; no toolbar toggle");
        assertTrue(robot.lookup("#languageSelector").tryQuery().isEmpty(),
                "language moved to Settings");
        assertTrue(robot.lookup("#statusInfoButton").tryQuery().isEmpty(),
                "diagnostics moved to the app menu");
        assertTrue(robot.lookup("#identityBlock").tryQuery().isEmpty(),
                "the in-window identity row is gone");
        assertTrue(robot.lookup("#versionPill").tryQuery().isEmpty());
    }

    @Test
    void tableColumnsMatchThePrototypeAndStayLocked(FxRobot robot) throws Exception {
        waitForRows(robot, 2);
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        var columns = table.getColumns();

        assertEquals(3, columns.size());
        assertEquals("Port", columns.get(0).getText());
        assertEquals("Version", columns.get(1).getText());
        assertEquals("Installed", columns.get(2).getText());
        for (var column : columns) {
            assertFalse(column.isReorderable());
            assertTrue(column.isSortable());
            assertTrue(column.isResizable());
            assertTrue(column.isVisible());
        }
    }

    @Test
    void updateBadgeAndActiveFilterFollowTheData(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#updateAllButton").queryAs(Button.class)
                        .getText().equals("Update All"));
        assertEquals("Update All",
                robot.lookup("#updateAllButton").queryAs(Button.class).getText());

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        waitForRows(robot, 2);
        CheckBox activeOnly = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);
        assertTrue(activeOnly.isSelected());

        robot.clickOn("#activeOnlyCheck");
        assertEquals(3, table.getItems().size());
        robot.clickOn("#activeOnlyCheck");
        assertEquals(2, table.getItems().size());
    }

    @Test
    void contextualActionsFollowTheSelectedRow(FxRobot robot) throws Exception {
        showAllRows(robot);

        for (String id : List.of("#upgradeButton", "#activateButton", "#uninstallButton",
                "#refreshButton")) {
            assertTrue(robot.lookup(id).tryQuery().isEmpty(),
                    id + " must no longer be a toolbar button (#59)");
        }

        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        selectByName(robot, table, "aom");
        ContextMenu aom = openRowMenu(robot, tableRow(robot, "aom"));
        assertFalse(item(aom, "ctxActivate").isDisable(), "aom's inactive build can be activated");
        assertTrue(aom.getItems().stream().noneMatch(entry -> "ctxUpgrade".equals(entry.getId())),
                "aom is up to date, so Upgrade is hidden instead of dimmed");
        robot.interact(aom::hide);

        selectByName(robot, table, "zlib");
        ContextMenu zlib = openRowMenu(robot, tableRow(robot, "zlib"));
        assertFalse(item(zlib, "ctxUpgrade").isDisable(), "zlib has an update");
        assertTrue(zlib.getItems().stream().noneMatch(entry -> "ctxActivate".equals(entry.getId())),
                "zlib's build is already active, so Activate is hidden instead of dimmed");
        assertFalse(item(zlib, "ctxUninstall").isDisable());
        robot.interact(zlib::hide);

        assertTrue(robot.lookup("#inspectorScroll").queryAs(ScrollPane.class).isVisible(),
                "the inspector stays the detailed action surface");
        assertNotNull(robot.lookup("#inspectorName").query(), "the pinned head names the port");
    }

    private ContextMenu openRowMenu(FxRobot robot, TableRow<?> row) throws Exception {
        robot.interact(() -> Event.fireEvent(row, new ContextMenuEvent(
                ContextMenuEvent.CONTEXT_MENU_REQUESTED, 0, 0, 40, 40, false,
                new PickResult(row, 0, 0))));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> rowContextMenu() != null);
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
                .filter(row -> row.getItem() instanceof com.drfits.ports.portsgui.ui.ports.PortRow port
                        && port.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing row " + name));
    }

    /** Selects the first row carrying the port name; the fixture keeps inactive builds inactive. */
    private static void selectByName(FxRobot robot, TableView<?> table, String name) {
        robot.interact(() -> {
            for (int i = 0; i < table.getItems().size(); i++) {
                if (table.getItems().get(i) instanceof com.drfits.ports.portsgui.ui.ports.PortRow row
                        && row.name().equals(name)) {
                    table.getSelectionModel().select(i);
                    return;
                }
            }
            throw new AssertionError("no row for " + name);
        });
    }

    /** Clears both default filters and waits for the reload, so inactive rows are present. */
    private static void showAllRows(FxRobot robot) throws Exception {
        CheckBox activeOnly = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);
        CheckBox requestedOnly = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        robot.interact(() -> {
            activeOnly.setSelected(false);
            requestedOnly.setSelected(false);
        });
        waitForRows(robot, 3);
    }

    private static void waitForRows(FxRobot robot, int expected) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#portsTable").queryAs(TableView.class).getItems().size() == expected);
    }
}
