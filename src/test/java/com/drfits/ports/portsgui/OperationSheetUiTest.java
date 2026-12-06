package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.MessageRef;
import com.drfits.ports.portsgui.core.PrivilegeOutcome;
import com.drfits.ports.portsgui.ui.operation.OperationRun;
import com.drfits.ports.portsgui.ui.operation.OperationSheet;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;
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
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One test per acceptance criterion of #112: the in-window operation sheet. Chrome-only
 * criteria drive the sheet through its public relay with synthetic runs; the cancellation,
 * auto-close and layout criteria use the real Ports controller and {@link FakePortsGateway}.
 */
@ExtendWith(ApplicationExtension.class)
class OperationSheetUiTest {

    private static final String PORT = "/opt/local/bin/port";
    private static final String SHEET = "#operationSheet";

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;
    private final AtomicInteger cancelCalls = new AtomicInteger();

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-sheet");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        gateway.releasePrivileged();
        gateway.releasePrivilegedCompletion();
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    // ---- AC-1 ------------------------------------------------------------------------------

    @Test
    void noWindowIsOpenedAndTheSheetMounts(FxRobot robot) throws Exception {
        gateway.gatePrivileged();
        int before = UiTestSupport.onFx(() -> Window.getWindows().size());
        startUpdateAll(robot);

        assertEquals(before, UiTestSupport.onFx(() -> Window.getWindows().size()),
                "no extra Stage is created");
        OperationSheet sheet = UiTestSupport.onFx(() -> sheet(robot));
        assertNotNull(sheet);
        assertTrue(sheet.isVisible(), "the sheet is shown inside the main scene");
        assertTrue(sheet.isManaged());
        assertEquals(stage.getScene(), UiTestSupport.onFx(sheet::getScene),
                "the sheet lives in the one main scene");
    }

    // ---- AC-3 ------------------------------------------------------------------------------

    @Test
    void sheetHasExactlyOneTitleNode(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        assertEquals(1, count(robot, "#operationTitle"), "one title node");
        assertEquals(1, count(robot, ".operation-title"), "one styled title");
    }

    // ---- AC-4 ------------------------------------------------------------------------------

    @Test
    void titleIsTheActionAndTheCardCarriesTheTarget(FxRobot robot) {
        openSynthetic(robot, "operation.action.upgrade", "operation.upgrade",
                List.of(List.of("upgrade", "zlib")), null);

        assertEquals("Upgrade Port", text(robot, "#operationTitle"));
        String command = text(robot, "#operationCommand");
        assertTrue(command.contains("upgrade zlib"), command);
        assertEquals(1, count(robot, "#operationTitle"));
    }

    // ---- AC-5 ------------------------------------------------------------------------------

    @Test
    void commandCardIsOneEllipsizedMonoLine(FxRobot robot) {
        openSynthetic(robot, "operation.action.clean", "operation.clean",
                List.of(List.of("-N", "reclaim"), List.of("-N", "uninstall", "leaves")), null);

        Label command = UiTestSupport.onFx(
                () -> robot.lookup("#operationCommand").queryAs(Label.class));
        assertTrue(command.getText().startsWith("$ /opt/local/bin/port -N reclaim && "),
                command.getText());
        assertFalse(command.isWrapText(), "the card never wraps");
        assertEquals(javafx.scene.control.OverrunStyle.ELLIPSIS, command.getTextOverrun());
        assertEquals("/opt/local/bin/port -N reclaim && /opt/local/bin/port -N uninstall leaves",
                UiTestSupport.onFx(() -> command.getTooltip().getText()),
                "the tooltip carries the full untruncated command");
    }

    // ---- AC-6 ------------------------------------------------------------------------------

    @Test
    void statusLineIsTheOnlyStateSentence(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        assertTrue(text(robot, "#operationStatus").contains("Running MacPorts operation"),
                text(robot, "#operationStatus"));
        assertEquals(0, count(robot, "#operationBanner"));

        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");
        assertFalse(visible(robot, "#operationStatus"), "success keeps the subtitle hidden");
        assertEquals(0, count(robot, "#operationBanner"));
        dismiss(robot);

        openSynthetic(robot, "operation.action.updateAll", null);
        complete(robot, PrivilegeOutcome.FAILED, 1, "Error: boom\nsecond line");
        assertEquals("Error: boom", text(robot, "#operationStatus"),
                "the failure detail's first line is the only result sentence");
        assertEquals(0, count(robot, "#operationBanner"));
    }

    // ---- AC-7 ------------------------------------------------------------------------------

    @Test
    void badgeWordingFollowsThePhase(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        assertEquals("Running", text(robot, "#operationBadge"));
        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");
        assertEquals("Completed", text(robot, "#operationBadge"));
        dismiss(robot);

        openSynthetic(robot, "operation.action.updateAll", null);
        complete(robot, PrivilegeOutcome.FAILED, 1, "Error: boom");
        assertEquals("Failed", text(robot, "#operationBadge"));
    }

