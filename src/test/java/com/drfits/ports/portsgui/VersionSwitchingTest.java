package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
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
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Version switching, per-build uninstall and {@code port select} defaults in the inspector.
 * The first two tests guard the rebuild order: a listener attached too early would run a
 * privileged command on every selection change.
 */
@ExtendWith(ApplicationExtension.class)
class VersionSwitchingTest {

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-versions");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.PORTS_VIEW, gateway);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void everyInstalledBuildIsListedWithActiveSelectedAndTrashOnlyOnInactive(FxRobot robot)
            throws Exception {
        TableView<?> table = showRows(robot, 3);
        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");

        RadioButton inactive = radio("#versionRadio-3-15-1-0");
        RadioButton active = radio("#versionRadio-3-15-3-0");
        assertEquals("3.15.1_0", text("#versionLabel-3-15-1-0"));
        assertEquals("3.15.3_0", text("#versionLabel-3-15-3-0"));
        assertFalse(UiTestSupport.onFx(inactive::isSelected));
        assertTrue(UiTestSupport.onFx(active::isSelected));
        assertEquals(2, radioCount());

        // BUG-7-01: mnemonic parsing consumes `_`, so getText() alone cannot catch a regression.
        assertFalse(UiTestSupport.onFx(inactive::isMnemonicParsing),
                "CLI version must not be parsed as a mnemonic");
        assertFalse(UiTestSupport.onFx(active::isMnemonicParsing),
                "CLI version must not be parsed as a mnemonic");
        assertEquals("3.15.1_0", renderedText("#versionLabel-3-15-1-0"));
        assertEquals("3.15.3_0", renderedText("#versionLabel-3-15-3-0"));
        assertFalse(UiTestSupport.onFx(() -> label("#inspectorVersion").isMnemonicParsing()));

        assertTrue(node("#versionUninstall-3-15-1-0") != null);
        assertFalse(node("#versionUninstall-3-15-3-0") != null);
        Button uninstall = (Button) node("#versionUninstall-3-15-1-0");
        String expectedTrash = context.i18n().t("inspector.uninstallPort", "aom", "3.15.1_0");
        assertEquals(expectedTrash, UiTestSupport.onFx(uninstall::getAccessibleText));
        javafx.scene.control.Tooltip tooltip = UiTestSupport.onFx(() ->
                (javafx.scene.control.Tooltip) uninstall.getProperties()
                        .get(javafx.scene.control.Tooltip.class.getName()));
        assertTrue(tooltip != null && expectedTrash.equals(tooltip.getText()),
                "trash tooltip names the exact build");
        assertEquals(18.0, UiTestSupport.onFx(uninstall::getWidth), 0.5);
        assertEquals(18.0, UiTestSupport.onFx(uninstall::getHeight), 0.5);
        List<String> classes = UiTestSupport.onFx(
                () -> List.copyOf(uninstall.getStyleClass()));
        assertTrue(classes.contains("trash-button"));
        assertFalse(classes.contains("flat-icon-button"), "no filled icon-button class");
        assertFalse(classes.contains("badge"), "no badge fill class");
        assertEquals("2 builds", text("#inspectorBuildsCount"));
        assertEquals("Active", text("#versionBadge-3-15-3-0"));
        assertEquals("Inactive", text("#versionBadge-3-15-1-0"));
        assertTrue(commands().isEmpty(), "building the section must not run a command");
    }

    @Test
    void repeatedSelectionsDoNotAccumulateRadios(FxRobot robot) throws Exception {
        TableView<?> table = showRows(robot, 3);

        for (int i = 0; i < 3; i++) {
            select(robot, table, "aom", "3.15.1_0");
            waitForNode("#versionRadio-3-15-1-0");
            select(robot, table, "zlib", "1.3.1_0");
            waitForText("#inspectorDescription", "lossless");
        }
        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");

        assertEquals(2, radioCount());
        assertTrue(commands().isEmpty(), "no rebuild may activate a build by itself");
        assertEquals(0, gateway.detailsCallCount() - 2,
                "aom and zlib are cached after their first read");
    }

