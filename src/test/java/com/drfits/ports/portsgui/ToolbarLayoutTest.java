package com.drfits.ports.portsgui;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** #124: one shell toolbar row with the route view switch, refresh, Reclaim and Update All. */
@ExtendWith(ApplicationExtension.class)
class ToolbarLayoutTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-toolbar");
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void shellToolbarIsSidebarControlPlusTheRouteSlot(FxRobot robot) throws Exception {
        awaitRows(robot);

        HBox main = robot.lookup("#mainToolbar").queryAs(HBox.class);
        assertEquals("sidebarToggle", main.getChildren().get(0).getId());
        assertEquals("toolbarSlot", main.getChildren().get(1).getId());
        assertEquals(44.0, UiTestSupport.onFx(main::getHeight), 0.5);

        HBox slot = robot.lookup("#toolbarSlot").queryAs(HBox.class);
        assertEquals(1, UiTestSupport.onFx(() -> slot.getChildren().size()));
        assertEquals("portsToolbar", slot.getChildren().get(0).getId(),
                "the ports route toolbar is reparented, never duplicated");

        for (String removed : List.of("#themeToggle", "#languageSelector", "#languageGlobe",
                "#statusInfoButton", "#identityBlock", "#appTitle", "#updatesPill")) {
            assertTrue(robot.lookup(removed).tryQuery().isEmpty(), removed + " is gone");
        }
    }

    @Test
    void toolbarChildrenKeepTheNeutralToAccentOrder(FxRobot robot) throws Exception {
        awaitRows(robot);

        FlowPane toolbar = robot.lookup("#portsToolbar").queryAs(FlowPane.class);
        assertEquals(List.of("viewSwitch", "toolbarSpacerLeft", "filterSearch", "toolbarSpacer",
                        "checkUpdatesButton", "cleanButton", "updateAllButton"),
                UiTestSupport.onFx(() -> toolbar.getChildren().stream()
                        .map(Node::getId).toList()));
        assertEquals(toolbar, UiTestSupport.onFx(
                () -> robot.lookup("#filterField").query().getParent().getParent()),
                "the installed filter lives in the shell toolbar, not a second row");
        assertTrue(robot.lookup("#inspectorToggleButton").tryQuery().isEmpty(),
                "the inspector toggle row is gone");

        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        Button clean = robot.lookup("#cleanButton").queryAs(Button.class);
        Button update = robot.lookup("#updateAllButton").queryAs(Button.class);
        assertEquals(28.0, UiTestSupport.onFx(check::getWidth), 0.5);
        assertEquals(28.0, UiTestSupport.onFx(check::getHeight), 0.5);
        assertEquals(ContentDisplay.GRAPHIC_ONLY, UiTestSupport.onFx(check::getContentDisplay));
        assertTrue(check.getStyleClass().contains("tb-icon"));
        assertTrue(clean.getStyleClass().contains("tb-text"));
        assertTrue(clean.getText().endsWith("\u2026"), "Reclaim Space… uses a real ellipsis");
        assertTrue(update.getStyleClass().contains("accent"), "one accent trailing action");

        ToggleButton installed = robot.lookup("#installedViewButton").queryAs(ToggleButton.class);
        ToggleButton updates = robot.lookup("#outdatedViewButton").queryAs(ToggleButton.class);
        assertTrue(installed.isSelected());
        assertTrue(installed.getParent().getStyleClass().contains("view-toggle"));
        assertEquals("Updates 1", updates.getText(), "count only in the segment");
        assertTrue(robot.lookup("#portsButtonCount").tryQuery().isEmpty(),
                "the sidebar renders no port-count badge");
    }

    @Test
    void filterFieldIsCentredOnTheToolbar(FxRobot robot) throws Exception {
        awaitRows(robot);
        robot.interact(() -> robot.lookup("#filterSearch").query().getScene().getWindow()
                .setWidth(1280));
        UiTestSupport.awaitFx(() -> robot.lookup("#filterSearch").query()
                .getScene().getWindow().getWidth() >= 1279);
        Node filter = robot.lookup("#filterSearch").query();
        Node toolbar = robot.lookup("#portsToolbar").query();
        Bounds field = UiTestSupport.onFx(
                () -> filter.localToScene(filter.getBoundsInLocal()));
        Bounds bar = UiTestSupport.onFx(
                () -> toolbar.localToScene(toolbar.getBoundsInLocal()));
        assertEquals(bar.getMinX() + bar.getWidth() / 2, field.getMinX() + field.getWidth() / 2,
                1.0, "the filter centre matches the toolbar centre, so Search shares its x");
        assertTrue(field.getMinX() - bar.getMinX() > 20, "the empty space stays on the left");
    }

    @Test
    void toolbarStaysOneRowAtTheDefaultWidth(FxRobot robot) throws Exception {
        awaitRows(robot);
        FlowPane toolbar = robot.lookup("#portsToolbar").queryAs(FlowPane.class);
        double y = rowY(robot.lookup("#viewSwitch").queryAs(Node.class));
        for (String id : List.of("#checkUpdatesButton", "#cleanButton", "#updateAllButton")) {
            assertEquals(y, rowY(robot.lookup(id).queryAs(Node.class)), 0.5,
                    id + " must stay on the single toolbar row");
        }
        Node last = toolbar.getChildren().get(toolbar.getChildren().size() - 1);
        assertEquals("updateAllButton", last.getId());
        assertEquals(toolbar.localToScene(toolbar.getBoundsInLocal()).getMaxX(),
                last.localToScene(last.getBoundsInLocal()).getMaxX(), 1.0,
                "Update All sits flush with the toolbar right edge");
    }

    @Test
    void compactModeOnlyCollapsesReclaimAndUpdateAll(FxRobot robot) throws Exception {
        awaitRows(robot);
        FlowPane toolbar = robot.lookup("#portsToolbar").queryAs(FlowPane.class);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        Button clean = robot.lookup("#cleanButton").queryAs(Button.class);
        Button update = robot.lookup("#updateAllButton").queryAs(Button.class);

        robot.interact(() -> {
            toolbar.setMaxWidth(360);
            toolbar.requestLayout();
            layout();
        });
        WaitForAsyncUtils.waitFor(UiTestSupport.TIMEOUT_SECONDS,
                java.util.concurrent.TimeUnit.SECONDS, () -> UiTestSupport.onFx(
                        () -> clean.getContentDisplay() == ContentDisplay.GRAPHIC_ONLY
                                && update.getContentDisplay() == ContentDisplay.GRAPHIC_ONLY));

        assertEquals(ContentDisplay.GRAPHIC_ONLY, UiTestSupport.onFx(check::getContentDisplay),
                "refresh is always a symbol");
        for (Button action : List.of(clean, update)) {
            assertNotNull(effectiveTooltip(action), action.getId() + " keeps a tooltip");
            assertFalse(action.getText().isBlank(), action.getId() + " keeps its text");
        }
    }

    private void layout() {
        Parent root = stage.getScene().getRoot();
        root.applyCss();
        root.layout();
    }

    private static Tooltip effectiveTooltip(ButtonBase button) {
        return button.getTooltip() != null
                ? button.getTooltip()
                : (Tooltip) button.getProperties().get(Tooltip.class.getName());
    }

    private static double rowY(Node node) {
        Bounds bounds = node.localToScene(node.getBoundsInLocal());
        return bounds.getMinY() + bounds.getHeight() / 2;
    }

    private static void awaitRows(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(UiTestSupport.TIMEOUT_SECONDS,
                java.util.concurrent.TimeUnit.SECONDS, () -> {
                    javafx.scene.control.TableView<?> table = robot.lookup("#portsTable")
                            .tryQuery()
                            .map(node -> (javafx.scene.control.TableView<?>) node)
                            .orElse(null);
                    return table != null && table.getItems().size() == 2;
                });
    }
}
