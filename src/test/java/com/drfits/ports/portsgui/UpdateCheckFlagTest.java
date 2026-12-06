package com.drfits.ports.portsgui;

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
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The tray must show a failed update check instead of a stale count. */
@ExtendWith(ApplicationExtension.class)
class UpdateCheckFlagTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;

    @Start
    void start(Stage stage) throws IOException {
        home = Files.createTempDirectory("ports-gui-update-check");
        gateway = FakePortsGateway.outdatedFailure();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void failedOutdatedReadSetsTheFlag(FxRobot robot) throws Exception {
        await(robot, () -> context.state().updateCheckFailed().get());

        assertTrue(context.state().updateCheckFailed().get());
        assertEquals(0, context.state().outdatedTotal().get());
    }

    @Test
    void successfulOutdatedReadClearsTheFlag(FxRobot robot) throws Exception {
        await(robot, () -> context.state().updateCheckFailed().get());
        robot.interact(() -> {
            gateway.setOutdatedFailure(false);
            javafx.application.Platform.runLater(() -> context.actions().checkForUpdates());
        });
        UiTestSupport.confirmSyncConsent(robot);
        await(robot, () -> !context.state().updateCheckFailed().get());

        assertEquals(1, context.state().outdatedTotal().get());
    }

    private static void await(FxRobot robot, BooleanSupplier condition) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, condition::getAsBoolean);
        WaitForAsyncUtils.waitForFxEvents();
    }
}
