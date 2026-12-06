package com.drfits.ports.portsgui;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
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

@ExtendWith(ApplicationExtension.class)
class MissingMacPortsTest {

    private Path home;
    private AppContext context;
    private FakeDiskUsagePort diskUsage;

    @Start
    void start(Stage stage) throws IOException {
        home = Files.createTempDirectory("ports-gui-missing");
        diskUsage = FakeDiskUsagePort.unavailable();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW,
                FakePortsGateway.missing(), diskUsage);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void reportsNotFoundInsteadOfAnEmptySuccess(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#macPortsLabel").queryAs(Label.class)
                        .getText().equals("MacPorts: not found"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#emptyStateTitle").queryAs(Label.class).isVisible());

        assertEquals("MacPorts: not found",
                robot.lookup("#macPortsLabel").queryAs(Label.class).getText());
        assertEquals("MacPorts is not available",
                robot.lookup("#emptyStateTitle").queryAs(Label.class).getText());
        assertTrue(robot.lookup("#emptyStateTitle").queryAs(Label.class).isVisible());
        assertEquals("Apps: 0 (0 total)",
                robot.lookup("#installedLabel").queryAs(Label.class).getText());
        assertEquals("Disk used: –",
                robot.lookup("#diskLabel").queryAs(Label.class).getText());
        assertEquals(0, context.state().installedTotal().get());
    }

    @Test
    void cleanStaysDisabledAndNoScanRuns(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#cleanButton").tryQuery().isPresent());

        Button clean = robot.lookup("#cleanButton").queryAs(Button.class);
        assertTrue(clean.isDisabled());
        assertEquals("Reclaim Space…", clean.getText());
        assertEquals("Disk usage is unavailable", clean.getTooltip().getText());
        assertEquals(0, diskUsage.scanCount());
    }
}
