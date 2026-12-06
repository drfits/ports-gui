package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.EnvironmentSnapshotPort;
import com.drfits.ports.portsgui.config.GuardRun;
import com.drfits.ports.portsgui.core.EnvironmentProbe;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.PortIndexStamp;
import com.drfits.ports.portsgui.core.ShellPathAnalyzer;
import com.drfits.ports.portsgui.ui.AppState;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kordamp.ikonli.javafx.FontIcon;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Guard route (#126): summary, flat sections, three-column conflicts and the collapsed log. */
@ExtendWith(ApplicationExtension.class)
class GuardUiTest {

    private static final long TIMEOUT = 10;

    private Path home;
    private Stage stage;
    private AppContext context;
    private FakePortsGateway gateway;
    private FakeEnvironmentSnapshots environment;

    @Start
    void start(Stage stage) throws Exception {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-guard");
        gateway = FakePortsGateway.standard();
        environment = new FakeEnvironmentSnapshots(
                snapshot(Instant.now().minus(Duration.ofDays(2))));
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway, environment);
        UiTestSupport.awaitNode(stage, "#guardButton");
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void guardRouteShowsTheFourFlatSectionsWithoutCardChrome(FxRobot robot) throws Exception {
        openGuard(robot);

        assertEquals("Guard", stage.getTitle());
        assertTrue(robot.lookup("#titleLabel").tryQuery().isEmpty());
        assertTrue(robot.lookup("#subtitleLabel").tryQuery().isEmpty());
        assertTrue(robot.lookup("#statusStrip").tryQuery().isEmpty());
        assertEquals(4, robot.lookup(".guard-section").queryAll().size());
        assertEquals(List.of("#environmentSection", "#compatibilitySection",
                        "#homebrewSection", "#healthSection"),
                robot.lookup(".guard-section").queryAll().stream()
                        .map(node -> "#" + node.getId())
                        .toList());
        assertTrue(robot.lookup(".settings-card").queryAll().isEmpty());
        assertTrue(robot.lookup("#guardScreen").queryAs(ScrollPane.class).isVisible());
    }

    @Test
    void toolbarRefreshIsMountedOnGuardAndAbsentElsewhere(FxRobot robot) throws Exception {
        openGuard(robot);
        HBox slot = robot.lookup("#toolbarSlot").queryAs(HBox.class);
        Button refresh = (Button) slot.lookup("#guardRefreshButton");
        assertNotNull(refresh);
        assertTrue(refresh.getStyleClass().contains("tb-icon"));
        assertEquals(28.0, refresh.getPrefWidth(), 0.5);
        assertEquals(28.0, refresh.getPrefHeight(), 0.5);
        assertEquals("", refresh.getText());
        assertNotNull(refresh.getTooltip());
        assertEquals("Refresh checks", refresh.getTooltip().getText());
        assertEquals("Refresh checks", refresh.getAccessibleText());
        FontIcon glyph = (FontIcon) refresh.getGraphic();
        assertEquals(15, glyph.getIconSize(), "AC2 refresh glyph is 15 px");
        assertEquals(15.0, glyph.getBoundsInLocal().getWidth(), 0.5);

        robot.interact(robot.lookup("#portsButton").queryAs(Button.class)::fire);
        UiTestSupport.awaitNode(stage, "#portsTable");
        assertTrue(robot.lookup("#guardRefreshButton").tryQuery().isEmpty());
    }

    @Test
    void refreshRerunsOnlyEnvironmentAndHomebrewAndDisablesItself(FxRobot robot) throws Exception {
        openGuard(robot);
        awaitFirstProbe();
        int calls = gateway.homebrewCallCount();
        int diagnoses = gateway.diagnosticRuns();
        assertEquals("No problems found", text("#guardSummaryText"));

        gateway.gateHomebrew();
        gateway.setHomebrewConflicts(Set.of("git"));
        Button refresh = robot.lookup("#guardRefreshButton").queryAs(Button.class);
        robot.interact(refresh::fire);
        UiTestSupport.awaitFx(refresh::isDisabled);
        assertEquals("No problems found", text("#guardSummaryText"));
        assertEquals(0, context.state().guardWarningCount().get());

        gateway.releaseHomebrew();
        UiTestSupport.awaitFx(() -> !refresh.isDisabled());
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> context.state().guardWarningCount().get() == 1);
        assertTrue(gateway.homebrewCallCount() > calls);
        assertEquals(diagnoses, gateway.diagnosticRuns());
        assertEquals("1 check needs attention", text("#guardSummaryText"));
    }

    @Test
    void summaryAndBadgeShareTheFailingCheckCount(FxRobot robot) throws Exception {
        environment.set(snapshot(Instant.now().minus(Duration.ofDays(4))));
        gateway.setHomebrewConflicts(new LinkedHashSet<>(List.of("git", "python3")));
        robot.interact(() -> context.state().markMigrationRequired("platform mismatch", false));
        context.settingsService().setLastGuardRun(
                new GuardRun(Instant.now(), false, 2, List.of("git")));
        openGuard(robot);

        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> context.state().guardWarningCount().get() == 3);
        assertEquals("3 checks need attention", text("#guardSummaryText"));
        Label badge = robot.lookup("#guardButtonCount").queryAs(Label.class);
        assertTrue(badge.isVisible());
        assertEquals("3", badge.getText());

        gateway.setHomebrewConflicts(Set.of());
        environment.set(snapshot(Instant.now()));
        context.settingsService().setLastGuardRun(new GuardRun(Instant.now(), true, 0, List.of()));
        robot.interact(context.state()::clearMigration);
        Button refresh = robot.lookup("#guardRefreshButton").queryAs(Button.class);
        robot.interact(refresh::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> context.state().guardWarningCount().get() == 0);
        assertEquals("No problems found", text("#guardSummaryText"));
        assertFalse(badge.isVisible());

        context.settingsService().setLastGuardRun(
                new GuardRun(Instant.now(), false, 1, List.of("zlib")));
        robot.interact(refresh::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> context.state().guardWarningCount().get() == 1);
        assertEquals("1 check needs attention", text("#guardSummaryText"));
        assertTrue(badge.isVisible());
        assertEquals("1", badge.getText());
    }

    @Test
    void environmentShowsSixFactsThreeColumnsAndHonestUnknownOnFailure(FxRobot robot) throws Exception {
        robot.interact(() -> resize(stage, 1200, 820));
        openGuard(robot);
        awaitFirstProbe();

        assertEquals(3, UiTestSupport.onFx(() -> facts(robot).getColumnConstraints().size()));
        assertEquals("macOS 15.2 · arm64", text("#environmentMacOsValue"));
        assertEquals("2.12.7 · /opt/local", text("#environmentMacPortsValue"));
        assertEquals("16.2 · /Library/Developer/CommandLineTools", text("#environmentXcodeValue"));
        assertTrue(text("#environmentPortIndexValue").endsWith("rsync tarball"));
        assertEquals("not detected", text("#environmentTclValue"));
        assertEquals("/bin/zsh · zsh", text("#environmentShellValue"));
        assertTrue(robot.lookup("#environmentMacOsLabel").queryAs(Label.class)
                .getStyleClass().contains("guard-fact-label"));

        environment.fail(true);
        robot.interact(robot.lookup("#guardRefreshButton").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "unknown".equals(text("#environmentMacOsValue")));
        assertEquals("unknown", text("#environmentMacPortsValue"));
        assertEquals("unknown", text("#environmentShellValue"));
        assertFalse(robot.lookup("#environmentPending").queryAs(Label.class).isVisible());
    }

    @Test
    void compatibilityCarriesSymbolTextExplanationAndThreeFacts(FxRobot robot) throws Exception {
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "In sync".equals(text("#compatibilityState")));
        assertTrue(text("#compatibilityExplanation").contains("supports macOS"));
        assertEquals("macOS " + System.getProperty("os.version"),
                text("#compatibilityHostOsValue"));
        assertEquals("/opt/local", text("#compatibilityBasePrefixValue"));
        assertTrue(robot.lookup("#migrationRowValue").tryQuery().isEmpty());
        assertTrue(robot.lookup("#migrationRecheckButton").tryQuery().isEmpty());
        assertEquals(3, UiTestSupport.onFx(() ->
                robot.lookup("#compatibilityFacts").queryAs(GridPane.class)
                        .getChildren().size()));

        robot.interact(() -> context.state().markMigrationRequired("platform mismatch", false));
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "Migration required".equals(text("#compatibilityState")));
        assertTrue(text("#compatibilityExplanation").contains("does not match"));

        robot.interact(() -> context.state().macPortsStatus().set(new MacPortsStatus.NotFound()));
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "Unknown".equals(text("#compatibilityState")));
        assertTrue(text("#compatibilityExplanation").contains("unavailable"));
    }

    @Test
    void homebrewConflictTableRendersAllBoundedRowsInThreeColumns(FxRobot robot) throws Exception {
        Set<String> binaries = new LinkedHashSet<>();
        for (int index = 0; index < 30; index++) {
            binaries.add("tool" + index);
        }
        gateway.setHomebrewConflicts(binaries);
        gateway.setShellPath(ShellPathTraceFixture.zsh(home));
        openGuard(robot);

        TableView<?> table = robot.lookup("#homebrewTable").queryAs(TableView.class);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> table.isVisible() && table.getItems().size() == 30);
        assertEquals(3, UiTestSupport.onFx(table::getColumns).size());
        assertTrue(robot.lookup("#homebrewStatusColumn").tryQuery().isEmpty());
        assertEquals("30 binaries shadowed", text("#homebrewState"));
        assertTrue(robot.lookup("#homebrewShowAll").tryQuery().isEmpty());
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#homebrewTrace").queryAs(VBox.class).isVisible()));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#homebrewNote").queryAs(Label.class).isVisible()));
        assertTrue(table.getPrefHeight() >= 30 * 29);
        assertEquals("Why this happens · zsh PATH order",
                robot.lookup("#homebrewTraceToggle").queryAs(Button.class).getText());
        UiTestSupport.awaitNode(stage, ".homebrew-path");
        Label path = robot.lookup(".homebrew-path").queryAs(Label.class);
        assertEquals(OverrunStyle.CENTER_ELLIPSIS, path.getTextOverrun());
        assertNotNull(path.getTooltip());
        assertTrue(path.getTooltip().getText().startsWith("/opt/"));
    }

    @Test
    void calmHomebrewStatesAreQuietRowsWithoutTableChrome(FxRobot robot) throws Exception {
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "No duplicate binaries".equals(text("#homebrewState")));
        assertEquals("No executable name is duplicated", text("#homebrewCalmTitle"));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#homebrewTable").queryAs(TableView.class).isVisible()));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#homebrewTrace").queryAs(VBox.class).isVisible()));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#homebrewNote").queryAs(Label.class).isVisible()));

        gateway.setHomebrewPresent(false);
        robot.interact(robot.lookup("#guardRefreshButton").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "No Homebrew".equals(text("#homebrewState")));
        assertEquals("No Homebrew installation detected", text("#homebrewCalmTitle"));

        gateway.setHomebrewPresent(true);
        gateway.failHomebrew(true);
        robot.interact(robot.lookup("#guardRefreshButton").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "Unknown".equals(text("#homebrewState")));
        assertEquals("Homebrew could not be checked", text("#homebrewCalmTitle"));
    }

    @Test
    void healthNeverHealthyAndBrokenStatesDriveActionsAndSafety(FxRobot robot) throws Exception {
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "Not run yet".equals(text("#healthState")));
        assertTrue(text("#healthResultLine").contains("No diagnose run recorded yet."));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#healthRepairButton").queryAs(Button.class).isVisible()));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#healthSafety").queryAs(Label.class).isVisible()));

        robot.interact(robot.lookup("#healthCopyButton").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> !robot.lookup("#toast-copy-health").queryAll().isEmpty());
        assertEquals("No diagnostic output to copy yet.",
                UiTestSupport.onFx(() -> robot.lookup("#toast-copy-health")
                        .query().getAccessibleText()));

        context.settingsService().setLastGuardRun(new GuardRun(Instant.now(), true, 0, List.of()));
        robot.interact(robot.lookup("#guardRefreshButton").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> text("#healthState").startsWith("Healthy ·"));
        assertTrue(text("#healthResultLine").contains("no broken links"));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#healthRepairButton").queryAs(Button.class).isVisible()));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#healthSafety").queryAs(Label.class).isVisible()));

        context.settingsService().setLastGuardRun(
                new GuardRun(Instant.now(), false, 2, List.of("git", "zlib")));
        robot.interact(robot.lookup("#guardRefreshButton").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "2 broken links".equals(text("#healthState")));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthRepairButton").queryAs(Button.class).isVisible()));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthSafety").queryAs(Label.class).isVisible()));
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS, () -> UiTestSupport.onFx(() ->
                robot.lookup("#healthAffected").queryAs(TextFlow.class).isVisible()));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthAffected").query().lookupAll(".guard-mono").size()) == 2);
    }

    @Test
    void runningStateDisablesActionsKeepsThePreviousResultAndStreamsOpen(FxRobot robot) throws Exception {
        context.settingsService().setLastGuardRun(
                new GuardRun(Instant.now(), false, 2, List.of("git")));
        gateway.gateDiagnostic();
        gateway.gateDiagnosticCompletion();
        gateway.diagnosticOutput("Checking for Xcode Command Line Tools... [SUCCESS]");
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "2 broken links".equals(text("#healthState")));

        Button diagnose = robot.lookup("#healthDiagnoseButton").queryAs(Button.class);
        Button repair = robot.lookup("#healthRepairButton").queryAs(Button.class);
        Button copy = robot.lookup("#healthCopyButton").queryAs(Button.class);
        robot.interact(diagnose::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "Running…".equals(text("#healthState")));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthRunning").queryAs(HBox.class).isVisible()));
        assertEquals("Running port diagnose…", text("#healthRunningLabel"));
        assertTrue(diagnose.isDisabled());
        assertTrue(repair.isDisabled());
        assertTrue(copy.isDisabled());
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthOutput").queryAs(VBox.class).isVisible()));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthOutputBody").queryAs(VBox.class).isVisible()));
        assertEquals("collecting…", text("#healthOutputLines"));
        assertFalse(text("#healthResultLine").startsWith("Last good run ·"));
        assertTrue(text("#healthResultLine").contains("2 broken links"));
        assertTrue(UiTestSupport.onFx(repair::isVisible));
        assertFalse(robot.lookup("#guardRefreshButton").queryAs(Button.class).isDisabled());

        gateway.releaseDiagnostic();
        gateway.releaseDiagnosticCompletion();
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> text("#healthState").startsWith("Healthy ·"));
        assertFalse(diagnose.isDisabled());
    }

    @Test
    void failedRunKeepsTheStoredVerdictAndNeverShowsTheRawError(FxRobot robot) throws Exception {
        Instant sixHoursAgo = Instant.now().minus(Duration.ofHours(6));
        context.settingsService().setLastGuardRun(
                new GuardRun(sixHoursAgo, false, 2, List.of("git", "zlib")));
        gateway.diagnosticOutput("Warning: broken link: /opt/local/bin/git");
        gateway.diagnosticCancelled(true);
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "2 broken links".equals(text("#healthState")));

        robot.interact(robot.lookup("#healthDiagnoseButton").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "Did not finish".equals(text("#healthState")));
        assertTrue(text("#healthFailedLead").contains("6 h ago"));
        assertEquals("Last good run · 6 h ago · 2 broken links", text("#healthResultLine"));
        assertTrue(text("#healthFailedNote").contains("operation log"));
        assertFalse(text("#healthFailedLead").contains("cancel"));
        assertFalse(text("#healthFailedNote").contains("cancel"));
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthAffected").queryAs(TextFlow.class).isVisible()));
        assertEquals("Output · last attempt", text("#healthOutputTitle"));
        assertEquals("1 lines", text("#healthOutputLines"));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#healthOutputBody").queryAs(VBox.class).isVisible()));
    }

    @Test
    void outputIsCollapsedByDefaultAndBoundedAtOneThousandLines(FxRobot robot) throws Exception {
        String[] lines = new String[1105];
        for (int index = 0; index < lines.length; index++) {
            lines[index] = "Checking for line " + index + "... [SUCCESS]";
        }
        gateway.diagnosticOutput(lines);
        openGuard(robot);
        robot.interact(robot.lookup("#healthDiagnoseButton").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> text("#healthState").startsWith("Healthy ·"));

        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthOutput").queryAs(VBox.class).isVisible()));
        assertFalse(UiTestSupport.onFx(() ->
                robot.lookup("#healthOutputBody").queryAs(VBox.class).isVisible()));
        assertEquals("1000 lines", text("#healthOutputLines"));

        robot.interact(robot.lookup("#healthOutputToggle").queryAs(Button.class)::fire);
        assertTrue(UiTestSupport.onFx(() ->
                robot.lookup("#healthOutputBody").queryAs(VBox.class).isVisible()));
        TextArea area = robot.lookup("#healthOutputText").queryAs(TextArea.class);
        String[] shown = area.getText().split("\n", -1);
        assertEquals(1000, shown.length);
        assertEquals("Checking for line 105... [SUCCESS]", shown[0]);
        assertEquals("Checking for line 1104... [SUCCESS]", shown[999]);
        assertEquals(230.0, area.getMaxHeight(), 0.5);
        assertFalse(area.isWrapText());
        assertEquals("Output", UiTestSupport.onFx(area::getAccessibleText),
                "the read-only pane carries the localized section name (#131)");
    }

    @Test
    void copyReportAndRepairConfirmationKeepTheirShippedFlows(FxRobot robot) throws Exception {
        context.settingsService().setLastGuardRun(
                new GuardRun(Instant.now(), false, 2, List.of("git", "zlib")));
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "2 broken links".equals(text("#healthState")));

        robot.interact(robot.lookup("#healthCopyButton").queryAs(Button.class)::fire);
        String copied = UiTestSupport.onFx(
                () -> javafx.scene.input.Clipboard.getSystemClipboard().getString());
        assertTrue(copied.contains("2 broken links"), copied);
        assertTrue(copied.contains("git"), copied);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> !robot.lookup("#toast-copy-health").queryAll().isEmpty());

        robot.interact(robot.lookup("#healthRepairButton").queryAs(Button.class)::fire);
        UiTestSupport.awaitNode(stage, "#guardRepairModal");
        robot.interact(robot.lookup("#guardRepairCancel").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> robot.lookup("#guardRepairModal").tryQuery().isEmpty());
        assertTrue(gateway.privilegedCommands.isEmpty());
        assertTrue(gateway.unprivilegedCommands.isEmpty());
        assertEquals(0, gateway.diagnosticRuns());
    }

    @Test
    void repairFailureDetailIsCapturedOnce(FxRobot robot) throws Exception {
        gateway.installPrefixWritable(false);
        gateway.privilegedExitsWith(1);
        gateway.privilegedOutput("Error: rev-upgrade failed");
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> !robot.lookup("#healthRepairButton").queryAs(Button.class).isDisabled());

        robot.interact(robot.lookup("#healthRepairButton").queryAs(Button.class)::fire);
        UiTestSupport.awaitNode(stage, "#guardRepairModal");
        robot.interact(robot.lookup("#guardRepairConfirm").queryAs(Button.class)::fire);

        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> context.state().operation().phase().get()
                        == com.drfits.ports.portsgui.ui.operation.OperationState.Phase.FAILED);
        String detail = context.state().operation().detail().get();
        assertEquals(1, occurrences(detail, "Error: rev-upgrade failed"),
                "the repair tail captures each streamed line once: " + detail);
    }

    @Test
    void repairWritablePrefixRunsUnprivileged(FxRobot robot) throws Exception {
        gateway.installPrefixWritable(true);
        context.settingsService().setLastGuardRun(
                new GuardRun(Instant.now(), false, 1, List.of("git")));
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "1 broken link".equals(text("#healthState")));

        robot.interact(robot.lookup("#healthRepairButton").queryAs(Button.class)::fire);
        UiTestSupport.awaitNode(stage, "#guardRepairModal");
        robot.interact(robot.lookup("#guardRepairConfirm").queryAs(Button.class)::fire);

        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> !gateway.unprivilegedCommands.isEmpty());
        assertEquals(List.of(List.of("rev-upgrade")), gateway.unprivilegedCommands);
        assertTrue(gateway.privilegedCommands.isEmpty(),
                "a writable prefix never elevates the repair");
    }

    @Test
    void repairCardShowsScopeFactsTheNoteAndNoCommandRow(FxRobot robot) throws Exception {
        context.settingsService().setLastGuardRun(
                new GuardRun(Instant.now(), false, 2, List.of("git", "zlib")));
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "2 broken links".equals(text("#healthState")));

        robot.interact(robot.lookup("#healthRepairButton").queryAs(Button.class)::fire);
        UiTestSupport.awaitNode(stage, "#guardRepairModal");

        assertEquals("Repair Broken Ports?", text("#guardRepairModalTitle"));
        assertEquals("Runs rev-upgrade, which rebuilds ports whose linked binaries are broken.",
                text("#guardRepairLead"));
        assertEquals("Found", text("#guardRepairFactFound"));
        assertEquals("2 broken links across 2 ports · last diagnostic",
                flowText("#guardRepairFactFoundValue"));
        assertTrue(UiTestSupport.node(stage, "#guardRepairModal .repair-fact-suffix") != null,
                "the scope suffix is its own subtle segment");
        assertEquals("Access", text("#guardRepairFactAccess"));
        assertEquals("Administrator rights, but only when the prefix is not writable.",
                text("#guardRepairFactAccessValue"));
        assertEquals("Time", text("#guardRepairFactTime"));
        assertEquals("Rebuilds can take a long time.", text("#guardRepairFactTimeValue"));
        assertEquals("Run diagnostics first if you only want a read-only check.",
                text("#guardRepairNote"));

        robot.interact(() -> resize(stage, 820, 560));
        WaitForAsyncUtils.waitForFxEvents();
        Region card = robot.lookup("#guardRepairModalCard").queryAs(Region.class);
        assertEquals(480.0, UiTestSupport.onFx(card::getPrefWidth), 0.5,
                "the repair card is 480 px wide");
        assertEquals(480.0, UiTestSupport.onFx(() -> card.getLayoutBounds().getWidth()), 0.5);
        assertTrue(UiTestSupport.onFx(() -> card.getLayoutBounds().getHeight()) < 480.0,
                "the card keeps content height at the 820×560 minimum");
        ScrollPane cardBody = robot.lookup("#guardRepairModalBody").queryAs(ScrollPane.class);
        assertFalse(UiTestSupport.onFx(() -> cardBody.lookupAll(".scroll-bar").stream()
                        .anyMatch(node -> node instanceof ScrollBar bar
                                && bar.getOrientation() == Orientation.VERTICAL
                                && bar.isVisible())),
                "no body scrollbar at the content height");

        assertNull(UiTestSupport.node(stage, "#guardRepairBody"),
                "the packed body paragraph is retired");
        assertNull(UiTestSupport.node(stage, "#guardRepairModal .sync-command-card"),
                "no command row: the repair may run unprivileged");

        assertEquals(List.of("guardRepairCancel", "guardRepairConfirm"), footerOrder());
        Button cancel = robot.lookup("#guardRepairCancel").queryAs(Button.class);
        Button repair = robot.lookup("#guardRepairConfirm").queryAs(Button.class);
        assertEquals("Cancel", cancel.getText());
        assertFalse(cancel.isDefaultButton(), "Cancel must not be the default action");
        assertFalse(cancel.getStyleClass().contains("accent"));
        assertEquals("Repair", repair.getText());
        assertTrue(repair.isDefaultButton(), "Return triggers Repair");
        assertTrue(repair.getStyleClass().contains("accent"));
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> UiTestSupport.onFx(cancel::isFocused));

        robot.interact(() -> cancel.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.ESCAPE, false, false, false, false)));
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> robot.lookup("#guardRepairModal").tryQuery().isEmpty());
        assertTrue(gateway.privilegedCommands.isEmpty(), "Esc runs nothing");
        assertTrue(gateway.unprivilegedCommands.isEmpty(), "Esc runs nothing");
    }

    private String flowText(String selector) {
        return UiTestSupport.onFx(() -> {
            TextFlow flow = (TextFlow) UiTestSupport.node(stage, selector);
            return flow.getChildren().stream()
                    .filter(Text.class::isInstance)
                    .map(node -> ((Text) node).getText())
                    .collect(java.util.stream.Collectors.joining());
        });
    }

    private List<String> footerOrder() {
        return UiTestSupport.onFx(() -> {
            HBox foot = (HBox) UiTestSupport.node(stage, "#guardRepairModalFoot");
            return foot.getChildrenUnmodifiable().stream()
                    .filter(node -> node instanceof Button)
                    .map(Node::getId)
                    .toList();
        });
    }

    private static int occurrences(String text, String needle) {
        int count = 0;
        for (int index = text.indexOf(needle); index >= 0;
                index = text.indexOf(needle, index + needle.length())) {
            count++;
        }
        return count;
    }

    @Test
    void localeSwitchRetranslatesWithoutAnotherProbe(FxRobot robot) throws Exception {
        gateway.setHomebrewConflicts(new LinkedHashSet<>(List.of("git")));
        openGuard(robot);
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "1 binary shadowed".equals(text("#homebrewState")));
        int calls = gateway.homebrewCallCount();

        robot.interact(() -> context.i18n().setLocale(Locale.GERMAN));
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> "Umgebung".equals(text("#environmentTitle")));
        assertEquals("MacPorts-Kompatibilität", text("#compatibilityTitle"));
        assertEquals("1 Binary verdeckt", text("#homebrewState"));
        assertEquals("Diagnose ausführen", robot.lookup("#healthDiagnoseButton")
                .queryAs(Button.class).getText());
        assertTrue(text("#healthSafety").contains("Administratorfreigabe"));
        assertEquals("1 Prüfung erfordert Aufmerksamkeit", text("#guardSummaryText"));
        assertEquals(calls, gateway.homebrewCallCount());
    }

    @Test
    void compactSizeReflowsFactsToTwoColumnsWithoutHorizontalOverflow(FxRobot robot) throws Exception {
        gateway.setHomebrewConflicts(new LinkedHashSet<>(List.of("git", "python3")));
        robot.interact(() -> resize(stage, 1200, 820));
        openGuard(robot);
        awaitFirstProbe();
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> UiTestSupport.onFx(() -> facts(robot).getColumnConstraints().size() == 3));

        robot.interact(() -> resize(stage, 820, 560));
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> UiTestSupport.onFx(() -> facts(robot).getColumnConstraints().size() == 2));
        ScrollPane screen = robot.lookup("#guardScreen").queryAs(ScrollPane.class);
        VBox page = robot.lookup("#guardPage").queryAs(VBox.class);
        assertTrue(page.getWidth() <= screen.getViewportBounds().getWidth() + 0.5);
        assertEquals(ScrollPane.ScrollBarPolicy.NEVER, screen.getHbarPolicy());
        assertEquals(3, UiTestSupport.onFx(() ->
                robot.lookup("#homebrewTable").queryAs(TableView.class).getColumns().size()));
        assertTrue(robot.lookup("#healthActions").queryAs(HBox.class).getHeight() <= 40);
        TextArea area = robot.lookup("#healthOutputText").queryAs(TextArea.class);
        assertEquals(230.0, area.getMaxHeight(), 0.5);
    }

    private void openGuard(FxRobot robot) throws Exception {
        robot.interact(() -> robot.lookup("#guardButton").queryAs(Button.class).fire());
        UiTestSupport.awaitNode(stage, "#guardScreen");
    }

    private void awaitFirstProbe() throws Exception {
        WaitForAsyncUtils.waitFor(TIMEOUT, TimeUnit.SECONDS,
                () -> context.state().guardWarningCount().get() != AppState.GUARD_UNKNOWN
                        && !text("#guardSummaryText").isBlank());
    }

    private String text(String selector) {
        return UiTestSupport.text(stage, selector);
    }

    private GridPane facts(FxRobot robot) {
        return robot.lookup("#environmentFacts").queryAs(GridPane.class);
    }

    private static void resize(Stage stage, double width, double height) {
        stage.setWidth(width);
        stage.setHeight(height);
    }

    private static EnvironmentProbe.Snapshot snapshot(Instant indexModified) {
        return new EnvironmentProbe.Snapshot(
                new EnvironmentProbe.MacOs(Optional.of("macOS"), Optional.of("15.2"),
                        Optional.of("arm64")),
                new EnvironmentProbe.MacPorts(Optional.of("2.12.7"), Optional.of("/opt/local")),
                new EnvironmentProbe.Xcode(Optional.of("16.2"),
                        Optional.of("/Library/Developer/CommandLineTools")),
                new EnvironmentProbe.PortIndex(Optional.of(indexModified), Optional.empty(),
                        PortIndexStamp.Source.RSYNC_TARBALL),
                new EnvironmentProbe.Tcl(Optional.empty()),
                new EnvironmentProbe.Shell(Optional.of("/bin/zsh"),
                        Optional.of(ShellPathAnalyzer.Shell.ZSH)));
    }

    private static final class FakeEnvironmentSnapshots implements EnvironmentSnapshotPort {

        private EnvironmentProbe.Snapshot snapshot;
        private boolean fail;

        FakeEnvironmentSnapshots(EnvironmentProbe.Snapshot snapshot) {
            this.snapshot = snapshot;
        }

        void set(EnvironmentProbe.Snapshot next) {
            snapshot = next;
        }

        void fail(boolean fail) {
            this.fail = fail;
        }

        @Override
        public CompletableFuture<EnvironmentProbe.Snapshot> capture() {
            if (fail) {
                return CompletableFuture.failedFuture(
                        new CompletionException(new IllegalStateException("probe failed")));
            }
            return CompletableFuture.completedFuture(snapshot);
        }
    }
}
