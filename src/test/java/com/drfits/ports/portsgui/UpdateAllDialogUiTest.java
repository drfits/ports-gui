package com.drfits.ports.portsgui;

import javafx.geometry.Orientation;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Update All (#118) through the real toolbar: names, disclosure and the 820×560 shell. */
@ExtendWith(ApplicationExtension.class)
class UpdateAllDialogUiTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-update-all");
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.tenOutdated());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void namesPortsDisclosesAllAndFitsTheNarrowShell(FxRobot robot) throws Exception {
        robot.interact(() -> {
            stage.setWidth(820);
            stage.setHeight(560);
        });
        waitForActions();
        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        robot.interact(() -> {
            ((ToggleButton) UiTestSupport.node(stage, "#outdatedViewButton")).fire();
            filter.setText("port01");
        });
        UiTestSupport.awaitFx(() -> ((TableView<?>) UiTestSupport.node(stage, "#portsTable"))
                .getItems().size() == 1);
        openDialog(robot);

        assertEquals("10 Ports Outdated", UiTestSupport.text(stage, "#updateAllModalTitle"));
        assertEquals(List.of("port01", "port02", "port03", "port04"), rowNames());
        assertEquals("1.0_0 → 1.1_0", UiTestSupport.text(stage, "#updateAllRow0Version"),
                "rows show the pending version, not only the installed one");
        assertEquals("Show All 10 Ports", toggleText());
        assertNoBodyScrollbar();
        assertFalse(listScrollbarVisible(), "collapsed four rows fit the fixed box");

        robot.interact(() -> ((Button) UiTestSupport.node(stage, "#updateAllToggle")).fire());
        UiTestSupport.awaitFx(() -> list().getChildren().size() == 10);
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(10, UiTestSupport.onFx(() -> list().getChildren().size()));
        assertTrue(listScrollbarVisible(), "the fixed list box scrolls vertically");
        assertEquals("Show Less", toggleText());
        assertNoBodyScrollbar();
        assertFalse(UiTestSupport.updateAllButton(robot).isDisabled());
    }

    private void openDialog(FxRobot robot) throws Exception {
        robot.interact(() -> UiTestSupport.updateAllButton(robot).fire());
        UiTestSupport.awaitNode(stage, "#updateAllModalTitle");
    }

    private void waitForActions() throws Exception {
        UiTestSupport.awaitFx(() -> context.state().outdatedRows().size() == 10
                && UiTestSupport.node(stage, "#updateAllButton") instanceof Button button
                && !button.isDisabled());
    }

    private VBox list() {
        return (VBox) UiTestSupport.node(stage, "#updateAllList");
    }

    private String toggleText() {
        return UiTestSupport.onFx(
                () -> ((Button) UiTestSupport.node(stage, "#updateAllToggle")).getText());
    }

    private List<String> rowNames() {
        return UiTestSupport.onFx(() -> list().getChildren().stream()
                .map(HBox.class::cast)
                .map(row -> ((Label) row.getChildren().get(0)).getText())
                .toList());
    }

    private boolean listScrollbarVisible() {
        return UiTestSupport.onFx(() -> {
            ScrollPane scroll = (ScrollPane) UiTestSupport.node(stage, "#updateAllListScroll");
            return scroll.lookupAll(".scroll-bar").stream()
                    .anyMatch(node -> node instanceof ScrollBar bar
                            && bar.getOrientation() == Orientation.VERTICAL && bar.isVisible());
        });
    }

    /** The shell body must not scroll at 820×560: its content fits the viewport. */
    private void assertNoBodyScrollbar() {
        assertTrue(UiTestSupport.onFx(() -> {
            ScrollPane body = (ScrollPane) UiTestSupport.node(stage, "#updateAllModalBody");
            return body.getVbarPolicy() == ScrollPane.ScrollBarPolicy.AS_NEEDED
                    && body.getContent().getBoundsInParent().getHeight()
                    <= body.getViewportBounds().getHeight() + 0.5;
        }), "the card body fits a 560 px-high scene");
    }
}
