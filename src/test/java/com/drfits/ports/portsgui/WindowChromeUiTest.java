package com.drfits.ports.portsgui;

import javafx.scene.control.Button;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC1: decorated native stage, no in-window identity row, title mirrors the route name. */
@ExtendWith(ApplicationExtension.class)
class WindowChromeUiTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage supplied) throws IOException {
        home = Files.createTempDirectory("ports-gui-chrome");
        this.stage = new Stage();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.onFx(() -> {
            stage.close();
            return null;
        });
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void stageStaysDecoratedAndTheTitleFollowsNavigation(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#portsTable").tryQuery().isPresent());

        assertEquals(StageStyle.DECORATED, stage.getStyle());
        assertTrue(stage.isShowing());
        for (String removed : new String[]{"#identityBlock", "#appTitle", "#portsTitleLabel"}) {
            assertNull(robot.lookup(removed).tryQuery().orElse(null), removed + " is gone");
        }
        awaitTitle("Installed");

        navigate(robot, "#searchButton");
        awaitTitle("Search");
        navigate(robot, "#guardButton");
        awaitTitle("Guard");
        navigate(robot, "#settingsButton");
        awaitTitle("Settings");
        navigate(robot, "#portsButton");
        awaitTitle("Installed");
    }

    private void navigate(FxRobot robot, String selector) {
        Button button = robot.lookup(selector).queryAs(Button.class);
        robot.interact(button::fire);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void awaitTitle(String expected) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> expected.equals(stage.getTitle()));
        assertEquals(expected, stage.getTitle());
    }
}
