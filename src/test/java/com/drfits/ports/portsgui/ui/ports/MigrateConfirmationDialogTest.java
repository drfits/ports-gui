package com.drfits.ports.portsgui.ui.ports;

import atlantafx.base.theme.PrimerLight;
import com.drfits.ports.portsgui.ui.AppStylesheet;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.components.ModalHost;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import javafx.application.Application;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Migrate confirmation (#120): lead, facts, command, 480 card, footer, dismissal, confirm-once. */
@ExtendWith(ApplicationExtension.class)
class MigrateConfirmationDialogTest {

    private final I18n i18n = new I18n(Locale.ENGLISH);
    private final ModalRelay modals = new ModalRelay();
    private ModalHost host;

    @Start
    void start(Stage stage) {
        Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
        host = new ModalHost();
        Scene scene = new Scene(new StackPane(new Label("host"), host), 820, 560);
        AppStylesheet.install(scene);
        stage.setScene(scene);
        stage.show();
        modals.attach(host);
    }

    @Test
    void showsLeadThreeFactsTheCommandAndMacOsFooter(FxRobot robot) throws Exception {
        AtomicInteger confirmed = new AtomicInteger();
        mount(robot, "/opt/local/bin/port", confirmed::incrementAndGet);
        awaitLayout();

        assertEquals("Migrate MacPorts", label("#migrateModalTitle").getText());
        assertEquals("Reinstalls the MacPorts base and any installed ports that are not "
                        + "compatible with this Mac.",
                label("#migrateLead").getText(), "the sheet opens with one lead sentence");
        assertNull(host.lookup("#migrateBody"), "the packed body paragraph is retired");

        assertEquals("Access", label("#migrateFactAccess").getText());
        assertEquals("Administrator rights. macOS asks for your password.",
                label("#migrateFactAccessValue").getText());
        assertEquals("Time", label("#migrateFactTime").getText());
        assertEquals("Can take a long time; incompatible ports are rebuilt from source.",
                label("#migrateFactTimeValue").getText());
        assertEquals("Run after", label("#migrateFactAfter").getText());
        assertEquals("A major macOS upgrade or a move to a different CPU.",
                label("#migrateFactAfterValue").getText());
        assertEquals(92, grid().getColumnConstraints().get(0).getPrefWidth(), 0.5,
                "the fact labels keep the 92 px column");

        assertEquals("Command", label("#migrateCommandLabel").getText());
        assertEquals("sudo /opt/local/bin/port -N migrate",
                label("#migrateCommand").getText());
        assertTrue(label("#migrateCommand").getStyleClass().contains("mono"));

        assertEquals(List.of("migrateCancel", "migrateConfirm"), footerOrder());
        Button cancel = button("#migrateCancel");
        Button migrate = button("#migrateConfirm");
        assertEquals("Cancel", cancel.getText());
        assertFalse(cancel.isDefaultButton(), "Cancel must not be the default action");
        assertFalse(cancel.getStyleClass().contains("accent"));
        assertEquals("Migrate", migrate.getText());
        assertTrue(migrate.isDefaultButton());
        assertTrue(migrate.getStyleClass().contains("accent"));
    }

    @Test
    void cardIsFourHundredEightyAndFitsTheNarrowWindow(FxRobot robot) throws Exception {
        mount(robot, "/opt/local/bin/port", () -> { });
        awaitLayout();

        Region card = (Region) UiFx.onFx(() -> host.lookup("#migrateModalCard"));
        assertEquals(480, card.getPrefWidth(), 0.5, "the card is 480 px wide");
        assertEquals(480, card.getMaxWidth(), 0.5);
        assertEquals(480, card.getLayoutBounds().getWidth(), 0.5);
        assertFalse(verticalBodyScrollbar(), "no body scrollbar at the 820×560 minimum");
        assertEquals(324, label("#migrateFactTimeValue").getWidth(), 0.5,
                "the fact value column is not clipped");
    }

    @Test
    void confirmRunsExactlyOnceAndUnmountsFirst(FxRobot robot) throws Exception {
        AtomicInteger confirmed = new AtomicInteger();
        mount(robot, "/opt/local/bin/port", () -> {
            assertFalse(host.showing(), "the card is gone before the command starts");
            confirmed.incrementAndGet();
        });

        robot.interact(() -> button("#migrateConfirm").fire());
        awaitClosed(robot);

        assertEquals(1, confirmed.get());
    }

    @Test
    void cancelEscapeAndBackdropRunNothing(FxRobot robot) throws Exception {
        AtomicInteger confirmed = new AtomicInteger();

        mount(robot, "", confirmed::incrementAndGet);
        robot.interact(() -> button("#migrateCancel").fire());
        awaitClosed(robot);

        mount(robot, "", confirmed::incrementAndGet);
        fireEscape(robot);
        awaitClosed(robot);

        mount(robot, "", confirmed::incrementAndGet);
        Region backdrop = (Region) host.lookup("#migrateModalBackdrop");
        robot.interact(() -> backdrop.fireEvent(press()));
        awaitClosed(robot);

        mount(robot, "", confirmed::incrementAndGet);
        assertNull(host.lookup("#migrateModalClose"), "no corner close control remains");
        robot.interact(() -> button("#migrateCancel").fire());
        awaitClosed(robot);

        assertEquals(0, confirmed.get(), "no dismissal path runs the migration");
        assertFalse(host.showing());
    }

    @Test
    void rejectedMountRunsNothing(FxRobot robot) {
        AtomicInteger confirmed = new AtomicInteger();
        mount(robot, "", () -> { });
        mount(robot, "", confirmed::incrementAndGet);

        assertEquals(0, confirmed.get());
        assertTrue(host.showing(), "the first card stays mounted");
    }

    private void mount(FxRobot robot, String executable, Runnable onConfirmed) {
        robot.interact(() -> MigrateConfirmationDialog.show(modals, i18n, executable,
                onConfirmed));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void awaitLayout() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> host.lookup("#migrateModalCard") != null
                        && host.lookup("#migrateModalCard").getLayoutBounds().getWidth() > 0);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void awaitClosed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !UiFx.onFx(host::showing));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void fireEscape(FxRobot robot) {
        Node target = host.lookup("#migrateCancel");
        robot.interact(() -> target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.ESCAPE, false, false, false, false)));
    }

    private boolean verticalBodyScrollbar() {
        ScrollPane body = (ScrollPane) UiFx.onFx(() -> host.lookup("#migrateModalBody"));
        return UiFx.onFx(() -> body.lookupAll(".scroll-bar").stream()
                .anyMatch(node -> node instanceof ScrollBar bar
                        && bar.getOrientation() == Orientation.VERTICAL && bar.isVisible()));
    }

    private Label label(String selector) {
        return (Label) UiFx.onFx(() -> host.lookup(selector));
    }

    private Button button(String selector) {
        return (Button) UiFx.onFx(() -> host.lookup(selector));
    }

    private GridPane grid() {
        return (GridPane) UiFx.onFx(() -> host.lookup("#migrateFacts"));
    }

    private List<String> footerOrder() {
        return UiFx.onFx(() -> ((Region) host.lookup("#migrateModalFoot"))
                .getChildrenUnmodifiable().stream()
                .filter(node -> node instanceof Button)
                .map(Node::getId)
                .toList());
    }

    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    /** Local FX bridge; the shared helper lives in another package. */
    private static final class UiFx {
        private UiFx() {
        }

        static <T> T onFx(java.util.concurrent.Callable<T> callable) {
            return WaitForAsyncUtils.waitForAsyncFx(5000, callable);
        }
    }
}
