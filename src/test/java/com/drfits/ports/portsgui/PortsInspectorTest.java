package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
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
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class PortsInspectorTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-inspector");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void updateAllBadgeKeepsSystemWideCountWithRequestedFilter(FxRobot robot) throws Exception {
        TableView<?> table = waitForRows(robot, 2);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> UiTestSupport.updateAllButton(robot).getText().equals("Update All"));

        robot.clickOn("#activeOnlyCheck");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table.getItems().size() == 3);
        assertEquals("Update All", UiTestSupport.updateAllButton(robot).getText());
        assertTrue(UiTestSupport.updateAllButton(robot).getStyleClass().contains("accent"));
        assertEquals(1, context.state().outdatedTotal().get());

        int callsBefore = gateway.installedCallCount();
        robot.clickOn("#requestedOnlyCheck");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.installedCallCount() > callsBefore);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table.getItems().size() == 3);
        assertEquals("Update All", UiTestSupport.updateAllButton(robot).getText());
        assertEquals(1, context.state().outdatedTotal().get());
    }

    @Test
    void inspectorOpensForSelectedRowAndShowsEmptyStateOnEscape(FxRobot robot) throws Exception {
        ScrollPane inspector = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        TableView<?> table = showAllRows(robot);

        select(robot, table, "zlib");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.isVisible());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorName").queryAs(Label.class).getText().equals("zlib"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorDescription").queryAs(Label.class)
                        .getText().contains("lossless"));
        // The hero labels are written before the sections are attached in the same pulse: wait for
        // the section under test, never for an earlier-written sibling.
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorDependencies").tryQuery().isPresent());

        Hyperlink homepage = robot.lookup("#inspectorHomepage").queryAs(Hyperlink.class);
        assertEquals("https://www.zlib.net/", homepage.getText());
        assertTrue(robot.lookup("#inspectorDescription").queryAs(Label.class)
                .getText().contains("lossless"));
        assertNotNull(robot.lookup("#inspectorDependencies").queryAs(VBox.class));
        assertNotNull(robot.lookup("#inspectorDependenciesContent").queryAs(FlowPane.class));

        Runnable escape = table.getScene().getAccelerators()
                .get(new KeyCodeCombination(KeyCode.ESCAPE));
        assertNotNull(escape);
        robot.interact(table::requestFocus);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table.getScene().getFocusOwner() == table);
        robot.interact(escape::run);

        assertNull(table.getSelectionModel().getSelectedItem());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorName").queryAs(Label.class).getText()
                        .equals("No selection"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorEmpty").tryQuery().isPresent());
        assertTrue(inspector.isVisible(), "the aside stays persistent without a selection");
        assertTrue(robot.lookup("#inspectorEmpty").queryAs(VBox.class).isVisible());
        assertTrue(robot.lookup("#inspectorActions").queryAs(VBox.class).isVisible(),
                "the pinned bar stays visible without a selection");
        assertTrue(robot.lookup("#inspectorApplyButton").queryAs(Button.class).isDisabled(),
                "nothing to apply without a selection");
    }

    @Test
    void variantChangeShowsApplyAndHeavyBanner(FxRobot robot) throws Exception {
        TableView<?> table = showAllRows(robot);
        select(robot, table, "zlib");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#variant-support").tryQuery().isPresent());
        CheckBox support = robot.lookup("#variant-support").queryAs(CheckBox.class);
        assertFalse(support.isMnemonicParsing(),
                "variant names come from the CLI: no mnemonic parsing");
        Label buildBadge = robot.lookup("#inspectorBuildBadge").queryAs(Label.class);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> buildBadge.getText().equals("Fast binary install"));

        robot.interact(support::fire);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> buildBadge.getText().startsWith("Heavy source build"));
        Button apply = robot.lookup("#inspectorApplyButton").queryAs(Button.class);
        assertTrue(apply.isVisible());
        assertEquals("Variant changes", robot.lookup("#inspectorChangeSummary")
                .queryAs(Label.class).getText(), "variants-only summary");
        robot.interact(() -> Platform.runLater(apply::fire));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationDialog").tryQuery().isPresent());
        assertNull(robot.lookup("#operationVariantsField").tryQuery().orElse(null),
                "the confirmation is read-only: no variant field");
        Label build = robot.lookup("#operationFactBuildValue").queryAs(Label.class);
        assertTrue(build.getText().startsWith("zlib @"), build.getText());
        assertFalse(build.getText().contains("+support"),
                "the build appears once, without the variant selection");
        FlowPane badges = robot.lookup("#operationVariantBadges").queryAs(FlowPane.class);
        assertEquals(1, badges.getChildren().size());
        assertEquals("+support", ((Label) badges.getChildren().get(0)).getText());
        Label command = robot.lookup("#operationCommand").queryAs(Label.class);
        assertTrue(command.getText().startsWith("sudo "), command.getText());
        assertTrue(command.getText().endsWith("install zlib +support"), command.getText());
        assertTrue(command.getStyleClass().contains("mono"));
        assertEquals("Apply Variants to zlib",
                robot.lookup("#operationDialogTitle").queryAs(Label.class).getText());
        Button cancel = robot.lookup("#operationCancel").queryAs(Button.class);
        Button confirm = robot.lookup("#operationApply").queryAs(Button.class);
        assertFalse(cancel.isDefaultButton(), "Cancel is neutral, not the default");
        assertTrue(confirm.isDefaultButton(), "Apply Variants is the default");
        assertTrue(confirm.getStyleClass().contains("accent"));
        assertEquals("Apply Variants", confirm.getText());
        HBox foot = robot.lookup("#operationDialogFoot").queryAs(HBox.class);
        assertTrue(foot.getChildren().indexOf(cancel) < foot.getChildren().indexOf(confirm),
                "macOS footer order: Cancel left, Apply right");
        robot.interact(confirm::fire);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> containsInstallWithSupport(gateway.privilegedCommands));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table.getSelectionModel().getSelectedItem() == null);
    }

    @Test
    void secondPressOnSelectedRowClearsSelection(FxRobot robot) throws Exception {
        TableView<?> table = showAllRows(robot);
        ScrollPane inspector = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        select(robot, table, "zlib");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.isVisible());

        TableRow<?> row = zlibRow(robot);
        robot.interact(() -> Event.fireEvent(row, primaryPress(new PickResult(row, 0, 0))));

        assertNull(table.getSelectionModel().getSelectedItem());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorEmpty").tryQuery().isPresent());
        assertTrue(inspector.isVisible());
    }

    @Test
    void whitespacePressOnTableClearsSelection(FxRobot robot) throws Exception {
        TableView<?> table = showAllRows(robot);
        ScrollPane inspector = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        select(robot, table, "zlib");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.isVisible());

        robot.interact(() -> Event.fireEvent(table, primaryPress(null)));

        assertNull(table.getSelectionModel().getSelectedItem());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorEmpty").tryQuery().isPresent());
        assertTrue(inspector.isVisible());
    }

    @Test
    void collapseHidesAsideAndRailReopensIt(FxRobot robot) throws Exception {
        TableView<?> table = showAllRows(robot);
        ScrollPane inspector = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        select(robot, table, "zlib");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.isVisible());

        robot.clickOn("#inspectorCollapseButton");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !inspector.isVisible());
        VBox rail = robot.lookup("#inspectorRail").queryAs(VBox.class);
        assertTrue(rail.isVisible());
        assertTrue(robot.lookup("#inspectorRailLabel").queryAs(Label.class).isVisible());
        assertNotNull(table.getSelectionModel().getSelectedItem());
        assertEquals("zlib", ((PortRow) table.getSelectionModel().getSelectedItem()).name(),
                "collapsing must not clear the selection");

        robot.clickOn("#inspectorOpenButton");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.isVisible());
        assertFalse(rail.isVisible());
        assertEquals("zlib", robot.lookup("#inspectorName").queryAs(Label.class).getText());
    }

    @Test
    void inspectorRemembersScrollPositionPerPort(FxRobot robot) throws Exception {
        TableView<?> table = showAllRows(robot);
        ScrollPane inspector = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        select(robot, table, "zlib");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.isVisible());

        // The pane is visible from the start while the port details load in the background;
        // scrolling before the content outgrows the viewport lets the skin clamp the value to 0.
        waitUntilScrollable(inspector);
        robot.interact(() -> inspector.setVvalue(1));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.getVvalue() > 0.5);

        select(robot, table, "aom");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorName").queryAs(Label.class).getText().equals("aom"));

        select(robot, table, "zlib");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.getVvalue() > 0.5);
    }

    @Test
    void scrollbarPressKeepsSelection(FxRobot robot) throws Exception {
        TableView<?> table = showAllRows(robot);
        ScrollPane inspector = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        select(robot, table, "zlib");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.isVisible());

        ScrollBar scrollBar = new ScrollBar();
        robot.interact(() -> Event.fireEvent(table,
                primaryPress(new PickResult(scrollBar, 0, 0))));

        assertNotNull(table.getSelectionModel().getSelectedItem());
        assertTrue(inspector.isVisible());
    }

    @Test
    void escapeKeepsSelectionWhileFilterHasFocus(FxRobot robot) throws Exception {
        TableView<?> table = showAllRows(robot);
        ScrollPane inspector = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        select(robot, table, "zlib");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspector.isVisible());

        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        robot.interact(filter::requestFocus);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> table.getScene().getFocusOwner() == filter);

        Runnable escape = table.getScene().getAccelerators()
                .get(new KeyCodeCombination(KeyCode.ESCAPE));
        assertNotNull(escape);
        robot.interact(escape::run);

        assertNotNull(table.getSelectionModel().getSelectedItem());
        assertEquals(filter, UiTestSupport.onFx(() -> table.getScene().getFocusOwner()),
                "Esc never steals focus from the search field");

        robot.interact(table::requestFocus);
        UiTestSupport.awaitFx(() -> table.getScene().getFocusOwner() == table);
        robot.interact(escape::run);
        assertNull(table.getSelectionModel().getSelectedItem());
    }

    @Test
    void requestedToggleDuringLoadRunsQueuedRefresh(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            gateway = FakePortsGateway.gated();
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().loading().get());

        CheckBox requestedOnly = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        robot.interact(() -> requestedOnly.setSelected(false));
        robot.interact(gateway::releaseInstalled);

        TableView<?> table = waitForRows(robot, 2);
        assertFalse(requestedOnly.isSelected());
        assertEquals(2, table.getItems().size());
        assertTrue(table.getItems().stream()
                .allMatch(row -> ((PortRow) row).active()));
        assertEquals(4, gateway.installedCallCount());
        robot.interact(() -> assertEquals(4, gateway.installedCallCount()));
    }

    @Test
    void outdatedFailureKeepsRowsAndReportsError(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            gateway = FakePortsGateway.outdatedFailure();
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
        });

        TableView<?> table = waitForRows(robot, 2);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().updateCheckFailed().get());

        assertEquals(0, context.state().outdatedTotal().get());
        assertEquals(3, context.state().installedTotal().get());
        assertEquals(2, table.getItems().size());
    }

    @Test
    void detailsFailureRendersError(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            gateway = FakePortsGateway.detailsFailure();
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
        });

        TableView<?> table = showAllRows(robot);
        select(robot, table, "zlib");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#inspectorError").tryQuery().isPresent());
        Label error = robot.lookup("#inspectorError").queryAs(Label.class);
        assertTrue(error.getText().contains("not found"));
        assertTrue(robot.lookup("#inspectorScroll").queryAs(ScrollPane.class).isVisible());
    }

    /**
     * Clears both default filters so inactive rows are visible, and waits for the reload that the
     * requested-scope toggle starts (row count alone does not change across it).
     */
    private TableView<?> showAllRows(FxRobot robot) throws Exception {
        CheckBox activeOnly = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);
        CheckBox requestedOnly = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        Instant before = context.state().refreshedAt().get();
        robot.interact(() -> {
            activeOnly.setSelected(false);
            requestedOnly.setSelected(false);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            Instant after = context.state().refreshedAt().get();
            return after != null && !after.equals(before);
        });
        return waitForRows(robot, 3);
    }

    private static void waitUntilScrollable(ScrollPane inspector) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                inspector.getContent() != null
                        && inspector.getViewportBounds() != null
                        && inspector.getContent().getBoundsInLocal().getHeight()
                                > inspector.getViewportBounds().getHeight());
    }

    private static TableRow<?> zlibRow(FxRobot robot) {
        return robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(row -> row.getItem() instanceof PortRow port && port.name().equals("zlib"))
                .findFirst()
                .orElseThrow();
    }

    private static MouseEvent primaryPress(PickResult pick) {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, pick);
    }

    private static boolean containsInstallWithSupport(List<List<List<String>>> commands) {
        synchronized (commands) {
            return commands.stream().anyMatch(chain -> chain.stream().anyMatch(argv ->
                    argv.size() >= 3
                            && argv.get(0).equals("install")
                            && argv.get(1).equals("zlib")
                            && argv.get(argv.size() - 1).equals("+support")));
        }
    }

    private static void select(FxRobot robot, TableView<?> table, String name) {
        robot.interact(() -> {
            for (int i = 0; i < table.getItems().size(); i++) {
                if (table.getItems().get(i) instanceof PortRow row && row.name().equals(name)) {
                    table.getSelectionModel().select(i);
                    return;
                }
            }
            throw new AssertionError("no row for " + name);
        });
    }

    private static TableView<?> waitForRows(FxRobot robot, int expected) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == expected;
        });
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }
}