    // ---- AC-8 ------------------------------------------------------------------------------

    @Test
    void progressIsIndeterminateThenFullOrEmpty(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        assertEquals(-1.0, progress(robot), 0.001, "running has no percentage");
        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");
        assertEquals(1.0, progress(robot), 0.001);
        assertEquals(textFill(robot, "#operationBadge"), barFill(robot),
                "the success bar uses the success token, not the accent fill");
        dismiss(robot);

        openSynthetic(robot, "operation.action.updateAll", null);
        complete(robot, PrivilegeOutcome.FAILED, 1, "boom");
        assertEquals(0.0, progress(robot), 0.001);
        assertEquals(textFill(robot, "#operationBadge"), barFill(robot),
                "the failure bar uses the danger token");
        dismiss(robot);

        openSynthetic(robot, "operation.action.updateAll", null);
        complete(robot, PrivilegeOutcome.CANCELED, 0, "");
        assertEquals(0.0, progress(robot), 0.001);
        assertEquals(textFill(robot, "#operationElapsed"), barFill(robot),
                "the canceled bar uses the neutral token");
    }

    // ---- AC-9 ------------------------------------------------------------------------------

    @Test
    void elapsedTicksThenFreezes(FxRobot robot) throws Exception {
        openSynthetic(robot, "operation.action.updateAll", null);
        assertEquals("0:00", text(robot, "#operationElapsed"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            String value = UiTestSupport.onFx(() -> text(robot, "#operationElapsed"));
            return value != null && value.matches("\\d+:\\d{2}") && !"0:00".equals(value);
        });

        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");
        assertTrue(text(robot, "#operationElapsed").matches("\\d+\\.\\ds"),
                text(robot, "#operationElapsed"));
    }

    // ---- AC-10 -----------------------------------------------------------------------------

    @Test
    void followIsACheckboxLabelledFollowOutput(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        CheckBox follow = UiTestSupport.onFx(
                () -> robot.lookup("#operationFollow").queryAs(CheckBox.class));
        assertTrue(follow.isSelected());
        assertEquals("Follow output", follow.getText());
        assertFalse(hasText(robot, "Pause follow"), "the accent Pause follow toggle is gone");
    }

    // ---- AC-11 -----------------------------------------------------------------------------

    @Test
    void logHeaderRowSitsAboveTheLog(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        Node caption = UiTestSupport.onFx(() -> robot.lookup("#operationLogCaption").query());
        Node follow = UiTestSupport.onFx(() -> robot.lookup("#operationFollow").query());
        Node copy = UiTestSupport.onFx(() -> robot.lookup("#operationCopy").query());
        Node clear = UiTestSupport.onFx(() -> robot.lookup("#operationClear").query());
        Node log = UiTestSupport.onFx(() -> robot.lookup("#operationLog").query());
        assertEquals(caption.getParent(), follow.getParent(), "one header row");
        assertEquals(caption.getParent(), copy.getParent());
        assertEquals(caption.getParent(), clear.getParent());
        double headerY = UiTestSupport.onFx(
                () -> caption.localToScene(caption.getBoundsInLocal()).getMinY());
        double logY = UiTestSupport.onFx(
                () -> log.localToScene(log.getBoundsInLocal()).getMinY());
        assertTrue(headerY < logY, "the header is above the log");
    }

    // ---- AC-12 -----------------------------------------------------------------------------

