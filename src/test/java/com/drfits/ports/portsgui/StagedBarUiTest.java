package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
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
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC6: the staged-change bar stays pinned; a clean state disables its verbs. */
@ExtendWith(ApplicationExtension.class)
class StagedBarUiTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-staged");
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void barIsPinnedOutsideTheScrollAndTracksThePendingChange(FxRobot robot) throws Exception {
        selectZlib(robot);
        VBox actions = robot.lookup("#inspectorActions").queryAs(VBox.class);
        VBox pane = robot.lookup("#inspectorPane").queryAs(VBox.class);
        assertEquals(pane, UiTestSupport.onFx(actions::getParent));
        assertFalse(isInsideInspectorScroll(actions), "the bar is a sibling of the scroll body");
        assertTrue(UiTestSupport.onFx(actions::isVisible), "the bar is pinned before the first edit");
        assertTrue(UiTestSupport.onFx(actions::isManaged));
        Button cancel = robot.lookup("#inspectorCancelButton").queryAs(Button.class);
        Button apply = robot.lookup("#inspectorApplyButton").queryAs(Button.class);
        assertTrue(UiTestSupport.onFx(cancel::isDisabled), "clean state disables Cancel");
        assertTrue(UiTestSupport.onFx(apply::isDisabled), "clean state disables Apply");
        assertEquals("", robot.lookup("#inspectorChangeSummary")
                .queryAs(Label.class).getText(), "clean state shows no change summary");
        layout(robot);
        double scrollHeightClean = UiTestSupport.onFx(
                robot.lookup("#inspectorScroll").queryAs(ScrollPane.class)::getHeight);

        CheckBox support = robot.lookup("#variant-support").queryAs(CheckBox.class);
        robot.interact(support::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                !apply.isDisabled() && !cancel.isDisabled());
        assertEquals("Variant changes",
                robot.lookup("#inspectorChangeSummary").queryAs(Label.class).getText());
        layout(robot);
        assertEquals(scrollHeightClean, UiTestSupport.onFx(
                        robot.lookup("#inspectorScroll").queryAs(ScrollPane.class)::getHeight),
                "editing never resizes the scroll body");
        assertFalse(cancel.getStyleClass().contains("accent"), "Cancel is neutral");
        assertTrue(apply.getStyleClass().contains("accent"), "Apply is the one accent");

        robot.interact(() -> {
            stage.setWidth(560);
            stage.setHeight(700);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitFx(() -> stage.getScene().getWidth() <= 561);
        robot.interact(() -> stage.getScene().getRoot().layout());
        for (Button button : List.of(cancel, apply)) {
            assertTrue(UiTestSupport.onFx(button::getWidth)
                            + 0.5 >= UiTestSupport.onFx(() -> button.prefWidth(-1)),
                    button.getId() + " clips its text at 560 px");
        }
        Label summary = robot.lookup("#inspectorChangeSummary").queryAs(Label.class);
        assertEquals(javafx.scene.control.OverrunStyle.ELLIPSIS,
                UiTestSupport.onFx(summary::getTextOverrun));
        assertTrue(UiTestSupport.onFx(summary::getWidth) > 0);
        assertTrue(UiTestSupport.onFx(summary::getWidth)
                        + 0.5 >= UiTestSupport.onFx(() -> summary.prefWidth(-1)),
                "the narrow two-row bar shows the summary instead of one glyph");

        for (java.util.Locale locale : List.of(java.util.Locale.GERMAN,
                java.util.Locale.forLanguageTag("ru"))) {
            robot.interact(cancel::fire);
            robot.interact(() -> context.i18n().setLocale(locale));
            CheckBox variant = robot.lookup("#variant-support").queryAs(CheckBox.class);
            robot.interact(variant::fire);
            String expected = context.i18n().t("inspector.change.variants");
            UiTestSupport.awaitFx(() -> expected.equals(summary.getText()));
            robot.interact(() -> stage.getScene().getRoot().layout());
            assertTrue(UiTestSupport.onFx(summary::getWidth)
                            + 0.5 >= UiTestSupport.onFx(() -> summary.prefWidth(-1)),
                    locale + ": summary collapsed to one glyph (" + summary.getWidth()
                            + " < " + summary.prefWidth(-1) + ")");
            for (Button button : List.of(cancel, apply)) {
                assertTrue(UiTestSupport.onFx(button::getWidth)
                                + 0.5 >= UiTestSupport.onFx(() -> button.prefWidth(-1)),
                        locale + ": " + button.getId() + " clips its verb");
            }
        }

        robot.interact(cancel::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> cancel.isDisabled());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "".equals(robot.lookup("#inspectorChangeSummary").queryAs(Label.class).getText()));
        assertTrue(UiTestSupport.onFx(actions::isVisible),
                "Cancel clears the change but keeps the bar");
        assertFalse(UiTestSupport.onFx(support::isSelected), "Cancel restores the baseline");
    }

    @Test
    void versionAndVariantChangesShareTheCombinedSummary(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                    FakePortsGateway.twoZlibBuilds());
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                table(robot) != null && table(robot).getItems().size() == 1);
        robot.interact(() -> table(robot).getSelectionModel().select(0));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#variant-support").tryQuery().isPresent());

        CheckBox support = robot.lookup("#variant-support").queryAs(CheckBox.class);
        javafx.scene.control.RadioButton inactive = robot
                .lookup("#versionRadio-1-3-1-0").queryAs(javafx.scene.control.RadioButton.class);
        robot.interact(support::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "Variant changes".equals(
                        robot.lookup("#inspectorChangeSummary").queryAs(Label.class).getText()));
        robot.interact(inactive::fire);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                "Version & variant changes".equals(
                        robot.lookup("#inspectorChangeSummary").queryAs(Label.class).getText()));
        VBox actions = robot.lookup("#inspectorActions").queryAs(VBox.class);
        assertTrue(UiTestSupport.onFx(actions::isVisible));

        Button cancel = robot.lookup("#inspectorCancelButton").queryAs(Button.class);
        robot.interact(cancel::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                cancel.isDisabled() && actions.isVisible());
        assertEquals("", robot.lookup("#inspectorChangeSummary")
                .queryAs(Label.class).getText(), "Cancel clears the summary");
    }

    private static boolean isInsideInspectorScroll(Node node) {
        for (Node parent = node.getParent(); parent != null; parent = parent.getParent()) {
            if ("inspectorScroll".equals(parent.getId())) {
                return true;
            }
        }
        return false;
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
                        && row.name().equals("zlib")) {
                    table(robot).getSelectionModel().select(i);
                    return;
                }
            }
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#variant-support").tryQuery().isPresent());
        assertNotEquals(null, robot.lookup("#inspectorName").query());
    }

    private static TableView<?> table(FxRobot robot) {
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }

    /** One settled CSS + layout pass; the app gets the same on the next pulse. */
    private static void layout(FxRobot robot) {
        robot.interact(() -> {
            Parent root = robot.lookup("#inspectorPane").query().getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }
}
