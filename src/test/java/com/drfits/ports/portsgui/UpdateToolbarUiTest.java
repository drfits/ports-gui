package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.config.UpdateCheckMode;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import com.drfits.ports.portsgui.ui.operation.OperationState;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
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
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * #109: three independent toolbar actions and the Update All confirmation that absorbed the old
 * chevron's {@code Download Updates Only} path.
 */
@ExtendWith(ApplicationExtension.class)
class UpdateToolbarUiTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-update-toolbar");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void toolbarShowsNeutralActionsAndOneTrailingAccent(FxRobot robot) throws Exception {
        awaitActions(robot);

        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        Button clean = robot.lookup("#cleanButton").queryAs(Button.class);
        Button update = UiTestSupport.updateAllButton(robot);

        assertEquals("Check for Updates", check.getText());
        assertEquals("Reclaim Space…", clean.getText());
        assertEquals("Update All", update.getText());
        assertTrue(check.getStyleClass().contains("tb-icon"), "Check is a borderless icon");
        assertTrue(clean.getStyleClass().contains("tb-text"), "Reclaim is plain neutral text");
        assertTrue(update.getStyleClass().contains("accent"), "only Update All carries accent");
        assertNotNull(check.getGraphic(), "refresh icon");
        assertNotNull(clean.getGraphic(), "trash icon");
        assertNotNull(update.getGraphic(), "download icon");

        assertTrue(robot.lookup("#updateSplitButton").tryQuery().isEmpty(), "no split control");
        assertTrue(robot.lookup("#updateMenuButton").tryQuery().isEmpty(), "no chevron");
        assertTrue(robot.lookup(".context-menu").tryQuery().isEmpty(), "no update context menu");

        FlowPane toolbar = robot.lookup("#portsToolbar").queryAs(FlowPane.class);
        int checkIndex = toolbar.getChildren().indexOf(check);
        int cleanIndex = toolbar.getChildren().indexOf(clean);
        int updateIndex = toolbar.getChildren().indexOf(update);
        assertTrue(checkIndex >= 0 && cleanIndex == checkIndex + 1,
                "neutral actions are grouped: Check then Clean");
        assertTrue(updateIndex == cleanIndex + 1, "the accent action trails the neutral group");
        assertEquals(toolbar.getChildren().size() - 1, updateIndex,
                "the accent action stays the last item");

        assertEquals("Check for Updates (⇧⌘R)", check.getTooltip().getText());
        assertTrue(clean.getTooltip().getText().startsWith("Free disk space ("),
                clean.getTooltip().getText());
        assertTrue(clean.getTooltip().getText().contains("Inactive builds:"),
                "the breakdown stays in the tooltip");
        assertEquals("Update All (1)", update.getTooltip().getText());
    }

    @Test
    void zeroUpdatesKeepsTheAccentVisibleButDisabled(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.empty());

        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        Button update = UiTestSupport.updateAllButton(robot);
        assertFalse(check.isDisabled(), "Check for Updates never depends on the count");
        assertTrue(update.isDisabled(), "no enabled accent action without targets");
        assertEquals("Update All", update.getText());
        assertEquals("Update All", update.getTooltip().getText());
    }

    @Test
    void checkButtonRunsSyncConsent(FxRobot robot) throws Exception {
        awaitActions(robot);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);

        Node consent = openConsent(robot, check::fire);
        assertTrue(robot.lookup(".dialog-pane").tryQuery().isEmpty(), "no native dialog pane");
        assertEquals("Update the port index?", text(consent, "#syncConsentModalTitle"));
        assertEquals("sudo /opt/local/bin/port sync", text(consent, "#syncConsentCommand"));
        assertTrue(text(consent, "#syncConsentFactAccessValue").contains("/opt/local"));

        press(robot, "#syncConsentCancel");
        awaitConsentClosed(robot);
        synchronized (gateway.privilegedCommands) {
            assertTrue(gateway.privilegedCommands.isEmpty(), "Cancel must never run a command");
        }

        openConsent(robot, check::fire);
        press(robot, "#syncConsentRun");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.privilegedCommands.size() == 1);
        assertEquals(List.of(List.of("sync")), gateway.privilegedCommands.get(0));
    }

    @Test
    void selfupdateModeRunsPortSelfupdate(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.empty());
        context.settingsService().setUpdateCheckMode(UpdateCheckMode.SELFUPDATE);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);

        Node consent = openConsent(robot, check::fire);
        assertEquals("Update MacPorts?", text(consent, "#syncConsentModalTitle"));
        assertEquals("sudo /opt/local/bin/port selfupdate",
                text(consent, "#syncConsentCommand"));
        press(robot, "#syncConsentRun");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.privilegedCommands.size() == 1);
        assertEquals(List.of(List.of("selfupdate")), gateway.privilegedCommands.get(0));
    }

    @Test
    void successfulCheckRefreshesOutdatedAndTheIndexStamp(FxRobot robot) throws Exception {
        awaitActions(robot);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        AtomicInteger indexRefreshes = new AtomicInteger();
        context.actions().bindIndex(indexRefreshes::incrementAndGet);
        int installedBefore = gateway.installedCallCount();

        openConsent(robot, check::fire);
        press(robot, "#syncConsentRun");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.installedCallCount() > installedBefore);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> indexRefreshes.get() >= 1);
        assertEquals(1, gateway.privilegedCommands.size());
        assertEquals(1, context.state().outdatedTotal().get());
        assertTrue(context.settingsService().lastUpdateCheckRun(UpdateCheckMode.SYNC).isPresent(),
                "a successful check records its last run");
    }

    @Test
    void consentCardFactsShareOnePrefixAndStayUnscrolled(FxRobot robot) throws Exception {
        awaitActions(robot);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        Node consent = openConsent(robot, check::fire);

        assertEquals("sudo /opt/local/bin/port sync", text(consent, "#syncConsentCommand"));
        String access = text(consent, "#syncConsentFactAccessValue");
        assertTrue(access.contains("/opt/local"), access);
        assertEquals("Access", text(consent, "#syncConsentFactAccess"));
        assertEquals("Time", text(consent, "#syncConsentFactTime"));
        assertEquals("Last run", text(consent, "#syncConsentFactLastRun"));

        double[] sizes = new double[3];
        robot.interact(() -> {
            Parent root = consent.getScene().getRoot();
            root.applyCss();
            root.layout();
            sizes[0] = ((Region) consent.lookup("#syncConsentModalCard")).getWidth();
            sizes[1] = ((Label) consent.lookup("#syncConsentCommandLabel"))
                    .getFont().getSize();
            sizes[2] = ((Label) consent.lookup("#syncConsentFactAccess")).getFont().getSize();
        });
        assertEquals(480.0, sizes[0], 0.5, "laid-out card keeps the proposed 480 px width");
        assertEquals(11.0, sizes[1], 0.001, "command caption meets the 11 px floor");
        assertEquals(11.5, sizes[2], 0.001, "fact labels use the 11.5 px row");
        Node scrollBar = consent.lookup("#syncConsentModalBody .scroll-bar:vertical");
        assertTrue(scrollBar == null || !scrollBar.isVisible(), "no visible vertical scrollbar");

        press(robot, "#syncConsentCancel");
        awaitConsentClosed(robot);
    }

    @Test
    void russianLastRunFactWrapsInsteadOfTruncating(FxRobot robot) throws Exception {
        awaitActions(robot);
        Locale russian = Locale.forLanguageTag("ru");
        robot.interact(() -> context.i18n().setLocale(russian));
        WaitForAsyncUtils.waitForFxEvents();

        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        Node consent = openConsent(robot, check::fire);

        String expected = new Messages(russian).t("sync.consent.fact.lastRun");
        Label label = (Label) consent.lookup("#syncConsentFactLastRun");
        double[] metrics = new double[3];
        robot.interact(() -> {
            Parent root = consent.getScene().getRoot();
            root.applyCss();
            root.layout();
            assertEquals(expected, label.getText());
            assertTrue(label.isWrapText(), "the ru fact label wraps inside its column");
            metrics[0] = label.getWidth();
            metrics[1] = label.getFont().getSize();
            metrics[2] = label.prefHeight(label.getWidth());
        });

        assertTrue(metrics[0] <= 92.5, "the label stays inside the 92 px column: " + metrics[0]);
        assertTrue(metrics[2] > metrics[1] * 1.5,
                "the ru label needs more than one line at " + metrics[0] + " px: " + metrics[2]);
        assertTrue(label.getHeight() + 0.5 >= metrics[2],
                "laid-out label is tall enough for every wrapped line");

        press(robot, "#syncConsentCancel");
        awaitConsentClosed(robot);
    }

    @Test
    void usrLocalGatewayShowsTheProbedPrefixEverywhere(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.usrLocalPrefix());
        awaitActions(robot);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        Node consent = openConsent(robot, check::fire);

        String command = text(consent, "#syncConsentCommand");
        String access = text(consent, "#syncConsentFactAccessValue");
        assertEquals("sudo /usr/local/bin/port sync", command);
        assertTrue(access.contains("/usr/local"), access);
        assertFalse(command.contains("/opt/local"), command);
        assertFalse(access.contains("/opt/local"), access);

        press(robot, "#syncConsentCancel");
        awaitConsentClosed(robot);
    }

    @Test
    void successfulCheckNamesTheOutdatedPorts(FxRobot robot) throws Exception {
        awaitActions(robot);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        openConsent(robot, check::fire);
        press(robot, "#syncConsentRun");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> "1 updates available: zlib".equals(toastText(robot)));
        assertEquals("1 updates available: zlib", toastText(robot));
        assertFalse(toastText(robot).contains("Check for Updates finished"),
                "a named result replaces the generic completion line");
    }

    @Test
    void emptyCheckSaysAllPortsAreUpToDate(FxRobot robot) throws Exception {
        restart(robot, FakePortsGateway.empty());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null
                        && !context.state().loading().get());
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        openConsent(robot, check::fire);
        press(robot, "#syncConsentRun");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> "All ports are up to date".equals(toastText(robot)));
    }

    @Test
    void canceledCheckIsNeutralAndReenablesTheCheckButton(FxRobot robot) throws Exception {
        awaitActions(robot);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        Instant refreshedBefore = context.state().refreshedAt().get();
        gateway.privilegedExitsWith(-128);

        openConsent(robot, check::fire);
        press(robot, "#syncConsentRun");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().operation().phase().get() == OperationState.Phase.CANCELED);
        WaitForAsyncUtils.waitForFxEvents();

        assertEquals(1, context.state().outdatedTotal().get(), "counts never move on cancel");
        assertSame(refreshedBefore, context.state().refreshedAt().get(),
                "cancel must not refresh the list");
        assertFalse(check.isDisabled());
        assertEquals("Check for Updates", check.getText());
        assertFalse(robot.lookup("#operationIndicator").queryAs(HBox.class).isVisible(),
                "cancellation leaves no operation indicator");
        assertTrue(context.settingsService().lastUpdateCheckRun(UpdateCheckMode.SYNC).isEmpty(),
                "a cancelled authorization records nothing");
    }

    @Test
    void busyCheckShowsCheckingOnTheCheckButtonOnly(FxRobot robot) throws Exception {
        awaitActions(robot);
        Button check = robot.lookup("#checkUpdatesButton").queryAs(Button.class);
        gateway.gatePrivileged();

        openConsent(robot, check::fire);
        press(robot, "#syncConsentRun");

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> "Checking…".equals(check.getText()) && check.isDisabled());
        assertEquals("Update All", UiTestSupport.updateAllButton(robot).getText(),
                "the accent label never changes meaning during a check");

        gateway.releasePrivileged();
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> "Check for Updates".equals(check.getText()) && !check.isDisabled());
    }

    @Test
    void updateAllCancelRunsNothingAndUncheckedRunsTheHistoricalChain(FxRobot robot)
            throws Exception {
        awaitActions(robot);
        Button update = UiTestSupport.updateAllButton(robot);

        Node card = openUpdateAll(robot, update::fire);
        assertEquals("1 Port Outdated", text(card, "#updateAllModalTitle"));
        assertEquals("zlib", text(card, "#updateAllRow0Name"));
        CheckBox downloadOnly = (CheckBox) card.lookup("#updateAllDownloadOnly");
        assertEquals("Download only", downloadOnly.getText());
        assertFalse(downloadOnly.isSelected());

        press(robot, "#updateAllCancel");
        awaitUpdateAllClosed(robot);
        synchronized (gateway.privilegedCommands) {
            assertTrue(gateway.privilegedCommands.isEmpty(), "Cancel runs nothing");
        }

        openUpdateAll(robot, update::fire);
        press(robot, "#updateAllConfirm");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.privilegedCommands.size() == 1);
        assertEquals(List.of(List.of("selfupdate"), List.of("upgrade", "outdated")),
                gateway.privilegedCommands.get(0),
                "unchecked keeps the historical selfupdate + upgrade chain");
    }

    @Test
    void downloadOnlyCheckboxRunsFetchAndMarksThePortsReady(FxRobot robot) throws Exception {
        awaitActions(robot);
        Button update = UiTestSupport.updateAllButton(robot);
        gateway.privilegedOutput("--->  Fetching archive for zlib");

        Node card = openUpdateAll(robot, update::fire);
        CheckBox downloadOnly = (CheckBox) card.lookup("#updateAllDownloadOnly");
        robot.interact(() -> downloadOnly.setSelected(true));
        assertEquals("Download Updates", ((Button) card.lookup("#updateAllConfirm")).getText(),
                "the accent label follows the checkbox");
        assertEquals("Fetch archives and source files to the local cache. Nothing is installed.",
                text(card, "#updateAllHelp"));

        press(robot, "#updateAllConfirm");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.privilegedCommands.size() == 1);
        assertEquals(List.of(List.of("fetch", "outdated")), gateway.privilegedCommands.get(0));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().prefetchedKeys().contains("zlib@1.3.1_0"));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> !context.state().prefetching().get());
        assertEquals(1, gateway.privilegedCommands.size(),
                "the download-only path never adds an upgrade chain");
    }

    @Test
    void escapeCancelAndBackdropDismissTheUpdateAllCardWithoutRunningAnything(FxRobot robot)
            throws Exception {
        awaitActions(robot);
        Button update = UiTestSupport.updateAllButton(robot);

        Node escape = openUpdateAll(robot, update::fire);
        fireKey(robot, escape, KeyCode.ESCAPE);
        awaitUpdateAllClosed(robot);

        Node close = openUpdateAll(robot, update::fire);
        assertNull(close.lookup("#updateAllModalClose"), "no corner close control remains");
        robot.interact(() -> ((Button) close.lookup("#updateAllCancel")).fire());
        awaitUpdateAllClosed(robot);

        Node backdrop = openUpdateAll(robot, update::fire);
        Region layer = (Region) backdrop.lookup("#updateAllModalBackdrop");
        robot.interact(() -> layer.fireEvent(press()));
        awaitUpdateAllClosed(robot);

        synchronized (gateway.privilegedCommands) {
            assertTrue(gateway.privilegedCommands.isEmpty(),
                    "Escape, cancel and backdrop never run a command");
        }
    }

    @Test
    void updateAllGuardIsRecheckedAfterTheCardOpens(FxRobot robot) throws Exception {
        awaitActions(robot);
        Button update = UiTestSupport.updateAllButton(robot);
        openUpdateAll(robot, update::fire);
        robot.interact(() -> context.state().loading().set(true));

        press(robot, "#updateAllConfirm");
        WaitForAsyncUtils.waitForFxEvents();

        synchronized (gateway.privilegedCommands) {
            assertTrue(gateway.privilegedCommands.isEmpty(),
                    "a run that became busy while the card was open does not start");
        }
        robot.interact(() -> context.state().loading().set(false));
    }

    @Test
    void rejectedMountRunsNothing(FxRobot robot) throws Exception {
        awaitActions(robot);
        ModalShell blocker = UiTestSupport.onFx(
                () -> new ModalShell("updateBlocker", "Blocker"));
        robot.interact(() -> assertTrue(context.state().modals().show(blocker)));

        robot.interact(UiTestSupport.updateAllButton(robot)::fire);
        WaitForAsyncUtils.waitForFxEvents();

        assertNull(updateAllCard(robot), "a second modal is never mounted");
        synchronized (gateway.privilegedCommands) {
            assertTrue(gateway.privilegedCommands.isEmpty(), "a rejected mount runs nothing");
        }
        robot.interact(blocker::dismiss);
    }

    private Node openConsent(FxRobot robot, Runnable trigger) throws Exception {
        Platform.runLater(trigger);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> UiTestSupport.onFx(() -> UiTestSupport.syncConsent(robot) != null
                        && UiTestSupport.syncConsent(robot).lookup("#syncConsentCommand") != null));
        return UiTestSupport.syncConsent(robot);
    }

    private void awaitConsentClosed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> UiTestSupport.syncConsent(robot) == null);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private Node openUpdateAll(FxRobot robot, Runnable trigger) throws Exception {
        Platform.runLater(trigger);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> UiTestSupport.onFx(() -> updateAllCard(robot) != null
                        && updateAllCard(robot).lookup("#updateAllConfirm") != null
                        && updateAllCard(robot).lookup("#updateAllList") != null
                        && updateAllCard(robot).lookup("#updateAllDownloadOnly") != null));
        return updateAllCard(robot);
    }

    private void awaitUpdateAllClosed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> updateAllCard(robot) == null);
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static Node updateAllCard(FxRobot robot) {
        return robot.lookup("#updateAllModal").tryQuery().orElse(null);
    }

    private static String text(Node modal, String selector) {
        return ((Label) modal.lookup(selector)).getText();
    }

    private static String toastText(FxRobot robot) {
        return robot.lookup("#toast-operation-result").tryQuery()
                .map(Node::getAccessibleText)
                .orElse(null);
    }

    private static void press(FxRobot robot, String id) {
        Node modal = robot.lookup("#updateAllModal").tryQuery()
                .orElseGet(() -> UiTestSupport.syncConsent(robot));
        Button button = (Button) modal.lookup(id);
        Platform.runLater(button::fire);
    }

    private void fireKey(FxRobot robot, Node target, KeyCode code) {
        robot.interact(() -> target.fireEvent(
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false)));
    }

    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 10, 10, 10, 10, MouseButton.PRIMARY, 1,
                false, false, false, false, true, false, false, true, false, true, null);
    }

    private void awaitActions(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> {
            TableView<?> table = robot.lookup("#portsTable").tryQuery()
                    .map(node -> (TableView<?>) node)
                    .orElse(null);
            return table != null && context.state().refreshedAt().get() != null
                    && !UiTestSupport.updateAllButton(robot).isDisabled();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void restart(FxRobot robot, FakePortsGateway next) {
        robot.interact(() -> {
            context.close();
            gateway = next;
            context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, next);
        });
    }
}