    @Test
    void logStays168PixelsInEveryState(FxRobot robot) throws Exception {
        openSynthetic(robot, "operation.action.updateAll", null);
        assertEquals(168, logHeight(robot), 1.0, "empty running log");
        double runningCard = cardHeight(robot);

        robot.interact(() -> {
            OperationSheet sheet = sheet(robot);
            for (int i = 0; i < 2_000; i++) {
                sheet.append("line-" + i);
            }
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> !UiTestSupport.onFx(this::emptyLog));
        assertEquals(168, logHeight(robot), 1.0, "2 000 lines never stretch the card");

        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");
        assertEquals(168, logHeight(robot), 1.0, "success log");
        double successCard = cardHeight(robot);
        assertTrue(successCard < runningCard,
                "the success card sizes to content: " + successCard + " < " + runningCard);
        assertTrue(successCard <= availableCardHeight(robot) + 0.5,
                "the card never exceeds the window's max height");
        dismiss(robot);

        openSynthetic(robot, "operation.action.updateAll", null);
        complete(robot, PrivilegeOutcome.FAILED, 1, "boom");
        assertEquals(168, logHeight(robot), 1.0, "failure log");
    }

    // ---- AC-13 -----------------------------------------------------------------------------

    @Test
    void sheetNeverShiftsTheMainLayout(FxRobot robot) throws Exception {
        awaitPorts(robot);
        TableView<?> table = UiTestSupport.onFx(
                () -> robot.lookup("#portsTable").queryAs(TableView.class));
        Bounds before = UiTestSupport.onFx(() -> bounds(table));
        double statusHeight = UiTestSupport.onFx(() -> statusBarHeight(robot));

        gateway.gatePrivileged();
        startUpdateAll(robot);
        assertEquals(before, UiTestSupport.onFx(() -> bounds(table)),
                "the overlay never moves the table");
        assertEquals(statusHeight, UiTestSupport.onFx(() -> statusBarHeight(robot)), 0.5);

        robot.interact(() -> {
            stage.setWidth(560);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        Bounds open = UiTestSupport.onFx(() -> bounds(table));
        double openStatus = UiTestSupport.onFx(() -> statusBarHeight(robot));
        dismiss(robot);
        robot.interact(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        assertEquals(open, UiTestSupport.onFx(() -> bounds(table)),
                "the overlay never inflates a 560 px window");
        assertEquals(openStatus, UiTestSupport.onFx(() -> statusBarHeight(robot)), 0.5);
    }

    // ---- AC-14 -----------------------------------------------------------------------------

    @Test
    void runningFooterOffersHideHintAndOptionalStop(FxRobot robot) throws Exception {
        gateway.gatePrivileged();
        startUpdateAll(robot);

        assertTrue(visible(robot, "#operationHide"), "Hide to Background leads");
        assertFalse(visible(robot, "#operationStop"), "a package run offers no Stop");
        assertFalse(visible(robot, "#operationPrimary"));
        assertTrue(visible(robot, "#operationHint"));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#operationHide").query().getStyleClass().contains("ghost")));

        // Real-run proof that the collapsed indicator names the action, never the target.
        robot.clickOn("#operationHide");
        String indicator = text(robot, "#operationIndicatorLabel");
        assertTrue(indicator.startsWith("Update Ports · running "), indicator);
        assertFalse(indicator.contains("Update all ports"), indicator);
    }

    // ---- AC-15 -----------------------------------------------------------------------------

    @Test
    void finishedFooterOffersOneAccentVerb(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");
        Button primary = UiTestSupport.onFx(
                () -> robot.lookup("#operationPrimary").queryAs(Button.class));
        assertTrue(primary.isVisible());
        assertEquals("Done", primary.getText());
        assertTrue(primary.getStyleClass().contains("accent"));
        assertFalse(visible(robot, "#operationStop"));
        assertFalse(visible(robot, "#operationHide"));
        dismiss(robot);

        for (PrivilegeOutcome outcome : List.of(PrivilegeOutcome.FAILED,
                PrivilegeOutcome.CANCELED)) {
            openSynthetic(robot, "operation.action.updateAll", null);
            complete(robot, outcome, outcome == PrivilegeOutcome.FAILED ? 1 : 0, "boom");
            Button close = UiTestSupport.onFx(
                    () -> robot.lookup("#operationPrimary").queryAs(Button.class));
            assertEquals("Close", close.getText(), outcome + " verb");
            assertTrue(close.getStyleClass().contains("accent"));
            assertFalse(visible(robot, "#operationStop"));
            assertFalse(visible(robot, "#operationHide"));
            dismiss(robot);
        }
    }

    // ---- footer geometry (#143) ------------------------------------------------------------

    @Test
    void doneVerbKeepsAFullLineBoxAndClearsTheCardViewport(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");

        Button done = UiTestSupport.onFx(
                () -> robot.lookup("#operationPrimary").queryAs(Button.class));
        assertEquals(28.0, UiTestSupport.onFx(done::getHeight), 0.5,
                "the finished verb keeps the prototype's 28 px box");
        Text label = UiTestSupport.onFx(() -> (Text) done.lookup(".text"));
        assertTrue(UiTestSupport.onFx(() -> label.getLayoutBounds().getHeight()) >= 14,
                "the Done label keeps its line box instead of being squeezed by the padding");

        javafx.scene.layout.HBox foot = UiTestSupport.onFx(
                () -> robot.lookup("#operationFoot").queryAs(javafx.scene.layout.HBox.class));
        assertEquals(16.0, UiTestSupport.onFx(() -> foot.getPadding().getTop()), 0.5,
                "16 px separation above the verbs");
        assertTrue(UiTestSupport.onFx(foot::getHeight) >= 44,
                "the footer is taller than the verb box, so both edges stay even");

        javafx.scene.control.ScrollPane card = UiTestSupport.onFx(
                () -> robot.lookup("#operationSheetCard").queryAs(javafx.scene.control.ScrollPane.class));
        Bounds verb = UiTestSupport.onFx(() -> done.localToScene(done.getLayoutBounds()));
        Bounds viewport = UiTestSupport.onFx(() -> card.localToScene(new javafx.geometry.BoundingBox(0,
                0, card.getViewportBounds().getWidth(), card.getViewportBounds().getHeight())));
        assertTrue(verb.getMaxY() <= viewport.getMaxY() - 8,
                "the verb is not cut by the card viewport");
        dismiss(robot);
    }

    // ---- AC-16 -----------------------------------------------------------------------------

    @Test
    void escapeCollapsesThenDismisses(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateCheck", cancelCalls::incrementAndGet);
        pressEscape(robot);
        assertFalse(visible(robot, SHEET), "running Escape hides to the background");
        assertTrue(visible(robot, "#operationIndicator"));
        assertEquals("RUNNING", phase(robot));

        showLog(robot);
        assertTrue(visible(robot, SHEET));
        robot.clickOn("#operationStop");
        assertTrue(visible(robot, "#operationStopConfirm"));
        pressEscape(robot);
        assertFalse(visible(robot, "#operationStopConfirm"), "Escape answers the question");
        assertTrue(visible(robot, "#operationFoot"), "the running footer is back");
        assertEquals("RUNNING", phase(robot));
        assertEquals(0, cancelCalls.get(), "answering the question cancels nothing");

        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");
        pressEscape(robot);
        assertEquals(0, count(robot, SHEET), "a finished sheet is dismissed");
        assertEquals("IDLE", phase(robot));
        assertFalse(visible(robot, "#operationIndicator"));

        // A visible result toast must not steal Escape from the finished sheet.
        openSynthetic(robot, "operation.action.updateCheck", cancelCalls::incrementAndGet);
        complete(robot, PrivilegeOutcome.FAILED, 1, "boom");
        robot.interact(() -> context.state().toasts().success("probe", "hello"));
        assertTrue(visible(robot, "#toast-probe"));
        pressEscape(robot);
        assertEquals(0, count(robot, SHEET), "Escape beats the result toast");
        assertEquals("IDLE", phase(robot));

        // While running, Escape collapses the sheet before any toast is dismissed.
        openSynthetic(robot, "operation.action.updateCheck", cancelCalls::incrementAndGet);
        robot.interact(() -> context.state().toasts().success("probe", "hello"));
        pressEscape(robot);
        assertFalse(visible(robot, SHEET), "the sheet wins while visible");
        assertTrue(visible(robot, "#operationIndicator"));
        assertEquals("RUNNING", phase(robot));
    }

    // ---- AC-17 -----------------------------------------------------------------------------

    @Test
    void backdropMatchesEscape(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateCheck", cancelCalls::incrementAndGet);
        pressBackdrop(robot);
        assertFalse(visible(robot, SHEET));
        assertTrue(visible(robot, "#operationIndicator"));

        showLog(robot);
        robot.clickOn("#operationStop");
        assertTrue(visible(robot, "#operationStopConfirm"));
        pressBackdrop(robot);
        assertFalse(visible(robot, "#operationStopConfirm"));
        assertTrue(visible(robot, "#operationFoot"));
        assertEquals("RUNNING", phase(robot));

        complete(robot, PrivilegeOutcome.FAILED, 1, "boom");
        pressBackdrop(robot);
        assertEquals(0, count(robot, SHEET));
        assertEquals("IDLE", phase(robot));
    }

    // ---- AC-18 -----------------------------------------------------------------------------

    @Test
    void stopAsksInlineWithoutCallingTheHook(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateCheck", cancelCalls::incrementAndGet);
        robot.clickOn("#operationStop");

        assertTrue(visible(robot, "#operationStopConfirm"));
        assertFalse(visible(robot, "#operationFoot"), "the footer would offer a second Stop");
        assertEquals(1, count(robot, SHEET), "no second overlay or modal appears");
        assertFalse(visible(robot, "#operationStop"), "no second Stop node");
        assertEquals(0, cancelCalls.get(), "asking never calls the cancel hook");
        Button keep = UiTestSupport.onFx(
                () -> robot.lookup("#operationKeepRunning").queryAs(Button.class));
        assertTrue(keep.isDefaultButton(), "Return keeps the run");
        assertTrue(keep.getStyleClass().contains("ghost"));
        assertFalse(UiTestSupport.onFx(
                () -> robot.lookup("#operationStopConfirmStop").queryAs(Button.class)
                        .isDefaultButton()), "the destructive Stop is never the default");
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#operationStop").query().getStyleClass().contains("ghost")));

        // BUG-112-01: the verbs keep their full localized width in ru at 1200 and 560 px.
        robot.interact(() -> context.i18n().setLocale(Locale.forLanguageTag("ru")));
        assertStopRowWidths(robot, 1200);
        assertStopRowWidths(robot, 560);
    }

    // ---- AC-19 -----------------------------------------------------------------------------

    @Test
    void keepRunningIsInert(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateCheck", cancelCalls::incrementAndGet);
        robot.interact(() -> {
            OperationSheet sheet = sheet(robot);
            sheet.append("keep-one");
            sheet.append("keep-two");
        });
        robot.clickOn("#operationFollow");
        assertFalse(UiTestSupport.onFx(
                () -> robot.lookup("#operationFollow").queryAs(CheckBox.class).isSelected()));

        robot.clickOn("#operationStop");
        robot.clickOn("#operationKeepRunning");

        assertFalse(visible(robot, "#operationStopConfirm"));
        assertTrue(visible(robot, "#operationFoot"));
        assertFalse(UiTestSupport.onFx(
                () -> robot.lookup("#operationStop").queryAs(Button.class).isDisabled()));
        assertEquals("Running", text(robot, "#operationBadge"));
        assertEquals(0, cancelCalls.get(), "Keep Running calls nothing");
        assertFalse(UiTestSupport.onFx(
                () -> robot.lookup("#operationFollow").queryAs(CheckBox.class).isSelected()),
                "the follow choice survives the question");
        assertTrue(UiTestSupport.onFx(() -> {
            ListView<?> log = robot.lookup("#operationLog").queryAs(ListView.class);
            return log.getItems().contains("keep-one") || !log.getItems().isEmpty();
        }), "the log survives the question");
    }

    // ---- AC-20 -----------------------------------------------------------------------------

    @Test
    void confirmStopCallsTheHookOnceAndEntersStopping(FxRobot robot) throws Exception {
        gateway.gatePrivilegedCompletion();
        gateway.holdCancelCompletion();
        startSync(robot);

        robot.clickOn("#operationStop");
        robot.clickOn("#operationStopConfirmStop");

        assertEquals(1, gateway.privilegedCancelCalls(), "the privileged hook runs exactly once");
        assertEquals("Stopping…", text(robot, "#operationStatus"));
        Button stop = UiTestSupport.onFx(
                () -> robot.lookup("#operationStop").queryAs(Button.class));
        assertTrue(stop.isDisabled());
        assertEquals("Stopping…", stop.getText());
        assertEquals(-1.0, progress(robot), 0.001, "the bar stays indeterminate");

        gateway.releasePrivilegedCompletion();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> "Canceled".equals(UiTestSupport.onFx(() -> text(robot, "#operationBadge"))));
        assertEquals("Close", text(robot, "#operationPrimary"));
    }

    // ---- AC-21 -----------------------------------------------------------------------------

    @Test
    void hideCollapsesToTheIndicatorAndShowRestoresTheLog(FxRobot robot) throws Exception {
        openSynthetic(robot, "operation.action.updateAll", null);
        robot.interact(() -> {
            OperationSheet sheet = sheet(robot);
            for (int i = 0; i < 180; i++) {
                sheet.append("line-" + i);
            }
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> UiTestSupport.onFx(
                () -> ((ListView<?>) stage.getScene().getRoot().lookup("#operationLog"))
                        .getItems().size() >= 100));
        robot.clickOn("#operationFollow");
        robot.interact(() -> {
            ListView<?> log = robot.lookup("#operationLog").queryAs(ListView.class);
            log.scrollTo(3);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        double scrollBefore = scrollValue(robot);
        assertTrue(scrollBefore > 0, "the log is scrolled away from the tail");

        robot.clickOn("#operationHide");

        assertFalse(visible(robot, SHEET), "the mounted sheet is invisible");
        assertFalse(UiTestSupport.onFx(() -> sheet(robot).isManaged()));
        assertTrue(visible(robot, "#operationIndicator"));
        assertTrue(text(robot, "#operationIndicatorLabel")
                .matches("Update Ports · running \\d+:\\d{2}"), text(robot, "#operationIndicatorLabel"));
        assertEquals("Show", text(robot, "#operationShowLogButton"));

        robot.interact(() -> sheet(robot).append("while-hidden"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> UiTestSupport.onFx(() -> {
            ListView<?> log = robot.lookup("#operationLog").queryAs(ListView.class);
            return log.getItems().contains("while-hidden")
                    && log.getItems().contains("line-100");
        }));

        showLog(robot);
        assertTrue(visible(robot, SHEET));
        robot.interact(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        assertEquals(scrollBefore, scrollValue(robot), 0.001,
                "Show restores the same scroll position");
        assertTrue(UiTestSupport.onFx(() -> {
            ListView<?> log = robot.lookup("#operationLog").queryAs(ListView.class);
            return log.getItems().contains("line-100");
        }), "the log survived the round trip");
        assertFalse(UiTestSupport.onFx(
                () -> robot.lookup("#operationFollow").queryAs(CheckBox.class).isSelected()),
                "the follow choice survived the round trip");
    }

    // ---- AC-22 -----------------------------------------------------------------------------

    @Test
    void collapsedSheetSwallowsNoKey(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        robot.clickOn("#operationHide");
        assertFalse(visible(robot, SHEET));

        pressEscape(robot);

        assertEquals("RUNNING", phase(robot), "a collapsed run ignores Escape");
        assertFalse(visible(robot, SHEET));
        assertTrue(visible(robot, "#operationIndicator"));

        KeyEvent direct = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                false, false, false, false);
        UiTestSupport.onFx(() -> {
            sheet(robot).fireEvent(direct);
            return null;
        });
        assertFalse(direct.isConsumed(), "the hidden sheet consumes no key");
        assertEquals("RUNNING", phase(robot));
        assertFalse(visible(robot, SHEET));
    }

    // ---- BUG-112-02 ------------------------------------------------------------------------

    @Test
    void collapsedIndicatorKeepsItsWidthInRussianAt560(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        robot.clickOn("#operationHide");
        robot.interact(() -> context.i18n().setLocale(Locale.forLanguageTag("ru")));
        robot.interact(() -> {
            stage.setWidth(560);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
        });
        assertTrue(visible(robot, "#operationIndicator"));
        assertEquals(1, count(robot, "#operationIndicator"), "still one indicator");
        UiTestSupport.onFx(() -> {
            for (String id : List.of("#operationIndicator", "#operationIndicatorLabel",
                    "#operationShowLogButton")) {
                Region node = (Region) stage.getScene().getRoot().lookup(id);
                assertTrue(node.getWidth() >= node.prefWidth(-1) - 0.5,
                        id + " " + node.getWidth() + " < " + node.prefWidth(-1));
            }
            assertEquals("Показать", ((Button) stage.getScene().getRoot()
                    .lookup("#operationShowLogButton")).getText());
            return null;
        });
    }
    // ---- AC-23 -----------------------------------------------------------------------------

    @Test
    void autoCloseWinsOverSuccessChrome(FxRobot robot) {
        context.settingsService().setAutoCloseProgress(true);
        openSynthetic(robot, "operation.action.updateAll", null);
        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");

        assertEquals(0, count(robot, SHEET), "a clean exit dismisses the sheet");
        assertEquals(0, count(robot, "#operationBadge"), "no success chrome is rendered");
        assertEquals("IDLE", phase(robot));
        assertFalse(visible(robot, "#operationIndicator"));
    }

    // ---- AC-24 -----------------------------------------------------------------------------

    @Test
    void completionWhileCollapsedReopensTheSheet(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", null);
        robot.clickOn("#operationHide");
        complete(robot, PrivilegeOutcome.SUCCEEDED, 0, "");
        assertTrue(visible(robot, SHEET), "success without auto-close reopens the sheet");
        assertEquals("Completed", text(robot, "#operationBadge"));
        dismiss(robot);

        openSynthetic(robot, "operation.action.updateAll", null);
        robot.clickOn("#operationHide");
        complete(robot, PrivilegeOutcome.FAILED, 1, "Error: boom");
        assertTrue(visible(robot, SHEET));
        assertEquals("Failed", text(robot, "#operationBadge"));
        dismiss(robot);

        openSynthetic(robot, "operation.action.updateAll", null);
        robot.clickOn("#operationHide");
        complete(robot, PrivilegeOutcome.CANCELED, 0, "");
        assertTrue(visible(robot, SHEET));
        assertEquals("Canceled", text(robot, "#operationBadge"));
        assertFalse(visible(robot, "#operationIndicator"));
    }

    // ---- AC-25 -----------------------------------------------------------------------------

    @Test
    void secondOpenIsIgnored(FxRobot robot) {
        AtomicInteger secondCancel = new AtomicInteger();
        openSynthetic(robot, "operation.action.updateCheck", cancelCalls::incrementAndGet);
        String titleBefore = text(robot, "#operationTitle");

        OperationRun second = new OperationRun(MessageRef.of("operation.action.updateAll"),
                MessageRef.of("operation.updateAll"), PORT, List.of(List.of("sync")),
                line -> { }, code -> { }, null, secondCancel::incrementAndGet);
        boolean accepted = UiTestSupport.onFx(() -> context.state().operations().open(second));

        assertFalse(accepted, "a second run is refused while one is open");
        assertEquals(titleBefore, text(robot, "#operationTitle"));
        robot.clickOn("#operationStop");
        robot.clickOn("#operationStopConfirmStop");
        assertEquals(1, cancelCalls.get(), "only the first run's hook is stored");
        assertEquals(0, secondCancel.get());
    }

    // ---- AC-26 -----------------------------------------------------------------------------

    @Test
    void closeStopsTheClockAndSurvivesALocaleSwitch(FxRobot robot) throws Exception {
        gateway.gatePrivileged();
        startUpdateAll(robot);
        OperationSheet sheet = UiTestSupport.onFx(() -> sheet(robot));

        robot.interact(sheet::close);

        assertEquals(0, count(robot, SHEET), "close unmounts the sheet");
        assertFalse(visible(robot, "#operationIndicator"));
        assertEquals("IDLE", phase(robot));
        assertDoesNotThrow(() ->
                robot.interact(() -> context.i18n().setLocale(Locale.GERMAN)),
                "a later locale switch throws nothing");
    }

    // ---- AC-27 -----------------------------------------------------------------------------
    @Test
    void localeSwitchRewritesTheChromeWithoutDuplicates(FxRobot robot) {
        openSynthetic(robot, "operation.action.updateAll", "operation.updateAll",
                List.of(List.of("sync")), cancelCalls::incrementAndGet);
        robot.interact(() -> sheet(robot).append("keep-me"));
        robot.clickOn("#operationHide");

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));

        assertTrue(visible(robot, "#operationIndicator"));
        assertTrue(text(robot, "#operationIndicatorLabel").contains("läuft"),
                text(robot, "#operationIndicatorLabel"));
        assertEquals("Anzeigen", text(robot, "#operationShowLogButton"));

        showLog(robot);
        assertEquals("Ports aktualisieren", text(robot, "#operationTitle"));
        assertEquals("MacPorts-Vorgang läuft…", text(robot, "#operationStatus"));
        assertEquals("Ausgabe folgen", text(robot, "#operationFollow"));
        assertEquals("In den Hintergrund", text(robot, "#operationHide"));
        assertEquals("Stoppen", text(robot, "#operationStop"));
        assertEquals(1, count(robot, "#operationTitle"), "no duplicate title node");
        assertTrue(UiTestSupport.onFx(() -> {
            ListView<?> log = robot.lookup("#operationLog").queryAs(ListView.class);
            return log.getItems().contains("keep-me");
        }), "the log survives the locale switch");
    }

    // ---- helpers ---------------------------------------------------------------------------

    private void openSynthetic(FxRobot robot, String actionKey, Runnable cancel) {
        openSynthetic(robot, actionKey, actionKey, List.of(List.of("sync")), cancel);
    }

    private void openSynthetic(FxRobot robot, String actionKey, String targetKey,
                               List<List<String>> commands, Runnable cancel) {
        OperationRun run = new OperationRun(MessageRef.of(actionKey), MessageRef.of(targetKey),
                PORT, commands, line -> { }, code -> { }, null, cancel);
        boolean accepted = UiTestSupport.onFx(() -> {
            boolean opened = context.state().operations().open(run);
            if (opened) {
                context.state().operation().start(run.action());
            }
            return opened;
        });
        assertTrue(accepted, "the sheet accepts the run");
    }

    private void complete(FxRobot robot, PrivilegeOutcome outcome, int code, String detail) {
        robot.interact(() -> {
            switch (outcome) {
                case SUCCEEDED -> context.state().operation().succeed();
                case FAILED -> context.state().operation().fail(code, detail);
                case CANCELED -> context.state().operation().cancel();
            }
            context.state().operations().complete(outcome, code, detail);
        });
    }

    private void dismiss(FxRobot robot) {
        robot.interact(() -> ((Button) robot.lookup("#operationPrimary").query()).fire());
    }

    private OperationSheet sheet(FxRobot robot) {
        return (OperationSheet) stage.getScene().getRoot().lookup(SHEET);
    }

    private String text(FxRobot robot, String selector) {
        return UiTestSupport.onFx(() -> {
            Node node = stage.getScene().getRoot().lookup(selector);
            if (node instanceof Labeled labeled) {
                return labeled.getText();
            }
            return node instanceof Button button ? button.getText() : null;
        });
    }

    private boolean visible(FxRobot robot, String selector) {
        return UiTestSupport.onFx(() -> {
            Node node = stage.getScene().getRoot().lookup(selector);
            return node != null && node.isVisible();
        });
    }

    private int count(FxRobot robot, String selector) {
        return UiTestSupport.onFx(() -> stage.getScene().getRoot().lookupAll(selector).size());
    }

    private String phase(FxRobot robot) {
        return UiTestSupport.onFx(() -> context.state().operation().phase().get().name());
    }

    private double progress(FxRobot robot) {
        return UiTestSupport.onFx(
                () -> robot.lookup("#operationProgress").queryAs(ProgressBar.class).getProgress());
    }

    private double logHeight(FxRobot robot) {
        return UiTestSupport.onFx(() -> {
            Node log = stage.getScene().getRoot().lookup("#operationLog");
            log.getScene().getRoot().applyCss();
            log.getScene().getRoot().layout();
            return ((javafx.scene.layout.Region) log).getHeight();
        });
    }

    private boolean emptyLog() {
        ListView<?> log = (ListView<?>) stage.getScene().getRoot().lookup("#operationLog");
        return log == null || log.getItems().isEmpty();
    }

    private Bounds bounds(Node node) {
        return node.localToScene(node.getBoundsInLocal());
    }

    private double statusBarHeight(FxRobot robot) {
        Node bar = stage.getScene().getRoot().lookup("#statusBar");
        return ((javafx.scene.layout.Region) bar).getHeight();
    }

    private boolean hasText(FxRobot robot, String text) {
        return UiTestSupport.onFx(() -> {
            for (Node node : stage.getScene().getRoot().lookupAll("*")) {
                if (node instanceof Labeled labeled && text.equals(labeled.getText())) {
                    return true;
                }
            }
            return false;
        });
    }

    private void showLog(FxRobot robot) {
        robot.interact(() -> ((Button) stage.getScene().getRoot()
                .lookup("#operationShowLogButton")).fire());
    }

    private double scrollValue(FxRobot robot) {
        ListView<?> log = (ListView<?>) stage.getScene().getRoot().lookup("#operationLog");
        for (Node node : log.lookupAll(".scroll-bar")) {
            if (node instanceof javafx.scene.control.ScrollBar bar
                    && bar.getOrientation() == javafx.geometry.Orientation.VERTICAL) {
                return bar.getValue();
            }
        }
        return -1;
    }

    private void assertStopRowWidths(FxRobot robot, double stageWidth) {
        robot.interact(() -> {
            stage.setWidth(stageWidth);
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            stage.getScene().getRoot().layout();
        });
        UiTestSupport.onFx(() -> {
            for (String id : List.of("#operationKeepRunning", "#operationStopConfirmStop",
                    "#operationStopConfirmTitle")) {
                Region node = (Region) stage.getScene().getRoot().lookup(id);
                assertTrue(node.getWidth() >= node.prefWidth(-1) - 0.5,
                        id + " " + node.getWidth() + " < " + node.prefWidth(-1));
            }
            Region card = (Region) stage.getScene().getRoot().lookup("#operationSheetCard");
            Node row = stage.getScene().getRoot().lookup("#operationStopConfirm");
            assertTrue(row.localToScene(row.getBoundsInLocal()).getMaxY()
                            <= card.localToScene(card.getBoundsInLocal()).getMaxY() + 0.5,
                    "the wrapped stop question stays inside the card at " + stageWidth + " px");
            assertEquals("Продолжить", ((Button) stage.getScene().getRoot()
                    .lookup("#operationKeepRunning")).getText());
            assertEquals("Остановить", ((Button) stage.getScene().getRoot()
                    .lookup("#operationStopConfirmStop")).getText());
            return null;
        });
    }

    private javafx.scene.paint.Paint textFill(FxRobot robot, String selector) {
        return UiTestSupport.onFx(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            return ((Label) stage.getScene().getRoot().lookup(selector)).getTextFill();
        });
    }

    private javafx.scene.paint.Paint barFill(FxRobot robot) {
        return UiTestSupport.onFx(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            Region bar = (Region) stage.getScene().getRoot().lookup("#operationProgress")
                    .lookup(".bar");
            return bar.getBackground().getFills().get(0).getFill();
        });
    }

    private double cardHeight(FxRobot robot) {        return UiTestSupport.onFx(() -> {
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            Node card = stage.getScene().getRoot().lookup("#operationSheetCard");
            return ((javafx.scene.layout.Region) card).getHeight();
        });
    }

    private double availableCardHeight(FxRobot robot) {
        return UiTestSupport.onFx(() -> ((javafx.scene.layout.Region) stage.getScene()
                .getRoot().lookup("#operationLayer")).getHeight() - 96);
    }

    private void pressEscape(FxRobot robot) {
        robot.interact(() -> {
            Scene scene = stage.getScene();
            Node sheet = scene.getRoot().lookup(SHEET);
            Node target = sheet != null && sheet.isVisible() ? sheet : scene.getFocusOwner();
            (target == null ? scene.getRoot() : target).fireEvent(
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                            false, false, false, false));
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void pressBackdrop(FxRobot robot) {
        Node backdrop = UiTestSupport.onFx(
                () -> stage.getScene().getRoot().lookup("#operationSheetBackdrop"));
        assertNotNull(backdrop, "the scrim is mounted");
        robot.interact(() -> backdrop.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false,
                false, null)));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void startUpdateAll(FxRobot robot) throws Exception {
        awaitPorts(robot);
        UiTestSupport.confirmUpdateAll(robot, false);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> visible(robot, SHEET));
    }

    private void startSync(FxRobot robot) throws Exception {
        awaitPorts(robot);
        robot.interact(() -> javafx.application.Platform.runLater(
                () -> context.actions().checkForUpdates()));
        UiTestSupport.confirmSyncConsent(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> visible(robot, SHEET));
    }

    private void awaitPorts(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && table.getItems().size() == 2
                    && !robot.lookup("#updateAllButton").queryAs(Button.class).isDisabled();
        });
    }
}
