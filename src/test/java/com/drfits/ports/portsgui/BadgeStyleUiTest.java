package com.drfits.ports.portsgui;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import com.drfits.ports.portsgui.ui.badges.Badge;
import com.drfits.ports.portsgui.ui.badges.ShortcutChip;
import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Badge and shortcut-chip CSS (#52, #99): every tone resolves its looked-up colours in Primer Dark
 * and Primer Light, the shared badge is 20 px tall with a 10.5 px label and 9 px side insets, and
 * every tone clears 4.5:1 text contrast on the app surface in both themes.
 */
@ExtendWith(ApplicationExtension.class)
class BadgeStyleUiTest {

    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
    }

    @AfterEach
    void restoreLightTheme() {
        Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
    }

    @Test
    void tonesResolveInBothThemes(FxRobot robot) {
        for (Badge.Tone tone : Badge.Tone.values()) {
            Paint light = resolveBackground(robot, tone, false);
            Paint dark = resolveBackground(robot, tone, true);
            assertNotNull(light, tone + " light background must resolve");
            assertNotNull(dark, tone + " dark background must resolve");
            assertNotEquals(light, dark, tone + " must flip with the theme");
        }
    }

    private Paint resolveBackground(FxRobot robot, Badge.Tone tone, boolean dark) {
        AtomicReference<Paint> paint = new AtomicReference<>();
        robot.interact(() -> {
            Label badge = Badge.of("Active", tone, true);
            show(dark, new VBox(badge));
            paint.set(backgroundOf(badge));
        });
        return paint.get();
    }

    @Test
    void badgeGeometryDotAndTextFollowThePrototype(FxRobot robot) {
        AtomicReference<Label> active = new AtomicReference<>();
        robot.interact(() -> {
            Label badge = mount(Badge.Tone.SUCCESS, false);
            active.set(badge);
        });
        Label badge = active.get();
        assertEquals(20, badge.getHeight(), 0.5, "badge height is the 20 px macOS minimum control");
        assertEquals(10.5, badge.getFont().getSize(), 0.1, "badge type is the 10.5 px legibility floor");
        assertEquals(9, badge.getPadding().getLeft(), 0.5, "left inset");
        assertEquals(9, badge.getPadding().getRight(), 0.5, "right inset");
        assertNotEquals(Color.TRANSPARENT, badge.getTextFill(), "text fill resolves");
        Region dot = (Region) badge.getGraphic();
        assertNotNull(dot, "active badge carries a dot");
        assertEquals(6, dot.getWidth(), 0.5);
        assertNotNull(dot.getBackground(), "dot background resolves");
        assertEquals(badge.getTextFill(),
                dot.getBackground().getFills().get(0).getFill(), "dot inherits the tone colour");
    }

    @Test
    void compactBadgeAndPillKeepTheirOwnMetrics(FxRobot robot) {
        AtomicReference<List<Label>> nodes = new AtomicReference<>();
        robot.interact(() -> {
            Label installed = Badge.of("Installed", Badge.Tone.SUCCESS);
            installed.getStyleClass().add("installed-badge");
            Label pill = new Label("10.5.0");
            pill.getStyleClass().add("pill");
            show(false, new VBox(4, installed, pill));
            nodes.set(List.of(installed, pill));
        });
        Label installed = nodes.get().get(0);
        assertEquals(18, installed.getHeight(), 0.5, "table badges stay compact at 18 px");
        assertEquals(10, installed.getFont().getSize(), 0.1, "table badges keep their 10 px type");
        assertEquals(7, installed.getPadding().getRight(), 0.5, "table badge side inset");
        Label pill = nodes.get().get(1);
        assertEquals(11, pill.getPadding().getRight(), 0.5, "pill side inset");
        assertEquals(3, pill.getPadding().getTop(), 0.5, "pill keeps its vertical padding");
    }

    @Test
    void everyToneClearsHIGContrastInBothThemes(FxRobot robot) {
        for (Badge.Tone tone : Badge.Tone.values()) {
            for (boolean dark : new boolean[]{false, true}) {
                double ratio = contrastOnSurfaces(robot, tone, dark);
                assertTrue(ratio >= 4.5,
                        tone + (dark ? " dark" : " light") + " contrast is " + ratio);
            }
        }
    }

    private double contrastOnSurfaces(FxRobot robot, Badge.Tone tone, boolean dark) {
        AtomicReference<Double> ratio = new AtomicReference<>();
        robot.interact(() -> {
            Label badge = Badge.of("Active", tone, true);
            VBox root = new VBox(badge);
            show(dark, root);
            Color fg = (Color) badge.getTextFill();
            Color surface = (Color) root.getBackground().getFills().get(0).getFill();
            Color bg = blend((Color) backgroundOf(badge), surface);
            ratio.set(relativeLuminance(fg) > relativeLuminance(bg)
                    ? (relativeLuminance(fg) + 0.05) / (relativeLuminance(bg) + 0.05)
                    : (relativeLuminance(bg) + 0.05) / (relativeLuminance(fg) + 0.05));
        });
        return ratio.get();
    }

    private static Color blend(Color fill, Color surface) {
        double alpha = fill.getOpacity();
        return new Color(
                fill.getRed() * alpha + surface.getRed() * (1 - alpha),
                fill.getGreen() * alpha + surface.getGreen() * (1 - alpha),
                fill.getBlue() * alpha + surface.getBlue() * (1 - alpha), 1);
    }

    private static double relativeLuminance(Color color) {
        return 0.2126 * channel(color.getRed()) + 0.7152 * channel(color.getGreen())
                + 0.0722 * channel(color.getBlue());
    }

    private static double channel(double value) {
        return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    @Test
    void highlightedChipIsBrighterThanTheMutedOne(FxRobot robot) {
        AtomicReference<List<Label>> chips = new AtomicReference<>();
        robot.interact(() -> chips.set(mountChips(false)));
        Label muted = chips.get().get(0);
        Label highlighted = chips.get().get(1);
        assertNotEquals(muted.getTextFill(), highlighted.getTextFill(),
                "highlight raises the text fill above the muted default");
        assertEquals(10, muted.getFont().getSize(), 0.1, "chip font is 10 px");
    }

    private Label mount(Badge.Tone tone, boolean dark) {
        Label badge = Badge.of("Active", tone, true);
        show(dark, new VBox(badge));
        return badge;
    }

    private List<Label> mountChips(boolean dark) {
        Label muted = ShortcutChip.of(ShortcutChip.CMD_F);
        Label highlighted = ShortcutChip.of(ShortcutChip.CMD_C, true);
        List<Label> chips = new ArrayList<>();
        chips.add(muted);
        chips.add(highlighted);
        show(dark, new VBox(new HBox(4, muted), new HBox(4, highlighted)));
        return chips;
    }

    private void show(boolean dark, Parent root) {
        Application.setUserAgentStylesheet(dark
                ? new PrimerDark().getUserAgentStylesheet()
                : new PrimerLight().getUserAgentStylesheet());
        root.getStyleClass().add("app-root");
        Scene scene = new Scene(root, 320, 120);
        scene.getStylesheets().add(UiTestSupport.stylesheet());
        stage.setScene(scene);
        stage.show();
        root.applyCss();
        root.layout();
    }

    private static Paint backgroundOf(Label label) {
        return label.getBackground().getFills().get(0).getFill();
    }
}
