package com.drfits.ports.portsgui.ui;

import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Geometry captured on hide and restored on reopen. Headless, no sleeps.
 *
 * <p>Stages only shrink here. Growing a shown Monocle stage reuses a pixel buffer whose limit a
 * previous smaller upload narrowed, and JavaFX throws inside its renderer; that noise is not our
 * contract to assert.
 */
@ExtendWith(ApplicationExtension.class)
class WindowBoundsTest {

    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
        stage.setScene(new Scene(new StackPane(), 800, 600));
        stage.setWidth(800);
        stage.setHeight(600);
        stage.show();
    }

    @Test
    void capturesTheWholeGeometry(FxRobot robot) {
        robot.interact(() -> {
            stage.setX(120);
            stage.setY(90);
        });

        WindowBounds bounds = WindowBounds.of(stage);

        assertEquals(120, bounds.x(), 1.0);
        assertEquals(90, bounds.y(), 1.0);
        assertEquals(800, bounds.width(), 1.0);
        assertEquals(600, bounds.height(), 1.0);
    }

    @Test
    void appliesTheWholeGeometry(FxRobot robot) {
        robot.interact(() -> new WindowBounds(10, 20, 640, 480).applyTo(stage));

        assertEquals(10, stage.getX(), 1.0);
        assertEquals(20, stage.getY(), 1.0);
        assertEquals(640, stage.getWidth(), 1.0);
        assertEquals(480, stage.getHeight(), 1.0);
    }

    @Test
    void ignoresGeometryThePlatformCouldNotMeasure(FxRobot robot) {
        double x = stage.getX();
        double width = stage.getWidth();

        robot.interact(() -> {
            new WindowBounds(Double.NaN, 10, 500, 500).applyTo(stage);
            new WindowBounds(10, 10, 0, 500).applyTo(stage);
        });

        assertEquals(x, stage.getX(), 0.5);
        assertEquals(width, stage.getWidth(), 0.5);
    }
}
