package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.ui.ports.InstallPreviewPane;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC15–AC17: the preview is inline at 1000 px and replaces the list below it. */
@ExtendWith(ApplicationExtension.class)
class SearchPreviewLayoutUiTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;
    private TextField queryField;
    private TableView<PortSearchHit> results;

    @Start
    @SuppressWarnings("unchecked")
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-search-preview");
        gateway = FakePortsGateway.standard().withGenericDetails();
        context = UiTestSupport.show(stage, home, UiTestSupport.SEARCH_VIEW, gateway,
                FakeDiskUsagePort.standard(), null);
        stage.setWidth(1000);
        stage.setHeight(700);
        queryField = (TextField) stage.getScene().getRoot().lookup("#queryField");
        results = (TableView<PortSearchHit>) stage.getScene().getRoot().lookup("#resultsTable");
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void wideShows320PaneBehindOneDividerAndCloseKeepsSelection(FxRobot robot) throws Exception {
        searchAndSelect(robot, "libpng");
        UiTestSupport.awaitFx(() -> node("#detailPanel").isVisible());

        Node pane = node("#detailPanel");
        assertEquals(320.0, UiTestSupport.onFx(pane::getLayoutBounds).getWidth(), 0.5);
        Node table = node("#resultsTable");
        Bounds tableBounds = UiTestSupport.onFx(
                () -> table.localToScene(table.getBoundsInLocal()));
        Bounds paneBounds = UiTestSupport.onFx(
                () -> pane.localToScene(pane.getBoundsInLocal()));
        assertTrue(paneBounds.getMinX() - tableBounds.getMaxX() >= 8,
                "a 12 px gutter keeps the table's rounded corners clear of the divider, got "
                        + (paneBounds.getMinX() - tableBounds.getMaxX()));
        assertTrue(UiTestSupport.onFx(table::isVisible));
        assertTrue(UiTestSupport.onFx(() -> node("#installPreviewClose").isVisible()));
        assertFalse(UiTestSupport.onFx(() -> node("#installPreviewBack").isVisible()));
        assertTrue(UiTestSupport.onFx(() -> node("#installPreviewClose").getAccessibleText() != null
                && !node("#installPreviewClose").getAccessibleText().isBlank()));

        robot.interact(() -> ((javafx.scene.control.Button) node("#installPreviewClose")).fire());
        UiTestSupport.awaitFx(() -> !node("#detailPanel").isVisible());
        assertEquals("libpng", selectedName());
        assertTrue(UiTestSupport.onFx(() -> node("#resultsTable").isVisible()));
    }

    @Test
    void compactSwapsListForPreviewAndKeepsSelection(FxRobot robot) throws Exception {
        robot.interact(() -> {
            stage.setWidth(820);
            stage.setHeight(560);
        });
        UiTestSupport.awaitFx(() -> stage.getScene().getWidth() < 1000);

        searchAndSelect(robot, "libpng");
        UiTestSupport.awaitFx(() -> node("#detailPanel").isVisible());
        assertFalse(UiTestSupport.onFx(() -> node("#resultsTable").isVisible()));
        assertTrue(UiTestSupport.onFx(() -> node("#installPreviewBack").isVisible()));
        assertFalse(UiTestSupport.onFx(() -> node("#installPreviewClose").isVisible()));
        assertNoHorizontalOverflow();

        robot.interact(() -> ((javafx.scene.control.Button) node("#installPreviewBack")).fire());
        UiTestSupport.awaitFx(() -> !node("#detailPanel").isVisible());
        assertTrue(UiTestSupport.onFx(() -> node("#resultsTable").isVisible()));
        assertEquals("libpng", selectedName());

        robot.interact(() -> results.getSelectionModel().select(
                results.getSelectionModel().getSelectedIndex()));
        robot.interact(results::requestFocus);
        UiTestSupport.awaitFx(results::isFocused);
        robot.push(javafx.scene.input.KeyCode.ENTER);
        UiTestSupport.awaitFx(() -> node("#detailPanel").isVisible());
        robot.interact(() -> {
            stage.setWidth(1000);
            stage.setHeight(700);
        });
        UiTestSupport.awaitFx(() -> node("#resultsTable").isVisible()
                && node("#detailPanel").isVisible());
        assertEquals("libpng", selectedName());
        assertEquals(320.0, UiTestSupport.onFx(() -> node("#detailPanel")
                .getLayoutBounds().getWidth()), 0.5);
    }

    @Test
    void labelsStayInsideThePaneAtBothWidths(FxRobot robot) throws Exception {
        searchAndSelect(robot, "libpng");
        UiTestSupport.awaitFx(() -> node("#detailPanel").isVisible());
        assertLabelsInsidePane();

        robot.interact(() -> {
            stage.setWidth(820);
            stage.setHeight(560);
        });
        UiTestSupport.awaitFx(() -> stage.getScene().getWidth() < 1000
                && node("#installPreviewBack").isVisible());
        assertLabelsInsidePane();
        assertNoHorizontalOverflow();
    }

    @Test
    void russianActionVerbAndCaptionNeverClip(FxRobot robot) throws Exception {
        robot.interact(() -> context.state().replacePorts(List.of(
                new PortRow(new PortEntry("zlib", "1.3.1_0", true), null))));
        robot.interact(() -> context.i18n().setLocale(Locale.forLanguageTag("ru")));

        searchAndSelect(robot, "zlib");
        UiTestSupport.awaitFx(() -> node("#detailPanel").isVisible());
        robot.interact(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });

        Button show = (Button) node("#installPreviewShowInstalled");
        assertEquals("Показать в установленных", UiTestSupport.onFx(show::getText));
        assertTrue(UiTestSupport.onFx(show::getWidth) + 0.5
                >= UiTestSupport.onFx(() -> show.prefWidth(-1)),
                "the action verb is never ellipsized");
        assertFalse(UiTestSupport.onFx(show::isWrapText));

        Label hint = (Label) node("#installPreviewInstalledHint");
        assertTrue(UiTestSupport.onFx(hint::isWrapText), "the hint shrinks or wraps first");
        assertTrue(UiTestSupport.onFx(hint::getHeight) > 0,
                "the installed hint stays visible");

        HBox row = (HBox) node("#installPreviewMaintainers").getParent();
        Label caption = (Label) row.getChildren().get(0);
        assertEquals("Сопровождающие", UiTestSupport.onFx(caption::getText));
        assertTrue(UiTestSupport.onFx(caption::getWidth) + 1.0
                >= UiTestSupport.onFx(() -> caption.prefWidth(-1)),
                "the ru caption column fits the label: width "
                        + UiTestSupport.onFx(caption::getWidth) + " pref "
                        + UiTestSupport.onFx(() -> caption.prefWidth(-1)));
    }

    @Test
    void contentWidthConstantIsGone() {
        Field[] fields = InstallPreviewPane.class.getDeclaredFields();
        assertTrue(Arrays.stream(fields).noneMatch(field -> "CONTENT_WIDTH".equals(field.getName())),
                "the fixed 300 px content width no longer exists");
    }

    private void assertLabelsInsidePane() throws Exception {
        UiTestSupport.awaitFx(() -> node("#installPreviewDescription") != null
                && node("#installPreviewDescription").getLayoutBounds().getWidth() > 0);
        Node pane = node("#detailPanel");
        Bounds paneBounds = UiTestSupport.onFx(
                () -> pane.localToScene(pane.getBoundsInLocal()));
        for (String selector : new String[]{"#installPreviewDescription",
                "#installPreviewHomepage", "#installPreviewMaintainers",
                "#installPreviewCategories"}) {
            Node label = UiTestSupport.node(stage, selector);
            if (label == null) {
                continue;
            }
            Bounds bounds = UiTestSupport.onFx(
                    () -> label.localToScene(label.getBoundsInLocal()));
            assertTrue(bounds.getMaxX() <= paneBounds.getMaxX() + 0.5,
                    selector + " must stay inside the pane");
        }
    }

    private void assertNoHorizontalOverflow() {
        double sceneWidth = UiTestSupport.onFx(() -> stage.getScene().getWidth());
        Node pane = node("#detailPanel");
        Bounds bounds = UiTestSupport.onFx(() -> pane.localToScene(pane.getBoundsInLocal()));
        assertTrue(bounds.getMaxX() <= sceneWidth + 0.5, "preview fits the 820 px window");
    }

    private void searchAndSelect(FxRobot robot, String name) throws Exception {
        WaitForAsyncUtils.waitForAsyncFx(1000, () -> queryField.setText("li"));
        UiTestSupport.awaitFx(() -> results.getItems().size() == 3);
        int index = UiTestSupport.onFx(() -> {
            for (int i = 0; i < results.getItems().size(); i++) {
                if (results.getItems().get(i).name().equals(name)) {
                    return i;
                }
            }
            return -1;
        });
        assertTrue(index >= 0);
        robot.interact(() -> results.getSelectionModel().select(index));
        UiTestSupport.awaitFx(() -> name.equals(text("#installPreviewName")));
    }

    private String selectedName() {
        return UiTestSupport.onFx(() -> results.getSelectionModel().getSelectedItem() == null
                ? null : results.getSelectionModel().getSelectedItem().name());
    }

    private String text(String selector) {
        return UiTestSupport.text(stage, selector);
    }

    private Node node(String selector) {
        Node node = UiTestSupport.node(stage, selector);
        assertNotNull(node, selector);
        return node;
    }
}
