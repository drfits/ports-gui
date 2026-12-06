package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class PortsCounterTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-counter");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void defaultsSelectRequestedAndActiveWithTheSegmentCount(FxRobot robot) throws Exception {
        TableView<?> table = waitForRows(robot, 2);

        assertTrue(checkBox(robot, "#requestedOnlyCheck").isSelected());
        assertTrue(checkBox(robot, "#activeOnlyCheck").isSelected());
        assertEquals(3, context.state().installedTotal().get());
        assertEquals(2, context.state().requestedTotal().get());
        assertEquals(2, gateway.installedCallCount());
        assertEquals(2, table.getItems().size());

        assertEquals("Updates 1",
                robot.lookup("#outdatedViewButton").queryAs(javafx.scene.control.ToggleButton.class)
                        .getText(), "the count lives only in the view-switch segment");
    }

    @Test
    void requestedScopeKeepsSystemTotal(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            gateway = FakePortsGateway.dependency();
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
        });

        TableView<?> table = waitForRows(robot, 2);
        assertEquals(2, context.state().requestedTotal().get());

        robot.clickOn("#requestedOnlyCheck");
        waitForRows(robot, 3);
        assertEquals(4, context.state().installedTotal().get());

        robot.clickOn("#activeOnlyCheck");
        waitForRows(robot, 4);
        assertEquals(4, context.state().installedTotal().get());
        assertEquals(4, table.getItems().size());
    }

    @Test
    void selectedInactiveRowKeepsFullOpacity(FxRobot robot) throws Exception {
        TableView<?> table = waitForRows(robot, 2);

        CheckBox activeOnly = checkBox(robot, "#activeOnlyCheck");
        CheckBox requestedOnly = checkBox(robot, "#requestedOnlyCheck");
        robot.interact(() -> {
            activeOnly.setSelected(false);
            requestedOnly.setSelected(false);
        });
        waitForRows(robot, 3);

        int inactive = -1;
        for (int index = 0; index < table.getItems().size(); index++) {
            if (!((PortRow) table.getItems().get(index)).active()) {
                inactive = index;
                break;
            }
        }
        assertTrue(inactive >= 0, "fixture must contain an inactive row");
        int target = inactive;
        robot.interact(() -> table.getSelectionModel().select(target));
        WaitForAsyncUtils.waitForFxEvents();

        robot.interact(() -> {
            table.applyCss();
            table.layout();
        });
        WaitForAsyncUtils.waitForFxEvents();

        TableRow<?> selected = robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .filter(TableRow::isSelected)
                .findFirst()
                .orElseThrow();
        List<Node> cells = List.copyOf(selected.lookupAll(".table-cell"));
        assertTrue(!cells.isEmpty(), "selected row must expose cells");
        for (Node cell : cells) {
            assertEquals(1.0, cell.getOpacity(), 0.001);
        }
    }

    @Test
    void emptyInstallShowsInstallWordingNotFilterWording(FxRobot robot) throws Exception {
        robot.interact(() -> {
            context.close();
            gateway = FakePortsGateway.empty();
            context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null);

        TableView<?> table = waitForRows(robot, 0);
        assertEquals(0, context.state().installedTotal().get());
        assertEquals(0, table.getItems().size());
        assertEquals("Updates 0",
                robot.lookup("#outdatedViewButton").queryAs(javafx.scene.control.ToggleButton.class)
                        .getText());

        Label emptyTitle = robot.lookup("#emptyStateTitle").queryAs(Label.class);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, emptyTitle::isVisible);
        assertEquals("No installed ports", emptyTitle.getText());
        assertTrue(robot.lookup("#emptyStateText").queryAs(Label.class).getText()
                .startsWith("Install a port"));
    }

    private static CheckBox checkBox(FxRobot robot, String id) {
        return robot.lookup(id).queryAs(CheckBox.class);
    }

    private static TableView<?> waitForRows(FxRobot robot, int expected) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == expected;
        });
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }
}
