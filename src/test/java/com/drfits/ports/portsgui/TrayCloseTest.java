package com.drfits.ports.portsgui;

import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Close-to-background guard. No AWT, no Platform.exit, no sleeps. */
@ExtendWith(ApplicationExtension.class)
class TrayCloseTest {

    private Stage stage;

    @Start
    void start(Stage stage) {
        this.stage = stage;
        stage.setScene(new Scene(new StackPane(), 320, 200));
        stage.show();
    }

    @Test
    void liveTrayHidesTheStageWithoutQuitting(FxRobot robot) {
        AtomicInteger quits = new AtomicInteger();
        EventHandler<WindowEvent> handler =
                PortsGuiApplication.closeRequestHandler(() -> true, stage::hide,
                        quits::incrementAndGet);
        WindowEvent event = new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST);

        robot.interact(() -> handler.handle(event));

        assertTrue(event.isConsumed());
        assertFalse(stage.isShowing());
        assertEquals(0, quits.get());
    }

    @Test
    void noTrayQuitsInsteadOfHiding(FxRobot robot) {
        AtomicInteger quits = new AtomicInteger();
        AtomicBoolean hidden = new AtomicBoolean();
        EventHandler<WindowEvent> handler =
                PortsGuiApplication.closeRequestHandler(() -> false,
                        () -> hidden.set(true), quits::incrementAndGet);
        WindowEvent event = new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST);

        robot.interact(() -> handler.handle(event));

        assertTrue(event.isConsumed());
        assertTrue(stage.isShowing());
        assertFalse(hidden.get(), "a disabled tray must not hide the window");
        assertEquals(1, quits.get());
    }

    @Test
    void closingQuitsUnlessTheTrayAndTheSettingBothAllowBackground() {
        assertFalse(PortsGuiApplication.keepInBackground(true, true, false),
                "the default close setting quits");
        assertFalse(PortsGuiApplication.keepInBackground(true, false, true),
                "a tray without its icon cannot bring the window back");
        assertFalse(PortsGuiApplication.keepInBackground(false, true, true),
                "an inactive tray cannot bring the window back");
        assertTrue(PortsGuiApplication.keepInBackground(true, true, true));
    }

    @Test
    void theTrayDecisionIsReadWhenTheEventArrives(FxRobot robot) {
        AtomicBoolean background = new AtomicBoolean(false);
        AtomicInteger hides = new AtomicInteger();
        AtomicInteger quits = new AtomicInteger();
        EventHandler<WindowEvent> handler = PortsGuiApplication.closeRequestHandler(
                background::get, hides::incrementAndGet, quits::incrementAndGet);

        robot.interact(() -> handler.handle(
                new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST)));
        assertEquals(1, quits.get());

        background.set(true);
        robot.interact(() -> handler.handle(
                new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST)));

        assertEquals(1, hides.get());
        assertEquals(1, quits.get());
    }
}