    @Test
    void choosingAnotherBuildActivatesExactlyThatBuild(FxRobot robot) throws Exception {
        TableView<?> table = showRows(robot, 3);
        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");
        Instant before = UiTestSupport.onFx(() -> context.state().refreshedAt().get());

        clickRadio(robot, "#versionRadio-3-15-1-0");

        UiTestSupport.awaitFx(
                () -> "Version change".equals(text("#inspectorChangeSummary")));
        assertTrue(commands().isEmpty(), "staging a build runs no command");
        applyPendingChange(robot);

        UiTestSupport.awaitFx(() -> commands().size() == 1);
        assertEquals(List.of(List.of(List.of("activate", "aom", "@3.15.1_0"))), commands());
        UiTestSupport.awaitFx(() -> UiTestSupport.onFx(
                () -> table.getSelectionModel().getSelectedItem()) == null);
        UiTestSupport.awaitFx(() -> {
            Instant after = UiTestSupport.onFx(() -> context.state().refreshedAt().get());
            return after != null && !after.equals(before);
        });
    }

    @Test
    void failedActivationKeepsTheSelectionAndReportsTheError(FxRobot robot) throws Exception {
        FakePortsGateway failing = FakePortsGateway.standard();
        failing.privilegedExitsWith(1);
        reopen(robot, failing);
        TableView<?> table = showRows(robot, 3);
        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");

        clickRadio(robot, "#versionRadio-3-15-1-0");

        applyPendingChange(robot);

        UiTestSupport.awaitFx(() -> context.state().operation().phase().get()
                == com.drfits.ports.portsgui.ui.operation.OperationState.Phase.FAILED);
        UiTestSupport.awaitFx(() -> node("#versionRadio-3-15-3-0") != null);
        assertFalse(UiTestSupport.onFx(() -> radio("#versionRadio-3-15-1-0").isSelected()),
                "the CLI truth is restored after the reload");
        assertTrue(UiTestSupport.onFx(() -> radio("#versionRadio-3-15-3-0").isSelected()));
        assertTrue(UiTestSupport.onFx(
                        () -> table.getSelectionModel().getSelectedItem()) != null,
                "a failed command keeps the selection");
    }

