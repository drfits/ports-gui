package com.drfits.ports.portsgui;

import javafx.scene.control.Label;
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
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #95: the inspector title owns a whole glyph column – a fractional advance can never land on the
 * paint boundary – and an over-long title ellipsizes instead of clipping. Compact keeps the rail
 * title intact.
 */
@ExtendWith(ApplicationExtension.class)
class InspectorTitleWidthTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-title-width");
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void titleKeepsAWholeGlyphColumnAndLongTitlesEllipsize(FxRobot robot) throws Exception {
        Label name = awaitTitle(robot);
        assertWholeGlyphColumn(robot, name, "No selection");

        robot.interact(() -> name.setText("a-very-long-port-name".repeat(20)));
        layout(robot);
        assertTrue(UiTestSupport.onFx(() -> inner(name).getText().endsWith("...")),
                "a too-narrow title ellipsizes, got: "
                        + UiTestSupport.onFx(() -> inner(name).getText()));
        double headerRight = UiTestSupport.onFx(
                () -> name.getParent().localToScene(name.getParent().getBoundsInLocal()).getMaxX());
        assertTrue(UiTestSupport.onFx(
                        () -> name.localToScene(name.getBoundsInLocal()).getMaxX()) <= headerRight,
                "the ellipsized title stays inside the header");
    }

    @Test
    void collapsedRailShowsTheWholeTitle(FxRobot robot) throws Exception {
        awaitTitle(robot);
        robot.interact(() -> context.state().inspectorOpen().set(false));
        UiTestSupport.awaitFx(
                () -> robot.lookup("#inspectorRail").queryAs(VBox.class).isVisible());
        Label rail = robot.lookup("#inspectorRailLabel").queryAs(Label.class);
        assertTrue(rail.isVisible(), "a collapsed inspector shows the rail");
        assertWholeGlyphColumn(robot, rail, "Inspector");
    }

    private static Label awaitTitle(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(UiTestSupport.TIMEOUT_SECONDS, TimeUnit.SECONDS,
                () -> !robot.lookup("#inspectorName").queryAs(Label.class).getText().isBlank());
        return robot.lookup("#inspectorName").queryAs(Label.class);
    }

    /** The label is as wide as its ceiling advance + 1 and paints the text without a clip. */
    private static void assertWholeGlyphColumn(FxRobot robot, Label label, String text) {
        Text measure = UiTestSupport.onFx(() -> {
            Text node = new Text(label.getText());
            node.setFont(label.getFont());
            return node;
        });
        double needed = Math.ceil(measure.getLayoutBounds().getWidth()) + 1;
        double width = UiTestSupport.onFx(label::getWidth);
        assertTrue(width >= needed, label.getId() + " width " + width + " < " + needed);
        assertNull(UiTestSupport.onFx(() -> inner(label).getClip()),
                label.getId() + " clips instead of ellipsizing");
        assertEquals(text, UiTestSupport.onFx(() -> inner(label).getText()),
                label.getId() + " keeps the whole text");
    }

    private static Text inner(Label label) {
        return (Text) label.lookup(".text");
    }

    private void resize(FxRobot robot, double width, double height) {
        robot.interact(() -> {
            stage.setWidth(width);
            stage.setHeight(height);
        });
        WaitForAsyncUtils.waitForFxEvents(1);
        layout(robot);
    }

    private void layout(FxRobot robot) {
        robot.interact(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
    }
}
