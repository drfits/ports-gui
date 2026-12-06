package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC4: the inspector is one flat pane with pinned head, section order and text status. */
@ExtendWith(ApplicationExtension.class)
class InspectorFlatUiTest {

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-flat");
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void flatPaneHasNoLegacyChromeAndKeepsItsSectionsInOrder(FxRobot robot) throws Exception {
        selectZlib(robot);

        Node inspector = robot.lookup("#portInspector").query();
        for (String legacy : List.of(".inspector-hero", ".link-chip", ".inspector-mode",
                ".eyebrow")) {
            assertTrue(inspector.lookup(legacy) == null, legacy + " must be gone");
        }
        assertFalse(robot.lookup("#inspectorVersion").queryAs(Label.class)
                .getStyleClass().contains("badge"), "the version is plain mono text");
        assertEquals("Active",
                robot.lookup("#inspectorStatusBadge").queryAs(Label.class).getText());
        assertEquals("zlib",
                robot.lookup("#inspectorName").queryAs(Label.class).getTooltip().getText(),
                "the pinned head exposes the full name");
        assertTrue(robot.lookup(".table-row-cell").queryAllAs(javafx.scene.control.TableRow.class)
                        .stream()
                        .filter(row -> row.getItem() instanceof PortRow port
                                && port.name().equals("zlib"))
                        .flatMap(row -> row.lookupAll(".row-marker-update").stream())
                        .anyMatch(node -> node instanceof Label label
                                && "U".equals(label.getText())),
                "the table keeps the U marker while the inspector reads Active");

        List<String> titles = UiTestSupport.onFx(() -> inspector
                .lookupAll(".inspector-section-title").stream()
                .map(node -> ((Label) node).getText()).toList());
        assertEquals(List.of("Overview", "Installed Versions", "Variants", "Dependencies",
                        "Required By"),
                titles, "Required By is a plain section header like Dependencies");
        int dependents = robot.lookup("#inspectorDependentsContent")
                .queryAs(javafx.scene.layout.Pane.class).getChildren().size();
        assertEquals(Integer.toString(dependents),
                robot.lookup("#inspectorDependentsCount").queryAs(Label.class).getText(),
                "the header counts the listed dependents");

        FlowPane deps = robot.lookup("#inspectorDependenciesContent").queryAs(FlowPane.class);
        assertTrue(deps.getChildren().stream().anyMatch(child ->
                        child instanceof Label label && "\u00B7".equals(label.getText())),
                "dependencies are separated by a middle dot");
        assertTrue(inspector.lookup(".source-build") != null, "source builds are amber text");

        robot.interact(() -> {
            for (int i = 0; i < table(robot).getItems().size(); i++) {
                if (table(robot).getItems().get(i) instanceof PortRow row
                        && row.name().equals("aom") && !row.active()) {
                    table(robot).getSelectionModel().select(i);
                    return;
                }
            }
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            Node badge = robot.lookup("#inspectorStatusBadge").tryQuery().orElse(null);
            return badge instanceof Label label && "Inactive".equals(label.getText());
        });
    }

    @Test
    void pinnedHeadDoesNotScroll(FxRobot robot) throws Exception {
        selectZlib(robot);
        robot.interact(() -> {
            stage.setHeight(400);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        Node head = robot.lookup("#inspectorHead").query();
        Bounds before = UiTestSupport.onFx(head::getBoundsInParent);
        ScrollPane scroll = robot.lookup("#inspectorScroll").queryAs(ScrollPane.class);
        robot.interact(() -> scroll.setVvalue(1));
        WaitForAsyncUtils.waitForFxEvents();
        robot.interact(() -> stage.getScene().getRoot().layout());
        assertEquals(before, UiTestSupport.onFx(head::getBoundsInParent),
                "the head never moves with the body");
    }

    private void selectZlib(FxRobot robot) throws Exception {
        robot.interact(() -> {
            robot.lookup("#activeOnlyCheck").queryAs(CheckBox.class).setSelected(false);
            robot.lookup("#requestedOnlyCheck").queryAs(CheckBox.class).setSelected(false);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                table(robot).getItems().size() == 3);
        robot.interact(() -> {
            for (int i = 0; i < table(robot).getItems().size(); i++) {
                if (table(robot).getItems().get(i) instanceof PortRow row
                        && row.name().equals("zlib")) {
                    table(robot).getSelectionModel().select(i);
                    return;
                }
            }
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorDescription").queryAs(Label.class).getText()
                        .contains("lossless"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#inspectorDependenciesContent").tryQuery().isPresent());
    }

    private static TableView<?> table(FxRobot robot) {
        return robot.lookup("#portsTable").queryAs(TableView.class);
    }
}
