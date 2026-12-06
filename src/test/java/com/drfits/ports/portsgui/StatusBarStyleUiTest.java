package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.config.Theme;
import javafx.scene.Node;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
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
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC10: the status bar is text only, uses the 13/11.5/11/10 scale and reads in light mode. */
@ExtendWith(ApplicationExtension.class)
class StatusBarStyleUiTest {

    private static final Set<Double> SIZES = Set.of(13.0, 11.5, 11.0, 10.0);

    private Path home;
    private AppContext context;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-status");
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW,
                FakePortsGateway.standard());
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void statusBarHasOnlyTextAndTheAllowedTypeScale(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#macPortsLabel").tryQuery().isPresent());
        HBox bar = robot.lookup("#statusBar").queryAs(HBox.class);
        assertTrue(bar.lookup(".badge") == null, "no badge nodes in the status bar");
        assertTrue(bar.lookup(".pill") == null, "no pill nodes in the status bar");

        List<Labeled> labels = UiTestSupport.onFx(() -> bar.lookupAll(".label").stream()
                .filter(Labeled.class::isInstance)
                .map(Labeled.class::cast)
                .toList());
        labels.forEach(label -> {
            double size = UiTestSupport.onFx(() -> label.getFont().getSize());
            assertTrue(SIZES.contains(round(size)),
                    label.getId() + " font " + size + " outside the 13/11.5/11/10 scale");
        });
    }

    @Test
    void lightSecondaryTextKeepsAFourPointFiveContrast(FxRobot robot) throws Exception {
        if (context.themeManager().effectiveTheme() == Theme.DARK) {
            robot.interact(() -> context.themeManager().toggle());
        }
        WaitForAsyncUtils.waitForFxEvents();
        HBox bar = robot.lookup("#statusBar").queryAs(HBox.class);
        Node text = robot.lookup("#macPortsLabel").query();
        double contrast = UiTestSupport.onFx(() -> {
            Color fg = (Color) ((Labeled) text).getTextFill();
            Color bg = (Color) bar.getBackground().getFills().get(0).getFill();
            return ratio(fg, bg);
        });
        assertTrue(contrast >= 4.5, "light secondary status text contrast " + contrast);
    }

    @Test
    void narrowStatusKeepsEssentialMetricsFullAndDropsOptionalOnes(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#macPortsLabel").tryQuery().isPresent());
        robot.interact(() -> {
            stage.setWidth(560);
            stage.setHeight(700);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitFx(() -> stage.getScene().getWidth() <= 561);
        robot.interact(() -> stage.getScene().getRoot().layout());

        for (String id : List.of("#macPortsLabel", "#installedLabel", "#diskLabel")) {
            Labeled label = robot.lookup(id).queryAs(Labeled.class);
            double width = UiTestSupport.onFx(label::getWidth);
            double pref = UiTestSupport.onFx(() -> label.prefWidth(-1));
            assertTrue(width + 0.5 >= pref,
                    id + " is ellipsized at 560 px (" + width + " < " + pref + ")");
        }
        for (String id : List.of("#prefixLabel", "#prefixSeparator", "#indexSyncButton",
                "#indexSeparator", "#lastRefreshGroup")) {
            Node node = robot.lookup(id).query();
            assertFalse(UiTestSupport.onFx(node::isVisible), id + " must drop at narrow width");
            assertFalse(UiTestSupport.onFx(node::isManaged), id + " must free its width");
        }
    }

    private static double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static double ratio(Color one, Color two) {
        double a = luminance(one) + 0.05;
        double b = luminance(two) + 0.05;
        return Math.max(a, b) / Math.min(a, b);
    }

    private static double luminance(Color color) {
        return 0.2126 * channel(color.getRed()) + 0.7152 * channel(color.getGreen())
                + 0.0722 * channel(color.getBlue());
    }

    private static double channel(double value) {
        return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }
}
