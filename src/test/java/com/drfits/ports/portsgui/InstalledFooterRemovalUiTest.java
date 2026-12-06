package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.RefreshStamp;
import javafx.geometry.Bounds;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Feature 110: the Installed footer is gone and the refresh time lives in the status bar. */
@ExtendWith(ApplicationExtension.class)
class InstalledFooterRemovalUiTest {

    private Path home;
    private Stage stage;
    private AppContext context;
    private FakePortsGateway gateway;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-footer-removal");
        gateway = FakePortsGateway.gated();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void footerIsGoneAndTheTableMeetsTheStatusBar(FxRobot robot) throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");

        assertTrue(robot.lookup("#portsFooter").tryQuery().isEmpty(),
                "the duplicate footer must not exist");
        assertTrue(robot.lookup("#footerCountLabel").tryQuery().isEmpty());
        assertTrue(robot.lookup("#footerHint").tryQuery().isEmpty());
        assertTrue(robot.lookup("#statusLine").tryQuery().isEmpty());

        HBox refreshGroup = robot.lookup("#lastRefreshGroup").queryAs(HBox.class);
        assertFalse(refreshGroup.isVisible(), "no timestamp before the first successful read");
        assertFalse(refreshGroup.isManaged(), "a hidden timestamp must not reserve width");
        assertEquals("", robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText());

        gateway.releaseInstalled();
        awaitFirstRefresh(robot);

        robot.interact(this::layout);
        TableView<?> table = robot.lookup("#portsTable").queryAs(TableView.class);
        HBox statusBar = robot.lookup("#statusBar").queryAs(HBox.class);
        Bounds tableBounds = table.localToScene(table.getBoundsInLocal());
        Bounds barBounds = statusBar.localToScene(statusBar.getBoundsInLocal());
        double gap = barBounds.getMinY() - tableBounds.getMaxY();
        assertTrue(gap >= 0 && gap <= 16,
                "the table must grow to the status bar, gap=" + gap);
    }

    @Test
    void labelShowsRefreshTimeTooltipAndFollowsTheLocale(FxRobot robot) throws Exception {
        gateway.releaseInstalled();
        awaitFirstRefresh(robot);

        Label label = robot.lookup("#lastRefreshLabel").queryAs(Label.class);
        String expected = "Last refreshed " + RefreshStamp.format(
                context.state().refreshedAt().get(), ZoneId.systemDefault());
        assertEquals(expected, label.getText());
        assertTrue(label.isVisible());
        assertTrue(label.getTooltip().getText()
                .startsWith("Time of the last installed-ports refresh."));
        assertEquals(label.getText(), label.getAccessibleText());

        String time = expected.substring("Last refreshed ".length());
        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                label.getText().equals("Zuletzt aktualisiert " + time));
        assertTrue(label.isVisible());
    }

    @Test
    void failedReadKeepsTheTimestampAndReportsThroughAToast(FxRobot robot) throws Exception {
        gateway.releaseInstalled();
        awaitFirstRefresh(robot);
        String before = robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText();

        gateway.failInstalled("Error: database corrupted");
        robot.interact(() -> context.actions().refreshInstalled());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#toast-ports-read").tryQuery().isPresent());
        assertTrue(robot.lookup("#toast-ports-read").query().getAccessibleText()
                .contains("Could not read installed ports"));
        assertEquals(before, robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText(),
                "a failed read must not invent a new refresh time");
    }

    private void awaitFirstRefresh(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                context.state().refreshedAt().get() != null
                        && robot.lookup("#lastRefreshGroup").queryAs(HBox.class).isVisible());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#lastRefreshLabel").queryAs(Label.class).getText()
                        .startsWith("Last refreshed"));
    }

    private void layout() {
        Parent root = stage.getScene().getRoot();
        root.applyCss();
        root.layout();
    }
}
