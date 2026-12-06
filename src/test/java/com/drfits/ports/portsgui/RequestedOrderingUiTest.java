package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.scene.control.CheckBox;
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

/** The requested-name set survives a failed {@code port installed requested} read. */
@ExtendWith(ApplicationExtension.class)
class RequestedOrderingUiTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-requested-order");
        gateway = FakePortsGateway.requestedOrdering();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void failedRequestedReadKeepsThePreviousSetForOrdering(FxRobot robot) throws Exception {
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> names(table).size() == 1);
        assertEquals(List.of("webkit2"), names(table), "the requested filter shows the app only");

        gateway.setRequestedFailure(true);
        CheckBox requestedOnly = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        robot.interact(() -> requestedOnly.setSelected(false));

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> names(table).size() == 3);
        assertEquals(List.of("webkit2", "aom", "libpng"), names(table),
                "the previously known requested name must still rank above dependencies");
    }

    private static List<String> names(TableView<?> table) {
        return table.getItems().stream()
                .filter(PortRow.class::isInstance)
                .map(PortRow.class::cast)
                .map(PortRow::name)
                .toList();
    }
}
