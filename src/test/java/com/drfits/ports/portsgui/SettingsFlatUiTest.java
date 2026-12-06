package com.drfits.ports.portsgui;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC-18/AC-19: the flat Settings column fits the default window and never overflows sideways. */
@ExtendWith(ApplicationExtension.class)
class SettingsFlatUiTest {

    private Path home;
    private Stage stage;
    private AppContext context;

    @Start
    void start(Stage stage) throws Exception {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-settings-fit");
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW,
                FakePortsGateway.standard());
        UiTestSupport.awaitNode(stage, "#portsButton");
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void settingsPageScrollsToTheLastSectionAtDefaultWindowSize(FxRobot robot) throws Exception {
        robot.interact(() -> {
            stage.setWidth(1200);
            stage.setHeight(820);
        });
        openSettings(robot);
        ScrollPane scroll = robot.lookup("#settingsScreen").queryAs(ScrollPane.class);
        UiTestSupport.awaitFx(() -> scroll.getViewportBounds().getWidth() > 0);
        WaitForAsyncUtils.waitForFxEvents();

        // The prototype page scrolls (`docs/settings-prototype.html`, `.set-page` overflow-y: auto),
        // so the contract is a vertical scroll to the last section and no horizontal one.
        assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED, scroll.getVbarPolicy());
        assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getHbarPolicy());

        UiTestSupport.onFx(() -> {
            scroll.setVvalue(1.0);
            return null;
        });
        WaitForAsyncUtils.waitForFxEvents();

        Node last = robot.lookup("#myAppsSection").query();
        Bounds lastBounds = UiTestSupport.onFx(
                () -> last.localToScene(last.getLayoutBounds()));
        Bounds viewport = UiTestSupport.onFx(
                () -> scroll.localToScene(scroll.getViewportBounds()));
        assertTrue(lastBounds.getMaxY() <= viewport.getMaxY() + 1,
                "the last settings section is reachable: " + lastBounds.getMaxY()
                        + " <= " + viewport.getMaxY());
    }

    @Test
    void narrowWindowHasNoHorizontalOverflow(FxRobot robot) throws Exception {
        openSettings(robot);
        robot.interact(() -> {
            stage.setWidth(820);
            stage.setHeight(560);
        });
        ScrollPane scroll = robot.lookup("#settingsScreen").queryAs(ScrollPane.class);
        UiTestSupport.awaitFx(() -> scroll.getViewportBounds().getWidth() > 0);
        WaitForAsyncUtils.waitForFxEvents();

        Bounds viewport = UiTestSupport.onFx(
                () -> scroll.localToScene(scroll.getViewportBounds()));
        for (String selector : new String[]{".settings-row", ".settings-path-row",
                ".settings-fact-row", ".settings-row-main", "#portPathField", "#portPathChoose",
                "#portPathReset", "#portPrefixValue", "#portSourcesValue", "#portIndexValue",
                "#myAppsExportButton", "#myAppsImportButton", "#myAppsLabel", "#myAppsSub"}) {
            for (Node node : robot.lookup(selector).queryAll()) {
                Bounds bounds = UiTestSupport.onFx(
                        () -> node.localToScene(node.getLayoutBounds()));
                assertTrue(bounds.getMaxX() <= viewport.getMaxX() + 0.5,
                        selector + " overflows the viewport");
            }
        }
        assertTrue(UiTestSupport.onFx(
                () -> robot.lookup("#portPathField").queryAs(TextField.class).getWidth() > 0),
                "the path field keeps a usable width");
        assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getHbarPolicy());
    }

    @Test
    void settingsEntryFocusesTheFirstControl(FxRobot robot) throws Exception {
        openSettings(robot);

        UiTestSupport.awaitFx(() ->
                robot.lookup("#traySwitch").query().isFocused());
    }

    private void openSettings(FxRobot robot) throws Exception {
        robot.clickOn("#settingsButton");
        UiTestSupport.awaitNode(stage, "#settingsScreen");
    }
}