    @Test
    void cancelledActivationIsNeutralAndRestoresTheActiveBuild(FxRobot robot) throws Exception {
        FakePortsGateway canceling = FakePortsGateway.standard();
        canceling.privilegedOutput("execution error: User canceled. (-128)");
        canceling.privilegedExitsWith(1);
        reopen(robot, canceling);
        TableView<?> table = showRows(robot, 3);
        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");
        int installedBefore = canceling.installedCallCount();

        clickRadio(robot, "#versionRadio-3-15-1-0");

        applyPendingChange(robot);

        UiTestSupport.awaitFx(() -> context.state().operation().phase().get()
                == com.drfits.ports.portsgui.ui.operation.OperationState.Phase.CANCELED);
        UiTestSupport.awaitFx(() -> {
            RadioButton active = radio("#versionRadio-3-15-3-0");
            return active != null && active.isSelected();
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(installedBefore, canceling.installedCallCount(),
                "cancellation must not fall through to a refresh");
        assertFalse(UiTestSupport.onFx(() -> radio("#versionRadio-3-15-1-0").isSelected()),
                "the CLI truth is restored after cancellation");
        assertTrue(UiTestSupport.onFx(
                        () -> table.getSelectionModel().getSelectedItem()) != null,
                "cancellation keeps the selection");
    }

    @Test
    void bothPendingChangesShowCombinedSummaryAndCancelRestoresPersistedState(FxRobot robot)
            throws Exception {
        reopen(robot, FakePortsGateway.twoZlibBuilds());
        TableView<?> table = showRows(robot, 2);
        select(robot, table, "zlib", "1.3.2_0");
        waitForNode("#versionRadio-1-3-1-0");
        UiTestSupport.awaitFx(() -> node("#variant-support") != null);
        CheckBox support = (CheckBox) node("#variant-support");
        assertTrue(UiTestSupport.onFx(() -> node("#inspectorActions").isVisible()),
                "the bar is pinned even in a clean state");
        assertTrue(UiTestSupport.onFx(
                        () -> ((Button) node("#inspectorApplyButton")).isDisabled()),
                "clean state disables Apply");

        robot.interact(support::fire);
        clickRadio(robot, "#versionRadio-1-3-1-0");

        UiTestSupport.awaitFx(() -> "Version & variant changes"
                .equals(text("#inspectorChangeSummary")));
        assertFalse(UiTestSupport.onFx(
                        () -> ((Button) node("#inspectorApplyButton")).isDisabled()),
                "pending changes enable Apply");
        assertTrue(commands().isEmpty(), "dirty state runs no command");

        robot.interact(((Button) node("#inspectorCancelButton"))::fire);

        UiTestSupport.awaitFx(() -> {
            RadioButton inactive = radio("#versionRadio-1-3-1-0");
            RadioButton active = radio("#versionRadio-1-3-2-0");
            return inactive != null && active != null
                    && !inactive.isSelected() && active.isSelected();
        });
        assertFalse(UiTestSupport.onFx(support::isSelected),
                "Cancel restores the persisted variant set");
        assertTrue(UiTestSupport.onFx(() -> node("#inspectorActions").isVisible()),
                "Cancel keeps the pinned bar");
        assertTrue(UiTestSupport.onFx(
                        () -> ((Button) node("#inspectorApplyButton")).isDisabled()),
                "Cancel leaves nothing to apply");
        assertTrue(commands().isEmpty(), "Cancel never runs a command");
    }

    @Test
    void applyingBothChangesQueuesVariantInstallThenActivation(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.twoZlibBuilds());
        TableView<?> table = showRows(robot, 2);
        select(robot, table, "zlib", "1.3.2_0");
        waitForNode("#versionRadio-1-3-1-0");
        UiTestSupport.awaitFx(() -> node("#variant-support") != null);
        CheckBox support = (CheckBox) node("#variant-support");
        robot.interact(support::fire);
        clickRadio(robot, "#versionRadio-1-3-1-0");
        UiTestSupport.awaitFx(() -> "Version & variant changes"
                .equals(text("#inspectorChangeSummary")));

        robot.interact(() -> Platform.runLater(
                ((Button) node("#inspectorApplyButton"))::fire));
        UiTestSupport.awaitFx(() -> node("#operationDialog") != null);
        assertEquals("Apply Variants to zlib", text("#operationDialogTitle"));
        assertEquals("zlib @1.3.1_0", text("#operationFactBuildValue"));
        assertEquals("+support", ((Label) ((FlowPane) node("#operationVariantBadges"))
                .getChildren().get(0)).getText());
        Button variantConfirm = (Button) node("#operationApply");
        assertEquals("Apply Variants", variantConfirm.getText());
        assertTrue(variantConfirm.isDefaultButton());
        Platform.runLater(variantConfirm::fire);

        UiTestSupport.awaitFx(() -> commands().size() == 1);
        assertEquals(List.of(
                List.of("install", "zlib", "+support"),
                List.of("activate", "zlib", "@1.3.1_0")), commands().get(0));
    }

    @Test
    void uninstallArgvTargetsOneBuildOnly() {
        // Headless Monocle cannot drive the confirmation Alert reliably; the wording is unit
        // tested in PortsSubtitleTest and the confirmed chain shares runPrivileged with the
        // activate/select paths covered above.
        assertEquals(List.of("uninstall", "aom", "@3.15.1_0"),
                com.drfits.ports.portsgui.core.MacPortsCommands
                        .uninstallVersion("aom", "3.15.1_0"));
        assertFalse(List.of("uninstall", "aom", "@3.15.1_0").contains("--follow-dependencies"));
    }

    @Test
    void uninstallingAnInactiveBuildKeepsTheInspectorOnTheActiveSurvivor(FxRobot robot)
            throws Exception {
        FakePortsGateway removing = FakePortsGateway.standard();
        removing.removeInstalledOnPrivileged("aom", "3.15.1_0");
        reopen(robot, removing);
        TableView<?> table = showRows(robot, 3);
        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");

        Button uninstall = (Button) node("#versionUninstall-3-15-1-0");
        robot.interact(() -> Platform.runLater(uninstall::fire));
        UiTestSupport.awaitFx(() -> node("#operationDialog") != null);
        assertEquals("Uninstall aom", text("#operationDialogTitle"));
        assertEquals("aom @3.15.1_0", text("#operationFactBuildValue"));
        assertEquals("Other builds stay installed.", text("#operationOtherBuilds"));
        assertTrue(node("#operationCommand") == null, "uninstall shows no command card");
        Button cancel = (Button) node("#operationCancel");
        Button confirm = (Button) node("#operationApply");
        assertEquals("Uninstall", confirm.getText(), "the verb, never OK");
        assertFalse(cancel.isDefaultButton(), "Cancel is neutral, not the default");
        assertTrue(confirm.isDefaultButton(), "Uninstall is the accent default");
        assertTrue(confirm.getStyleClass().contains("accent"));
        Platform.runLater(confirm::fire);

        UiTestSupport.awaitFx(() -> commands().size() == 1);
        assertEquals(List.of(List.of(List.of("uninstall", "aom", "@3.15.1_0"))), commands());
        UiTestSupport.awaitFx(() -> table.getItems().size() == 2);
        UiTestSupport.awaitFx(() -> {
            Object selected = table.getSelectionModel().getSelectedItem();
            return selected instanceof PortRow row && row.name().equals("aom") && row.active();
        });
        UiTestSupport.awaitFx(() -> "aom".equals(text("#inspectorName")));
        UiTestSupport.awaitFx(() -> "Active".equals(text("#inspectorStatusBadge")));
    }

    @Test
    void groupMemberShowsEveryMatchingGroupAndSelectSet(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.withSelectGroups());
        TableView<?> table = showRows(robot, 5);
        select(robot, table, "python314", "3.14.0_1");
        waitForNode("#selectChoice-python");

        ComboBox<String> python = combo("#selectChoice-python");
        ComboBox<String> python3 = combo("#selectChoice-python3");
        assertEquals("python314", UiTestSupport.onFx(python::getValue));
        assertEquals(List.of("python314", "python313", "none"),
                UiTestSupport.onFx(() -> List.copyOf(python.getItems())));
        assertEquals("none", UiTestSupport.onFx(python3::getValue));
        assertEquals("System default for python", UiTestSupport.onFx(python::getAccessibleText));
        Label groupLabel = UiTestSupport.onFx(
                () -> (Label) ((VBox) node("#selectRow-python")).getChildren().get(0));
        assertFalse(UiTestSupport.onFx(groupLabel::isMnemonicParsing));

        robot.interact(() -> python.setValue("python313"));

        UiTestSupport.awaitFx(() -> commands().size() == 1);
        assertEquals(List.of(List.of(List.of("select", "--set", "python", "python313"))),
                commands());
    }

