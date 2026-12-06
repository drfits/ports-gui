package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.ui.I18n;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.Clipboard;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bounded log card: cap, clear, follow checkbox, fixed height and background appends. */
@ExtendWith(ApplicationExtension.class)
class OperationConsoleTest {

    private OperationConsole console;

    @Start
    void start(Stage stage) {
        console = new OperationConsole(new I18n(Locale.ENGLISH));
        stage.setScene(new Scene(console, 480, 320));
        stage.show();
    }

    @AfterEach
    void tearDown() throws Exception {
        WaitForAsyncUtils.asyncFx((java.util.concurrent.Callable<Void>) () -> {
            console.close();
            return null;
        }).get(5, TimeUnit.SECONDS);
    }

    @Test
    void overflowKeepsTheNewestLinesAndBoundsTheView(FxRobot robot) {
        for (int i = 0; i < OperationLog.CAPACITY + 20; i++) {
            console.append("line-" + i);
        }
        robot.interact(console::flushNow);

        ListView<?> view = robot.lookup("#operationLog").queryAs(ListView.class);
        assertTrue(view.getItems().size() <= OperationLog.CAPACITY);
        assertTrue(view.getItems().size() <= OperationConsole.BATCH_MAX);
        assertEquals("line-" + (OperationLog.CAPACITY + 19),
                view.getItems().get(view.getItems().size() - 1));
    }

    @Test
    void backgroundAppendRendersOnTheFxThread(FxRobot robot) throws Exception {
        Thread writer = Thread.ofVirtual().start(() -> {
            for (int i = 0; i < 5; i++) {
                console.append("bg-" + i);
            }
        });
        writer.join(TimeUnit.SECONDS.toMillis(5));
        robot.interact(console::flushNow);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> robot.lookup("#operationLog").queryAs(ListView.class).getItems().size() == 5);
    }

    @Test
    void followIsACheckboxLabelledFollowOutput(FxRobot robot) {
        CheckBox follow = robot.lookup("#operationFollow").queryAs(CheckBox.class);
        assertTrue(follow.isSelected(), "follow is on by default");
        assertEquals("Follow output", follow.getText());

        robot.clickOn("#operationFollow");
        assertFalse(follow.isSelected());
        assertEquals("Follow output", follow.getText(), "the label never changes with the state");

        robot.clickOn("#operationFollow");
        assertTrue(follow.isSelected());
    }

    @Test
    void logHeaderSitsAboveAFixedHeightLog(FxRobot robot) {
        Label caption = robot.lookup("#operationLogCaption").queryAs(Label.class);
        assertEquals("Output", caption.getText());
        Node header = robot.lookup("#operationLogBar").query();
        ListView<?> log = robot.lookup("#operationLog").queryAs(ListView.class);
        assertTrue(header.localToScene(header.getBoundsInLocal()).getMinY()
                        < log.localToScene(log.getBoundsInLocal()).getMinY(),
                "the header row is above the log");

        robot.interact(() -> {
            log.getScene().getRoot().applyCss();
            log.getScene().getRoot().layout();
        });
        assertEquals(OperationConsole.LOG_HEIGHT, log.getHeight(), 1.0);
    }

    @Test
    void clearEmptiesTheViewAndKeepsTheConsoleUsable(FxRobot robot) {
        console.append("keep-me");
        robot.interact(console::flushNow);
        ListView<?> view = robot.lookup("#operationLog").queryAs(ListView.class);
        assertTrue(view.getItems().contains("keep-me"));

        robot.clickOn("#operationClear");
        assertTrue(view.getItems().isEmpty());

        console.append("after-clear");
        robot.interact(console::flushNow);
        assertTrue(view.getItems().contains("after-clear"));
        assertTrue(((CheckBox) robot.lookup("#operationFollow").query())
                .isSelected(), "clear never changes the follow state");
    }

    @Test
    void longLinesWrapInsideTheViewportAndCopyStaysRaw(FxRobot robot) {
        String raw = "  " + "lib/dependency/path/".repeat(40) + "tail   ";
        console.append(raw);
        robot.interact(console::flushNow);

        ListView<?> view = robot.lookup("#operationLog").queryAs(ListView.class);
        WaitForAsyncUtils.waitForFxEvents();
        robot.interact(() -> {
            view.applyCss();
            view.layout();
        });
        assertEquals(raw, view.getItems().get(0), "items keep the raw line for copy");
        ListCell<?> cell = robot.lookup(".operation-log .list-cell").queryAll().stream()
                .filter(ListCell.class::isInstance)
                .map(ListCell.class::cast)
                .filter(candidate -> candidate.getItem() != null)
                .findFirst().orElseThrow();
        Text text = (Text) cell.lookup(".text");
        double singleLine = robot.lookup(".operation-log .list-cell").queryAll().stream()
                .filter(ListCell.class::isInstance)
                .map(ListCell.class::cast)
                .filter(ListCell::isEmpty)
                .findFirst().orElseThrow().getHeight();
        assertTrue(cell.getHeight() > singleLine * 2, "long line wraps onto several lines");
        assertTrue(text.getLayoutBounds().getWidth() <= view.getWidth(),
                "wrapped text stays inside the viewport");
        for (Node bar : view.lookupAll(".scroll-bar")) {
            if (bar instanceof ScrollBar scrollBar
                    && scrollBar.getOrientation() == Orientation.HORIZONTAL) {
                assertFalse(scrollBar.isVisible(), "no horizontal scrollbar");
            }
        }

        robot.clickOn("#operationCopy");
        String[] copied = new String[1];
        robot.interact(() -> copied[0] = Clipboard.getSystemClipboard().getString());
        assertEquals(raw, copied[0], "copy keeps the raw line without added breaks");
    }

    @Test
    void copyOnAnEmptyConsoleIsHarmless(FxRobot robot) {
        robot.clickOn("#operationCopy");

        assertTrue(robot.lookup("#operationLog").queryAs(ListView.class).getItems().isEmpty());
    }
}
