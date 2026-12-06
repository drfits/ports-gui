package com.drfits.ports.portsgui;

import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class InstalledFilteredEmptyUiTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-filtered-empty");
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void filteredToZeroShowsEmptyStateAndClearRestoresRows(FxRobot robot) throws Exception {
        awaitRows(robot, 2);
        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        robot.interact(() -> filter.setText("no-such-port"));

        awaitRows(robot, 0);
        Label title = robot.lookup("#emptyStateTitle").queryAs(Label.class);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> "No installed ports match these filters".equals(title.getText()));
        Button clear = robot.lookup("#emptyStateAction").queryAs(Button.class);
        assertTrue(clear.isVisible());
        assertEquals("Clear filters", clear.getText());

        robot.interact(clear::fire);
        awaitRows(robot, 3);
        assertEquals("", filter.getText());
        assertFalse(robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class).isSelected());
        assertFalse(robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class).isSelected());
        assertFalse(clear.isVisible());
    }

    @Test
    void emptyInstallKeepsFirstRunState(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                    FakePortsGateway.empty());
        });
        Label title = robot.lookup("#emptyStateTitle").queryAs(Label.class);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> "No installed ports".equals(title.getText()));
        assertFalse(robot.lookup("#emptyStateAction").queryAs(Button.class).isVisible());
        assertTrue(robot.lookup("#emptyStateText").queryAs(Label.class).isVisible());
    }

    private static TableView<?> awaitRows(FxRobot robot, int size) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == size;
        });
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }
}