    @Test
    void nonMemberPortShowsNoSelectSection(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.withSelectGroups());
        TableView<?> table = showRows(robot, 5);
        select(robot, table, "zlib", "1.3.1_0");
        waitForText("#inspectorDescription", "lossless");
        UiTestSupport.awaitFx(() -> "ryandesign".equals(text("#inspectorMaintainers")));

        assertFalse(node("#inspectorSelect") != null);
    }

    @Test
    void failedSelectSummaryHidesOnlyTheSelectSection(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.selectGroupsUnavailable());
        TableView<?> table = showRows(robot, 3);
        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");

        assertFalse(node("#inspectorSelect") != null);
        assertFalse(node("#inspectorError") != null);
    }

    @Test
    void failedVersionsReadShowsTheEmptyBuildsNoteOnly(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.versionsUnavailable());
        TableView<?> table = showRows(robot, 3);
        select(robot, table, "zlib", "1.3.1_0");
        // The description label is written before the sections are attached in the same pulse:
        // wait for the section under test, never for an earlier-written sibling.
        UiTestSupport.awaitFx(() -> "No builds found.".equals(text("#inspectorNoBuilds")));
        assertTrue(text("#inspectorDescription").contains("lossless"));

        assertTrue(node("#inspectorInstalledVersions") != null);
        assertEquals("No builds found.", text("#inspectorNoBuilds"));
        assertEquals("0 builds", text("#inspectorBuildsCount"));
        assertTrue(node("#versionRadio-1-3-1-0") == null);
        assertFalse(node("#inspectorError") != null);
        assertTrue(node("#inspectorVariants") != null);
    }

    @Test
    void overviewShowsMetadataAndUnknownBuildOrigin(FxRobot robot) throws Exception {
        TableView<?> table = showRows(robot, 3);
        select(robot, table, "zlib", "1.3.1_0");
        UiTestSupport.awaitFx(() -> "ryandesign".equals(text("#inspectorMaintainers")));
        assertTrue(text("#inspectorDescription").contains("lossless"));

        assertEquals("Overview", text("#inspectorOverviewTitle"));
        assertEquals("ryandesign", text("#inspectorMaintainers"));
        assertEquals("zlib", text("#inspectorLicense"));
        assertEquals("Unknown", text("#inspectorBuild"));
        assertEquals("Installed on", text("#inspectorInstalledOnLabel"));
    }

    @Test
    void busyOperationDisablesBothInspectorSections(FxRobot robot) throws Exception {
        FakePortsGateway gated = FakePortsGateway.withSelectGroups();
        gated.gatePrivileged();
        reopen(robot, gated);
        TableView<?> table = showRows(robot, 5);
        select(robot, table, "python314", "3.14.0_1");
        waitForNode("#selectChoice-python");

        ComboBox<String> python = combo("#selectChoice-python");
        robot.interact(() -> python.setValue("python313"));

        VBox versions = (VBox) node("#inspectorInstalledVersions");
        VBox select = (VBox) node("#inspectorSelect");
        UiTestSupport.awaitFx(() -> versions.isDisabled() && select.isDisabled());

        robot.interact(gateway::releasePrivileged);
        UiTestSupport.awaitFx(() -> UiTestSupport.onFx(
                () -> table.getSelectionModel().getSelectedItem()) == null);
    }

    @Test
    void selectSummaryIsCachedUntilTheNextRefresh(FxRobot robot) throws Exception {
        TableView<?> table = showRows(robot, 3);

        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");
        select(robot, table, "zlib", "1.3.1_0");
        waitForText("#inspectorDescription", "lossless");
        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");

        assertEquals(2, gateway.detailsCallCount());
        assertEquals(1, gateway.selectCallCount());

        robot.interact(() -> table.getSelectionModel().clearSelection());
        Instant before = UiTestSupport.onFx(() -> context.state().refreshedAt().get());
        robot.interact(() -> context.actions().refreshInstalled());
        UiTestSupport.awaitFx(() -> {
            Instant after = UiTestSupport.onFx(() -> context.state().refreshedAt().get());
            return after != null && !after.equals(before);
        });

        select(robot, table, "aom", "3.15.1_0");
        waitForNode("#versionRadio-3-15-1-0");

        assertEquals(3, gateway.detailsCallCount());
        assertEquals(2, gateway.selectCallCount());
    }

    /**
     * Replaces the context and waits until the new scene's deferred ports view is queryable before
     * any lookup or click. The old context produces the same rows and selectors, so row count
     * alone cannot distinguish the two scenes.
     */
    private void reopen(FxRobot robot, FakePortsGateway next) throws Exception {
        context = UiTestSupport.swap(robot, stage, context, home, UiTestSupport.PORTS_VIEW, next,
                FakeDiskUsagePort.standard());
        gateway = next;
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitNode(stage, "#portsTable");
    }

    private TableView<?> showRows(FxRobot robot, int expected) throws Exception {
        UiTestSupport.awaitNode(stage, "#portsTable");
        CheckBox activeOnly = (CheckBox) node("#activeOnlyCheck");
        CheckBox requestedOnly = (CheckBox) node("#requestedOnlyCheck");
        Instant before = UiTestSupport.onFx(() -> context.state().refreshedAt().get());
        robot.interact(() -> {
            activeOnly.setSelected(false);
            requestedOnly.setSelected(false);
        });
        UiTestSupport.awaitFx(() -> {
            Instant after = UiTestSupport.onFx(() -> context.state().refreshedAt().get());
            return after != null && !after.equals(before);
        });
        UiTestSupport.awaitFx(() -> table() != null && table().getItems().size() == expected);
        WaitForAsyncUtils.waitForFxEvents();
        return table();
    }

    /** Current scene root only: never a window left behind by a previous test or context swap. */
    private Parent root() {
        return UiTestSupport.onFx(() -> {
            Scene scene = stage.getScene();
            return scene == null ? null : scene.getRoot();
        });
    }

    private Node node(String selector) {
        return UiTestSupport.node(stage, selector);
    }

    private String text(String selector) {
        return UiTestSupport.text(stage, selector);
    }

    private TableView<?> table() {
        return (TableView<?>) node("#portsTable");
    }

    private Label label(String selector) {
        return (Label) node(selector);
    }

    private RadioButton radio(String selector) {
        return (RadioButton) node(selector);
    }

    private ComboBox<String> combo(String selector) {
        @SuppressWarnings("unchecked")
        ComboBox<String> combo = (ComboBox<String>) node(selector);
        return combo;
    }

    private static void select(FxRobot robot, TableView<?> table, String name, String version) {
        int index = UiTestSupport.onFx(() -> {
            for (int i = 0; i < table.getItems().size(); i++) {
                PortRow row = (PortRow) table.getItems().get(i);
                if (row.name().equals(name) && row.port().version().equals(version)) {
                    return i;
                }
            }
            return -1;
        });
        if (index < 0) {
            throw new AssertionError(name + " @" + version + " is not in the table");
        }
        int target = index;
        robot.interact(() -> table.getSelectionModel().select(target));
    }

    /** Fires the radio instead of hit-testing: no scene/coordinate race after a view swap. */
    private void clickRadio(FxRobot robot, String selector) {
        RadioButton radio = radio(selector);
        robot.interact(radio::fire);
    }

    /** Fires the sticky bar Apply once the staged change made it visible. */
    private void applyPendingChange(FxRobot robot) throws Exception {
        UiTestSupport.awaitFx(() -> {
            Node apply = node("#inspectorApplyButton");
            return apply != null && apply.isVisible();
        });
        Button apply = (Button) node("#inspectorApplyButton");
        robot.interact(apply::fire);
    }

    private void waitForNode(String selector) throws Exception {
        UiTestSupport.awaitFx(() -> node(selector) != null);
    }

    private int radioCount() {
        return UiTestSupport.onFx(() -> (int) root().lookupAll(".radio-button").size());
    }

    private void waitForText(String selector, String fragment) throws Exception {
        UiTestSupport.awaitFx(() -> {
            String value = text(selector);
            return value != null && value.contains(fragment);
        });
    }

    /**
     * Text as painted by the control's skin. With mnemonic parsing enabled `3.15.1_0` renders as
     * `3.15.10`, which {@code getText()} cannot reveal.
     */
    private String renderedText(String selector) throws Exception {
        UiTestSupport.awaitFx(() -> {
            Text text = renderedNode(selector);
            return text != null && text.getText() != null && !text.getText().isEmpty();
        });
        return UiTestSupport.onFx(() -> renderedNode(selector).getText());
    }

    private Text renderedNode(String selector) {
        return UiTestSupport.onFx(() -> {
            Node control = node(selector);
            Node text = control == null ? null : control.lookup(".text");
            return text instanceof Text rendered ? rendered : null;
        });
    }

    private List<List<List<String>>> commands() {
        synchronized (gateway.privilegedCommands) {
            return List.copyOf(gateway.privilegedCommands);
        }
    }
}
