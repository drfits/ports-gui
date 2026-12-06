package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.components.ModalHost;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless contract of the shared modal shell (#88): dismissal, focus and growth. */
@ExtendWith(ApplicationExtension.class)
class ModalShellTest {

    private Stage stage;
    private Scene scene;
    private StackPane root;
    private ModalHost host;
    private ModalRelay relay;
    private Button invoker;

    @Start
    void start(Stage stage) {
        this.stage = stage;
        invoker = new Button("Open");
        invoker.setId("shellInvoker");
        host = new ModalHost();
        root = new StackPane(invoker, host);
        scene = new Scene(root, 900, 640);
        scene.getStylesheets().add(UiTestSupport.stylesheet());
        stage.setScene(scene);
        stage.show();
        relay = new ModalRelay();
        relay.attach(host);
    }

    @AfterEach
    void tearDown(FxRobot robot) {
        robot.interact(() -> {
            relay.detach(host);
            host.dispose();
        });
    }

    @Test
    void escapeBackdropAndFooterCancelDismissExactlyOnce(FxRobot robot) throws Exception {
        ModalShell shell = show(robot, shell("m1"));
        AtomicInteger closes = closes(shell);
        assertEquals(0, closes.get());

        fireKey(robot, shell, KeyCode.ESCAPE, false);
        awaitClosed(robot);
        assertEquals(1, closes.get(), "Escape closes once");

        ModalShell second = show(robot, shell("m2"));
        AtomicInteger secondCloses = closes(second);
        Region backdrop = (Region) second.lookup("#m2Backdrop");
        assertNotNull(backdrop);
        robot.interact(() -> backdrop.fireEvent(press()));
        awaitClosed(robot);
        assertEquals(1, secondCloses.get(), "a backdrop press closes once");

        ModalShell third = new ModalShell("m3", "Title m3");
        third.content(new Label("Body m3"));
        third.actions(List.of(
                ModalShell.Action.secondary("m3Cancel", "Cancel", third::dismiss, true),
                ModalShell.Action.primary("m3Ok", "OK", () -> { })));
        show(robot, third);
        AtomicInteger thirdCloses = closes(third);
        Region card = (Region) third.lookup("#m3Card");
        robot.interact(() -> card.fireEvent(press()));
        assertFalse(third.isDismissed(), "a press inside the card must not dismiss");
        assertNull(third.lookup("#m3Close"), "the shell renders no corner close control");
        robot.interact(() -> ((Button) third.lookup("#m3Cancel")).fire());
        awaitClosed(robot);
        assertEquals(1, thirdCloses.get(), "the footer dismiss verb dismisses once");
    }

    @Test
    void footerUsesMacOsOrderAndThePrimaryIsAccented(FxRobot robot) throws Exception {
        ModalShell shell = show(robot, shell("m4"));

        List<String> order = UiTestSupport.onFx(() ->
                ((javafx.scene.Parent) shell.lookup("#m4Foot")).getChildrenUnmodifiable().stream()
                        .filter(node -> node instanceof Button)
                        .map(Node::getId)
                        .toList());
        assertEquals(List.of("m4Cancel", "m4Ok"), order,
                "secondary Cancel sits left of the primary action");
        Button cancel = (Button) shell.lookup("#m4Cancel");
        Button ok = (Button) shell.lookup("#m4Ok");
        assertTrue(cancel.isDefaultButton());
        assertFalse(ok.isDefaultButton());
        assertTrue(ok.getStyleClass().contains("accent"));
    }

    @Test
    void initialFocusAndTabCycleStayInsideTheCard(FxRobot robot) throws Exception {
        robot.interact(invoker::requestFocus);
        ModalShell shell = show(robot, shell("m5"));

        Node cancel = shell.lookup("#m5Cancel");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> UiTestSupport.onFx(() -> scene.getFocusOwner() == cancel));

        fireKey(robot, cancel, KeyCode.TAB, false);
        assertSame(ok(shell), focusOwner(), "Tab moves to the primary action");
        fireKey(robot, ok(shell), KeyCode.TAB, false);
        assertSame(cancel, focusOwner(),
                "Tab wraps to the first footer control, never the backdrop");
        fireKey(robot, cancel, KeyCode.TAB, true);
        assertSame(ok(shell), focusOwner(), "Shift+Tab walks backwards");
    }

    @Test
    void headerIsAFullWidthTitleBlockWithoutAButton(FxRobot robot) throws Exception {
        ModalShell shell = show(robot, shell("m5"));

        Boolean clean = UiTestSupport.onFx(() -> {
            Node head = shell.lookup("#m5Head");
            assertNotNull(head, "the header keeps its id");
            return ((javafx.scene.Parent) head).getChildrenUnmodifiable().stream()
                    .noneMatch(Button.class::isInstance);
        });
        assertTrue(clean, "the header holds no button");

        Double delta = UiTestSupport.onFx(() -> {
            Region head = (Region) shell.lookup("#m5Head");
            Region body = (Region) shell.lookup("#m5Body");
            return Math.abs(head.getWidth() - body.getWidth());
        });
        assertTrue(delta < 0.5, "the header spans the card content width: " + delta);
    }

    @Test
    void closingReturnsFocusToTheInvokingControl(FxRobot robot) throws Exception {
        robot.interact(invoker::requestFocus);
        ModalShell shell = show(robot, shell("m6"));
        assertTrue(UiTestSupport.onFx(() -> scene.getFocusOwner() != invoker));

        robot.interact(shell::dismiss);
        awaitClosed(robot);
        assertSame(invoker, focusOwner(), "focus returns to the control that opened the card");
    }

    @Test
    void growingBodyEnlargesTheCardAndKeepsTheFooterInside(FxRobot robot) throws Exception {
        ModalShell shell = new ModalShell("m7", "Grow");
        VBox body = new VBox(8);
        body.setId("m7Content");
        Label extra = new Label("Expanded details line one.\nExpanded details line two.");
        extra.setWrapText(true);
        extra.setVisible(false);
        extra.setManaged(false);
        body.getChildren().addAll(new Label("Summary"), extra);
        shell.content(body);
        shell.actions(List.of(ModalShell.Action.secondary("m7Cancel", "Cancel", () -> { }, true)));
        show(robot, shell);

        double collapsed = cardPrefHeight(shell);
        robot.interact(() -> {
            extra.setVisible(true);
            extra.setManaged(true);
        });
        // The card asks for the new body height; the holder applies it on the next pulse, which
        // is what the running app does. The preferred height is the component's own contract.
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            shell.requestLayout();
            shell.applyCss();
            shell.layout();
            return cardPrefHeight(shell) > collapsed;
        });
        assertFooterInside(shell);
    }

    private ModalShell show(FxRobot robot, ModalShell shell) throws Exception {
        robot.interact(() -> assertTrue(relay.show(shell)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> shell.getScene() != null);
        WaitForAsyncUtils.waitForFxEvents();
        return shell;
    }

    private void awaitClosed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> UiTestSupport.onFx(host::showing) == false);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void fireKey(FxRobot robot, Node target, KeyCode code, boolean shift) {
        assertNotNull(target);
        robot.interact(() -> target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code,
                shift, false, false, false)));
    }

    private Node focusOwner() {
        return UiTestSupport.onFx(scene::getFocusOwner);
    }

    /** The card's own preferred height; the holder applies it on the next pulse. */
    private double cardPrefHeight(ModalShell shell) {
        return UiTestSupport.onFx(() -> ((Region) shell.lookup("#" + shell.getId() + "Card"))
                .prefHeight(-1));
    }

    private double cardHeight(ModalShell shell) {
        return UiTestSupport.onFx(() -> ((Region) shell.lookup("#" + shell.getId() + "Card"))
                .getHeight());
    }

    private void assertFooterInside(ModalShell shell) {
        UiTestSupport.onFx(() -> {
            Node foot = shell.lookup("#" + shell.getId() + "Foot");
            Bounds bounds = foot.localToScene(foot.getBoundsInLocal());
            assertTrue(bounds.getMaxY() <= scene.getHeight(),
                    "footer must stay inside the window: " + bounds);
            return true;
        });
    }

    private static Button ok(ModalShell shell) {
        return (Button) shell.lookup("#" + shell.getId() + "Ok");
    }

    private static AtomicInteger closes(ModalShell shell) {
        AtomicInteger count = new AtomicInteger();
        shell.onClose(count::incrementAndGet);
        return count;
    }

    private static ModalShell shell(String id) {
        ModalShell shell = new ModalShell(id, "Title " + id);
        Label body = new Label("Body " + id);
        body.setId(id + "Content");
        shell.content(body);
        shell.subtitle("Subtitle " + id);
        shell.actions(List.of(
                ModalShell.Action.secondary(id + "Cancel", "Cancel", () -> { }, true),
                ModalShell.Action.primary(id + "Ok", "OK", () -> { })));
        return shell;
    }

    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 10, 10, 10, 10, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, true, null);
    }
}
