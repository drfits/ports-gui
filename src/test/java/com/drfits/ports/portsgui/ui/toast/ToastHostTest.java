package com.drfits.ports.portsgui.ui.toast;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Toast layer (#85): stacking cap, replacement, dismissal and sticky spinner, all on the FX thread. */
@ExtendWith(ApplicationExtension.class)
class ToastHostTest {

    private ToastHost host;

    @Start
    void start(Stage stage) {
        host = new ToastHost();
        StackPane root = new StackPane(host);
        StackPane.setAlignment(host, Pos.BOTTOM_LEFT);
        stage.setScene(new Scene(root, 480, 320));
        stage.show();
    }

    @Test
    void fourthToastDropsTheOldestAndKeepsThree() {
        runFx(() -> host.setAutoDismiss(Duration.seconds(10)));
        runFx(() -> {
            host.show(spec("a", "one"));
            host.show(spec("b", "two"));
            host.show(spec("c", "three"));
            host.show(spec("d", "four"));
        });

        assertEquals(3, fx(host::toastCount));
        assertEquals(List.of("two", "three", "four"), fx(this::texts));
        assertFalse(fx(() -> host.lookup("#toast-a") != null));
    }

    @Test
    void duplicateKeyReplacesTextInsteadOfStacking() {
        runFx(() -> host.setAutoDismiss(Duration.seconds(10)));
        runFx(() -> {
            host.show(spec("copy", "git copied"));
            host.show(ToastSpec.toast(ToastKind.SUCCESS, "copy", "git copied again"));
        });

        assertEquals(1, fx(host::toastCount));
        assertEquals(List.of("git copied again"), fx(this::texts));
    }

    @Test
    void nonStickyToastAutoDismissesWithoutBlocking() throws Exception {
        runFx(() -> host.setAutoDismiss(Duration.millis(80)));
        runFx(() -> host.show(spec("short", "gone soon")));

        WaitForAsyncUtils.waitFor(3, TimeUnit.SECONDS,
                () -> fx(host::toastCount) == 0);
        assertFalse(fx(() -> host.hasPendingTimer("short")));
    }

    @Test
    void clickDismissesImmediately() {
        runFx(() -> host.setAutoDismiss(Duration.seconds(10)));
        runFx(() -> host.show(spec("click", "dismiss me")));

        runFx(() -> {
            Node toast = host.lookup("#toast-click");
            assertNotNull(toast);
            assertNotNull(toast.getOnMouseClicked());
            toast.getOnMouseClicked().handle(null);
        });

        assertEquals(0, fx(host::toastCount));
    }

    @Test
    void spinnerStaysUntilCompletedAndIsReplacedByTheResult() throws Exception {
        runFx(() -> host.setAutoDismiss(Duration.millis(80)));
        runFx(() -> host.show(ToastSpec.progress("update-check", "Checking…")));

        assertFalse(fx(() -> host.hasPendingTimer("update-check")));
        WaitForAsyncUtils.sleep(200, TimeUnit.MILLISECONDS);
        assertEquals(1, fx(host::toastCount));

        runFx(() -> host.show(ToastSpec.toast(
                ToastKind.SUCCESS, "update-check", "Up to date")));

        assertEquals(1, fx(host::toastCount));
        assertTrue(fx(() -> host.hasPendingTimer("update-check")));
        assertEquals(List.of("Up to date"), fx(this::texts));
        WaitForAsyncUtils.waitFor(3, TimeUnit.SECONDS, () -> fx(host::toastCount) == 0);
    }

    @Test
    void relayReachesTheMountedHostAndGoesSilentAfterDetach() {
        ToastRelay relay = new ToastRelay();
        runFx(() -> relay.attach(host));
        runFx(() -> relay.success("language", "Language set to Deutsch"));

        assertEquals(1, fx(host::toastCount));
        assertEquals(List.of("Language set to Deutsch"), fx(this::texts));

        runFx(() -> relay.detach(host));
        runFx(() -> relay.error("language", "should not appear"));
        assertEquals(1, fx(host::toastCount));
    }

    private ToastSpec spec(String key, String text) {
        return ToastSpec.toast(ToastKind.INFO, key, text);
    }

    private List<String> texts() {
        return host.getChildren().stream()
                .map(node -> (Label) ((javafx.scene.layout.HBox) node).getChildren().get(1))
                .map(Label::getText)
                .toList();
    }

    private <T> T fx(Callable<T> read) {
        return WaitForAsyncUtils.waitForAsyncFx(2000, read);
    }

    private void runFx(Runnable action) {
        WaitForAsyncUtils.waitForAsyncFx(2000, () -> {
            action.run();
            return null;
        });
    }
}
