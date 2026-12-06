package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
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
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC7: no fixed 300 px inspector; labels wrap inside the 220 px pane at the 560 px minimum. */
@ExtendWith(ApplicationExtension.class)
class InspectorWidthUiTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-inspector-width");
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void inspectorUsesTheAvailableWidthAndNeverScrollsHorizontally(FxRobot robot) throws Exception {
        selectZlib(robot);
        robot.interact(() -> {
            stage.setWidth(560);
            stage.setHeight(700);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitFx(() -> stage.getScene().getWidth() <= 561);

        VBox pane = robot.lookup("#inspectorPane").queryAs(VBox.class);
        UiTestSupport.awaitFx(pane::isVisible);
        assertTrue(UiTestSupport.onFx(pane::isVisible));
        assertEquals(220.0, UiTestSupport.onFx(pane::getMinWidth), 0.5);
        assertEquals(320.0, UiTestSupport.onFx(pane::getPrefWidth), 0.5);

        ScrollPane scroll = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        assertEquals(ScrollPane.ScrollBarPolicy.NEVER, UiTestSupport.onFx(scroll::getHbarPolicy));
        assertTrue(UiTestSupport.onFx(scroll::isFitToWidth));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#inspectorDescription").query() instanceof Label label
                        && label.isWrapText()));

        Label version = robot.lookup("#versionLabel-3-15-1-0").queryAs(Label.class);
        assertEquals(javafx.scene.control.OverrunStyle.ELLIPSIS,
                UiTestSupport.onFx(version::getTextOverrun));
        double versionRight = UiTestSupport.onFx(
                () -> version.localToScene(version.getBoundsInLocal()).getMaxX());
        double paneRight = UiTestSupport.onFx(
                () -> pane.localToScene(pane.getBoundsInLocal()).getMaxX());
        assertTrue(versionRight <= paneRight, "the version never pushes state or trash outside");
    }

    @Test
    void longVersionEllipsizesWithoutMovingStateOrDate(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                    FakePortsGateway.longVersion());
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                table(robot) != null && table(robot).getItems().size() == 1);
        robot.interact(() -> table(robot).getSelectionModel().select(0));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup(".version-build").tryQuery().isPresent());

        robot.interact(() -> {
            stage.setWidth(560);
            stage.setHeight(700);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitFx(() -> stage.getScene().getWidth() <= 561);

        Label version = robot.lookup(".version-build").queryAs(Label.class);
        Label state = robot.lookup(".build-state").queryAs(Label.class);
        Label date = robot.lookup(".build-date").queryAs(Label.class);
        assertTrue(UiTestSupport.onFx(() -> version.getWidth() < version.prefWidth(-1)),
                "the long version ellipsizes");
        double stateX = sceneX(state);
        double dateX = sceneX(date);

        robot.interact(() -> {
            version.setText("1.0_0");
            stage.getScene().getRoot().layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(stateX, sceneX(state), 0.5, "state never moves when the version truncates");
        assertEquals(dateX, sceneX(date), 0.5, "date never moves when the version truncates");
    }

    private static double sceneX(Node node) {
        return UiTestSupport.onFx(
                () -> node.localToScene(node.getBoundsInLocal()).getMinX());
    }

    private void selectZlib(FxRobot robot) throws Exception {
        robot.interact(() -> {
            robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class).setSelected(false);
            robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class).setSelected(false);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                table(robot).getItems().size() == 3);
        robot.interact(() -> {
            for (int i = 0; i < table(robot).getItems().size(); i++) {
                if (table(robot).getItems().get(i) instanceof PortRow row
                        && row.name().equals("aom")) {
                    table(robot).getSelectionModel().select(i);
                    return;
                }
            }
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#versionLabel-3-15-1-0").tryQuery().isPresent());
    }

    private static TableView<?> table(FxRobot robot) {
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }
}
