package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TableRow;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A dependency link must reach its row even across the async requested-scope refresh. */
@ExtendWith(ApplicationExtension.class)
class InspectorNavigationUiTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-navigation");
        gateway = FakePortsGateway.dependency();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void dependencyLinkSelectsAndRevealsTheTarget(FxRobot robot) throws Exception {
        TableView<?> table = rows(robot, 2);
        openZlib(robot, table);

        robot.interact(() -> dependencyLink(robot, "libpng").fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspectorName(robot).equals("libpng"));
        CheckBox requestedOnly = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        CheckBox activeOnly = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);
        assertFalse(requestedOnly.isSelected());
        assertFalse(activeOnly.isSelected());
        assertEquals("", robot.lookup("#filterField").queryAs(TextField.class).getText());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table.getItems().size() == 4);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> libpngRowVisible(robot));
    }

    @Test
    void navigationClearsFiltersThatWouldHideTheTarget(FxRobot robot) throws Exception {
        TableView<?> table = rows(robot, 2);
        openZlib(robot, table);
        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        CheckBox activeOnly = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);
        robot.interact(() -> {
            // Hides libpng but keeps zlib selected, so its dependency link is still reachable.
            filter.setText("zl");
            activeOnly.setSelected(true);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table.getItems().size() == 1);

        robot.interact(() -> dependencyLink(robot, "libpng").fire());

        CheckBox requestedOnly = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspectorName(robot).equals("libpng"));
        assertEquals("", filter.getText());
        assertFalse(activeOnly.isSelected());
        assertFalse(requestedOnly.isSelected());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table.getItems().size() == 4);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> libpngRowVisible(robot));
        assertEquals("libpng", ((PortRow) table.getSelectionModel().getSelectedItem()).name());
    }

    @Test
    void requiredByLinkNavigatesToTheDependent(FxRobot robot) throws Exception {
        TableView<?> table = rows(robot, 2);
        CheckBox requestedOnly = robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class);
        CheckBox activeOnly = robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class);
        robot.interact(() -> {
            requestedOnly.setSelected(false);
            activeOnly.setSelected(false);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !context.state().loading().get());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> table.getItems().size() == 4);

        selectRow(robot, table, "libpng");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> !dependentsLinks(robot, "zlib").isEmpty());

        robot.interact(() -> dependentsLink(robot, "zlib").fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspectorName(robot).equals("zlib"));
        assertEquals("zlib", ((PortRow) table.getSelectionModel().getSelectedItem()).name());
    }

    @Test
    void navigationSurvivesTheRequestedRefresh(FxRobot robot) throws Exception {
        TableView<?> table = rows(robot, 2);
        openZlib(robot, table);
        int installedBefore = gateway.installedCallCount();

        robot.interact(gateway::gateNextInstalled);
        robot.interact(() -> dependencyLink(robot, "libpng").fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> context.state().loading().get());
        assertEquals("zlib", inspectorName(robot),
                "the pending target must not move while the read is in flight");

        robot.interact(gateway::releaseInstalled);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !context.state().loading().get());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspectorName(robot).equals("libpng"));
        // One refresh reads both scopes: the full list and the requested one.
        assertEquals(installedBefore + 2, gateway.installedCallCount());
    }

    @Test
    void repeatedClicksKeepASinglePendingTarget(FxRobot robot) throws Exception {
        TableView<?> table = rows(robot, 2);
        openZlib(robot, table);
        int detailsBefore = gateway.detailsCallCount();

        robot.interact(gateway::gateNextInstalled);
        robot.interact(() -> {
            dependencyLink(robot, "libpng").fire();
            dependencyLink(robot, "libpng").fire();
        });
        robot.interact(gateway::releaseInstalled);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !context.state().loading().get());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspectorName(robot).equals("libpng"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.detailsCallCount() == detailsBefore + 1);
        assertEquals("libpng", ((PortRow) table.getSelectionModel().getSelectedItem()).name());
        assertEquals(detailsBefore + 1, gateway.detailsCallCount());
    }

    @Test
    void missingTargetIsASilentNoOp(FxRobot robot) throws Exception {
        FakePortsGateway vanishing = FakePortsGateway.vanishingDependency();
        context = UiTestSupport.swap(robot, stage, context, home, UiTestSupport.PORTS_VIEW,
                vanishing, FakeDiskUsagePort.standard());
        gateway = vanishing;
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitNode(stage, "#portsTable");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> gateway.installedCallCount() >= 2);
        TableView<?> table = rows(robot, 2);
        openZlib(robot, table);

        robot.interact(() -> dependencyLink(robot, "libpng").fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !context.state().loading().get());
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals("zlib", ((PortRow) table.getSelectionModel().getSelectedItem()).name());
        assertEquals("zlib", inspectorName(robot));
        assertTrue(robot.lookup("#inspectorError").tryQuery().isEmpty());
        assertNotNull(context.state().refreshedAt().get(),
                "navigation keeps the last successful refresh time");
    }

    private void openZlib(FxRobot robot, TableView<?> table) throws Exception {
        selectRow(robot, table, "zlib");
        UiTestSupport.awaitNode(stage, "#inspectorDependenciesContent");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> !dependencyLinks(robot, "libpng").isEmpty());
    }

    private static void selectRow(FxRobot robot, TableView<?> table, String name) throws Exception {
        robot.interact(() -> {
            for (int i = 0; i < table.getItems().size(); i++) {
                if (table.getItems().get(i) instanceof PortRow row && row.name().equals(name)) {
                    table.getSelectionModel().select(i);
                    return;
                }
            }
            throw new AssertionError("no row for " + name);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> inspectorName(robot).equals(name));
    }

    private static String inspectorName(FxRobot robot) {
        return robot.lookup("#inspectorName").tryQuery()
                .map(node -> ((Label) node).getText())
                .orElse("");
    }

    private static Hyperlink dependencyLink(FxRobot robot, String name) {
        return dependencyLinks(robot, name).get(0);
    }

    private static java.util.List<Hyperlink> dependencyLinks(FxRobot robot, String name) {
        return links(robot.lookup("#portInspector").query(), name);
    }

    private static Hyperlink dependentsLink(FxRobot robot, String name) {
        return dependentsLinks(robot, name).get(0);
    }

    private static java.util.List<Hyperlink> dependentsLinks(FxRobot robot, String name) {
        return robot.lookup("#inspectorDependentsContent").tryQuery()
                .map(node -> links(node, name))
                .orElseGet(java.util.List::of);
    }

    private static java.util.List<Hyperlink> links(Node scope, String name) {
        String accessible = "Open " + name;
        return scope.lookupAll(".hyperlink").stream()
                .map(node -> (Hyperlink) node)
                .filter(link -> accessible.equals(link.getAccessibleText()))
                .toList();
    }

    private static boolean libpngRowVisible(FxRobot robot) {
        return robot.lookup(".table-row-cell").queryAllAs(TableRow.class).stream()
                .anyMatch(row -> row.getItem() instanceof PortRow port
                        && port.name().equals("libpng") && row.isVisible());
    }

    private TableView<?> rows(FxRobot robot, int expected) throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == expected;
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !context.state().loading().get());
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }
}
