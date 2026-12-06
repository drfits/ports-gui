package com.drfits.ports.portsgui.ui.ports;

import atlantafx.base.theme.PrimerLight;
import com.drfits.ports.portsgui.core.MyAppsProfile.Problem;
import com.drfits.ports.portsgui.ui.AppStylesheet;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.components.ModalHost;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import javafx.application.Application;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** My Apps list error on the shared modal shell (#108, #123): one title, one muted lead, one Close. */
@ExtendWith(ApplicationExtension.class)
class ProfileErrorDialogTest {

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
    void everyProblemMountsWithItsOwnTitleAndOneNeutralClose(FxRobot robot) throws Exception {
        List<Problem> problems = List.of(Problem.UNREADABLE, Problem.TOO_LARGE, Problem.EMPTY,
                Problem.MALFORMED);
        List<String> titles = List.of("Could Not Read the My Apps File", "List Too Large",
                "No Ports in the List", "Unreadable Lines in the List");

        for (int i = 0; i < problems.size(); i++) {
            Problem problem = problems.get(i);
            mount(robot, problem);

            assertEquals(titles.get(i), label(robot, "#profileErrorModalTitle").getText());
            Label detail = label(robot, "#profileErrorText");
            assertEquals(i18n.t(ProfileErrorDialog.detailKey(problem)), detail.getText());
            assertTrue(detail.getStyleClass().contains("sync-consent-what"),
                    "the next step is muted lead text, not a second heading");
            assertTrue(UiFx.onFx(() -> host.lookupAll(".accent").isEmpty()),
                    "no accent action on an error card");

            assertEquals(List.of("profileErrorClose"), footerOrder(robot));
            Button close = button(robot, "#profileErrorClose");
            assertEquals("Close", close.getText());
            assertFalse(close.getStyleClass().contains("accent"));
            assertTrue(close.isDefaultButton(), "the single Close keeps the default role for Return");
            assertNull(host.lookup("#profileErrorOk"), "never a bare OK");

            robot.interact(close::fire);
            awaitClosed(robot);
        }
    }

    @Test
    void escapeCloseAndBackdropDismissWithoutSideEffects(FxRobot robot) throws Exception {
        mount(robot, Problem.UNREADABLE);
        fireEscape(robot);
        awaitClosed(robot);

        mount(robot, Problem.TOO_LARGE);
        robot.interact(() -> ((Button) host.lookup("#profileErrorClose")).fire());
        awaitClosed(robot);

        mount(robot, Problem.MALFORMED);
        Region backdrop = (Region) host.lookup("#profileErrorModalBackdrop");
        robot.interact(() -> backdrop.fireEvent(press()));
        awaitClosed(robot);

        assertFalse(host.showing());
    }

    @Test
    void compareFailureNamesTheSituationAndCarriesTheRootCause(FxRobot robot) {
        robot.interact(() -> ProfileErrorDialog.showCompareFailure(modals, i18n,
                "port index unreadable"));
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals("Could Not Compare With Installed Ports",
                label(robot, "#profileErrorModalTitle").getText());
        assertEquals("Nothing was installed. Try the import again; the error was "
                + "port index unreadable.", label(robot, "#profileErrorText").getText());
        assertEquals(List.of("profileErrorClose"), footerOrder(robot));
    }

    @Test
    void cardBuildsInTheActiveLocaleAndFitsTheNarrowWidth(FxRobot robot) {
        I18n russian = new I18n(Locale.forLanguageTag("ru"));
        robot.interact(() -> ProfileErrorDialog.show(modals, russian, Problem.MALFORMED));
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(russian.t("profile.error.title.malformed"),
                label(robot, "#profileErrorModalTitle").getText(),
                "the card is built at mount in the locale active then, never a cached string");
        double[] bounds = UiFx.onFx(() -> {
            Region card = (Region) host.lookup("#profileErrorModalCard");
            card.applyCss();
            card.layout();
            Label detail = (Label) host.lookup("#profileErrorText");
            return new double[]{card.getWidth(), detail.getWidth(), detail.getHeight()};
        });
        assertEquals(480, bounds[0], 1.0, "the card is 480 px");
        assertTrue(bounds[1] <= 432.5, "the lead stays inside the card padding");
        assertTrue(bounds[2] > 30, "the long Russian lead wraps instead of clipping");
    }

    @Test
    void rejectedMountShowsNothing(FxRobot robot) {
        mount(robot, Problem.EMPTY);
        mount(robot, Problem.EMPTY);

        assertTrue(host.showing(), "the first card stays mounted");
    }

    private void mount(FxRobot robot, Problem problem) {
        robot.interact(() -> ProfileErrorDialog.show(modals, i18n, problem));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void awaitClosed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !UiFx.onFx(host::showing));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void fireEscape(FxRobot robot) {
        Node target = host.lookup("#profileErrorClose");
        robot.interact(() -> target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.ESCAPE, false, false, false, false)));
    }

    private Label label(FxRobot robot, String selector) {
        return (Label) UiFx.onFx(() -> host.lookup(selector));
    }

    private Button button(FxRobot robot, String selector) {
        return (Button) UiFx.onFx(() -> host.lookup(selector));
    }

    private List<String> footerOrder(FxRobot robot) {
        return UiFx.onFx(() -> ((Region) host.lookup("#profileErrorModalFoot"))
                .getChildrenUnmodifiable().stream()
                .filter(node -> node instanceof Button)
                .map(Node::getId)
                .toList());
    }

    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, false, null);
    }

    private static final class UiFx {
        private UiFx() {
        }

        static <T> T onFx(java.util.concurrent.Callable<T> callable) {
            return WaitForAsyncUtils.waitForAsyncFx(5000, callable);
        }
    }
}
