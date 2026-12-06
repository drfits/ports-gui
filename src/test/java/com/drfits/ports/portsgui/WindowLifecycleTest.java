package com.drfits.ports.portsgui;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tray lifecycle (#142): hiding the window releases the disposable UI state and the tray counters
 * survive; showing it rebuilds the screen lazily.
 */
@ExtendWith(ApplicationExtension.class)
class WindowLifecycleTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-window-lifecycle");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
        stage.setWidth(1000);
        stage.setHeight(700);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void hidingReleasesSearchAndPortDataWhileTrayCountersSurvive(FxRobot robot)
            throws Exception {
        openSearch(robot);
        TextField query = robot.lookup("#queryField").queryAs(TextField.class);
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> query.setText("li"));
        TableView<?> results = robot.lookup("#resultsTable").queryAs(TableView.class);
        UiTestSupport.awaitFx(() -> results.getItems().size() == 3);
        robot.interact(() -> results.getSelectionModel().select(1));
        UiTestSupport.awaitFx(() -> node("#detailPanel").isVisible());

        robot.interact(() -> {
            context.state().installedTotal().set(123);
            context.state().outdatedTotal().set(7);
        });
        int searchesBefore = gateway.searchCalls();

        robot.interact(context::windowHidden);

        assertTrue(UiTestSupport.onFx(() -> results.getItems().isEmpty()),
                "search results are released while the window is hidden");
        assertFalse(UiTestSupport.onFx(() -> node("#detailPanel").isVisible()),
                "the preview closes with the result set");
        assertTrue(UiTestSupport.onFx(() -> context.state().ports().isEmpty()),
                "installed rows are released while the window is hidden");
        assertEquals(123, UiTestSupport.onFx(() -> context.state().installedTotal().get()),
                "the tray keeps the installed counter");
        assertEquals(7, UiTestSupport.onFx(() -> context.state().outdatedTotal().get()),
                "the tray keeps the outdated counter");

        robot.interact(context::windowShown);

        UiTestSupport.awaitFx(() -> results.getItems().size() == 3);
        assertTrue(UiTestSupport.onFx(() -> gateway.searchCalls() > searchesBefore),
                "the same query is re-run once the window is back");
        UiTestSupport.awaitFx(() -> !context.state().ports().isEmpty());
    }

    @Test
    void inactiveSearchViewIsDroppedAndComesBackFresh(FxRobot robot) throws Exception {
        openSearch(robot);
        TextField query = robot.lookup("#queryField").queryAs(TextField.class);
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> query.setText("li"));
        UiTestSupport.awaitFx(() -> query.getText().equals("li"));

        robot.interact(() -> ((Button) node("#portsButton")).fire());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#portsTable").tryQuery().isPresent());

        robot.interact(context::windowHidden);
        robot.interact(context::windowShown);

        openSearch(robot);
        TextField fresh = robot.lookup("#queryField").queryAs(TextField.class);
        assertNotEquals("li", UiTestSupport.onFx(fresh::getText),
                "a hidden inactive route is closed and reloads empty");
    }

    private void openSearch(FxRobot robot) throws Exception {
        Node search = robot.lookup("#searchButton").tryQuery().orElse(null);
        if (search != null) {
            robot.interact(() -> ((Button) search).fire());
        }
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#queryField").tryQuery().isPresent());
    }

    private Node node(String selector) {
        return UiTestSupport.node(stage, selector);
    }
}
