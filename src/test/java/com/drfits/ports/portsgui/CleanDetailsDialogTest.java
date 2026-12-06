package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.ByteSizes;
import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.Typography;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(ApplicationExtension.class)
class CleanDetailsDialogTest {

    private static final List<String> TOGGLES = List.of(
            "#cleanBuildsToggle", "#cleanDistfilesToggle", "#cleanLeavesToggle");

    /** Seven long, realistic port names: the worst case the leaf list must trim to two lines. */
    private static final List<String> LONG_LEAVES = List.of("py311-sphinx-rtd-theme",
            "py311-matplotlib-inline", "py311-jupyter-client-console",
            "py311-notebook-shim-tests", "py311-pandas-stubs-extras",
            "py311-numpy-quaternion-tests", "py311-scikit-learn-extras");

    private Path home;
    private AppContext context;
    private FakePortsGateway gateway;
    private FakeDiskUsagePort diskUsage;
    private Stage stage;

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-clean-details");
        gateway = FakePortsGateway.dependency();
        gateway.setLeaves(Set.of("aom", "libpng"));
        diskUsage = FakeDiskUsagePort.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway, diskUsage);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    /** AC-1: the checkbox is the title and the card is one target; disabled sections ignore clicks. */
    @Test
    void checkboxOwnsTitleAndHeadClickTogglesOnce(FxRobot robot) throws Exception {
        gateway.gateLeaves();
        open(robot, waitForEnabledClean(robot));
        Node modal = waitForShell(robot);

        CheckBox builds = toggle(modal, "#cleanBuildsToggle");
        CheckBox distfiles = toggle(modal, "#cleanDistfilesToggle");
        CheckBox leaves = toggle(modal, "#cleanLeavesToggle");
        assertEquals("Inactive builds", builds.getText());
        assertEquals("Distfiles", distfiles.getText());
        assertEquals("Unused leaf dependencies", leaves.getText());
        for (String stale : List.of("#cleanBuildsHeader", "#cleanDistfilesHeader",
                "#cleanLeavesHeader")) {
            assertNull(modal.lookup(stale), stale);
        }
        for (CheckBox toggle : List.of(builds, distfiles, leaves)) {
            assertTrue(toggle.getAccessibleText() == null
                    || toggle.getAccessibleText().isBlank(), "no duplicate accessible title");
        }

        assertTrue(leaves.isDisabled());
        click(modal, "#cleanLeavesExplain");
        assertFalse(leaves.isSelected(), "a disabled section ignores a head click");

        gateway.releaseLeaves();
        waitForLeaves(modal);
        assertFalse(leaves.isDisabled());

        click(modal, "#cleanBuildsToggle");
        assertTrue(builds.isSelected(), "a click on the checkbox is not toggled twice");
        click(modal, "#cleanBuildsExplain");
        assertFalse(builds.isSelected(), "one click on the explainer flips the section once");
        click(modal, "#cleanBuildsCount");
        assertTrue(builds.isSelected(), "the count belongs to the head target");
        click(modal, "#cleanDistfilesExplain");
        assertFalse(distfiles.isSelected());
        click(modal, "#cleanLeavesExplain");
        assertTrue(leaves.isSelected());

        applyCss(modal);
        for (CheckBox toggle : List.of(builds, distfiles, leaves)) {
            Bounds bounds = UiTestSupport.onFx(toggle::getLayoutBounds);
            assertTrue(bounds.getWidth() >= 20 && bounds.getHeight() >= 20,
                    toggle.getId() + " target " + bounds);
        }
        dismiss(robot, modal);
    }

    /** AC-2: flat cards, and the read-only sentence moved into the two-line subtitle. */
    @Test
    void cardsAreFlatAndReadOnlyNoteMovesToSubtitle(FxRobot robot) throws Exception {
        open(robot, waitForEnabledClean(robot));
        Node modal = waitForShell(robot);

        for (String id : List.of("#cleanBuildsCard", "#cleanDistfilesCard", "#cleanLeavesCard")) {
            Node card = modal.lookup(id);
            assertNotNull(card, id);
            assertNull(((javafx.scene.layout.Region) card).getEffect(), id + " has no shadow");
            assertTrue(((javafx.scene.layout.Region) card).getBorder() == null
                    || ((javafx.scene.layout.Region) card).getBorder().getStrokes().isEmpty(),
                    id + " has no border");
            assertTrue(card.getStyleClass().contains("clean-card"), id);
        }
        assertNull(modal.lookup("#cleanSummaryNote"));
        String subtitle = text(modal, "#cleanModalSubtitle");
        assertTrue(subtitle.contains("Remove inactive builds"), subtitle);
        assertTrue(subtitle.contains("Read-only preview. Nothing is removed"), subtitle);
        assertTrue(subtitle.contains("\n"), "subtitle is two lines");

        String card = rule(cleanCss(), ".clean-card");
        assertTrue(card.contains("-color-bg-subtle"), card);
        assertTrue(Pattern.compile("-fx-background-radius: 9").matcher(card).find(), card);
        assertFalse(card.contains("-fx-border"), card);
        assertFalse(card.contains("-fx-effect"), card);
        dismiss(robot, modal);
    }

    /** AC-3: the build count is plain mono text; the novelty badges are gone. */
    @Test
    void buildsCountIsMonoTextAndBadgesAreGone(FxRobot robot) throws Exception {
        open(robot, waitForEnabledClean(robot));
        Node modal = waitForShell(robot);
        applyCss(modal);

        Label count = (Label) modal.lookup("#cleanBuildsCount");
        assertEquals(String.valueOf(FakeDiskUsagePort.INACTIVE_BUILDS), count.getText());
        assertEquals(UiTestSupport.onFx(() -> Typography.families().mono()), family(count));
        assertEquals(UiTestSupport.onFx(() ->
                ((Label) modal.lookup("#cleanBuildsExplain")).getTextFill()), fill(count));
        assertNull(modal.lookup("#cleanBuildsBadge"));
        assertNull(modal.lookup("#cleanLeavesBadge"));
        dismiss(robot, modal);
    }

    /** AC-4: technical labels share the one mono family; the path is one localized line. */
    @Test
    void technicalDataUsesTheMonoFamily(FxRobot robot) throws Exception {
        Node modal = openWithLeaves(robot);
        applyCss(modal);

        String mono = UiTestSupport.onFx(() -> Typography.families().mono());
        for (String id : List.of("#cleanBuildRow-0", "#cleanBuildSize-0", "#cleanDistfilesPath",
                "#cleanLeavesList", "#cleanBuildsSize", "#cleanDistfilesSize",
                "#cleanLeavesSize")) {
            assertEquals(mono, family(modal.lookup(id)), id);
        }
        assertEquals("42 files in /opt/local/var/macports/distfiles",
                text(modal, "#cleanDistfilesPath"));
        dismiss(robot, modal);
    }

    /** AC-5: the summary is the scan total; only the button follows the selection. */
    @Test
    void summaryIsTheScanTotalAndButtonCarriesTheSelection(FxRobot robot) throws Exception {
        Node modal = openWithLeaves(robot);

        Button reclaim = button(modal, "#cleanReclaim");
        assertEquals("4.08 GB", text(modal, "#cleanSummaryTotal"));
        assertEquals("Reclaim 3.40 GB", reclaim.getText());

        robot.interact(() -> toggle(modal, "#cleanBuildsToggle").setSelected(false));
        assertEquals("Reclaim 2.20 GB", reclaim.getText());
        assertEquals("4.08 GB", text(modal, "#cleanSummaryTotal"),
                "the summary never follows the selection");

        robot.interact(() -> toggle(modal, "#cleanDistfilesToggle").setSelected(false));
        assertEquals("Reclaim", reclaim.getText());
        assertTrue(reclaim.isDisabled());
        for (String stale : List.of("#cleanSelected", "#cleanSelectedLabel", "#cleanTotal")) {
            assertNull(modal.lookup(stale), stale);
        }
        dismiss(robot, modal);
    }

    /** AC-6: leaf ports are one plain list, the only accent is the confirm button. */
    @Test
    void leafPortsRenderAsOnePlainList(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.dependency().withInstalledLeaves(15),
                FakeDiskUsagePort.standard());
        Node modal = openWithLeaves(robot);

        assertEquals("leaf00 · leaf01 · leaf02 · leaf03 · leaf04 · leaf05 · leaf06",
                text(modal, "#cleanLeavesList"), "seven names inline, no +N suffix");
        assertEquals("15 leaf ports", text(modal, "#cleanLeavesCount"));
        assertNull(modal.lookup("#cleanLeavesChips"));
        assertTrue(modal.lookupAll(".clean-chip").isEmpty(), "no chip survives");
        Set<Node> accents = modal.lookupAll(".accent");
        assertEquals(1, accents.size(), "one accent in the sheet");
        assertTrue(accents.contains(modal.lookup("#cleanReclaim")));
        dismiss(robot, modal);
    }

    /** AC-7: 22 / 13 / 11 px and no half-point step under {@code .clean-*}. */
    @Test
    void dialogContentUsesThe22And13And11Scale(FxRobot robot) throws Exception {
        Node modal = openWithLeaves(robot);
        applyCss(modal);

        assertFontSize(modal, "#cleanSummaryTotal", 22);
        for (String id : TOGGLES) {
            assertFontSize(modal, id, 13);
        }
        for (String id : List.of("#cleanBuildsExplain", "#cleanBuildsCount", "#cleanBuildsSize",
                "#cleanIncomplete", "#cleanPrivileges", "#cleanLeavesStatus")) {
            assertFontSize(modal, id, 11);
        }
        String css = cleanCss();
        for (String forbidden : List.of("10.5px", "11.5px", "12px", "12.5px")) {
            assertFalse(css.contains(forbidden), forbidden + " survives under .clean-*");
        }
        assertTrue(rule(css, ".clean-warning .ikonli-font-icon").contains("-fx-icon-size: 13"),
                "warning glyph keeps the 13 px scale");
        assertTrue(rule(css, ".clean-foot-note .ikonli-font-icon")
                .contains("-fx-icon-color: -color-fg-muted"), "lock glyph is muted");
        dismiss(robot, modal);
    }

    /** AC-8: a partial scan qualifies the number where it sits and prefixes the button amount. */
    @Test
    void partialScanWarnsNextToTheTotal(FxRobot robot) throws Exception {
        reopen(robot, FakeDiskUsagePort.incomplete());
        robot.interact(() -> gateway.setLeaves(Set.of("libpng")));
        Node modal = openWithLeaves(robot);

        Node warning = modal.lookup("#cleanIncomplete");
        assertTrue(warning.isVisible());
        assertTrue(warning.isManaged());
        assertNotNull(modal.lookup("#cleanIncompleteIcon"));
        Parent summary = (Parent) modal.lookup("#cleanSummary");
        int index = summary.getChildrenUnmodifiable().indexOf(modal.lookup("#cleanSummaryTotal"));
        assertSame(warning, summary.getChildrenUnmodifiable().get(index + 1),
                "the warning sits directly under the total");
        assertEquals("≥ 4.08 GB", text(modal, "#cleanSummaryTotal"));
        assertEquals("Reclaim ≥ 3.40 GB", button(modal, "#cleanReclaim").getText());
        assertEquals("≥ 700.0 MB", text(modal, "#cleanLeavesSize"),
                "every card size carries the same bound");
        assertEquals(1, labelTexts(modal.lookup("#cleanPreview")).stream()
                .filter(value -> value.contains("lower bound")).count(), "one caveat, at the total");
        dismiss(robot, modal);

        reopen(robot, FakeDiskUsagePort.standard());
        robot.interact(() -> gateway.setLeaves(Set.of("libpng")));
        open(robot, waitForEnabledClean(robot));
        modal = waitForShell(robot);
        waitForLeaves(modal);
        assertFalse(modal.lookup("#cleanIncomplete").isManaged());
        assertFalse(modal.lookup("#cleanIncomplete").isVisible());
        assertTrue(labelTexts(modal.lookup("#cleanPreview")).stream()
                .noneMatch(value -> value.startsWith("≥")), "no prefix on a complete scan");
        dismiss(robot, modal);
    }

    /** AC-9: the privileges note and its lock glyph live in the footer, clear of the buttons. */
    @Test
    void privilegesSitInTheFooter(FxRobot robot) throws Exception {
        open(robot, waitForEnabledClean(robot));
        Node modal = waitForShell(robot);

        Node privileges = modal.lookup("#cleanPrivileges");
        assertNotNull(privileges);
        assertEquals("cleanModalFoot", privileges.getParent().getId());
        assertTrue(privileges.isVisible());
        assertEquals("Administrator rights are required.", text(modal, "#cleanPrivileges"));
        assertNotNull(modal.lookup("#cleanPrivilegesIcon"));
        assertFalse(descendantOf(privileges, modal.lookup("#cleanPreview")));
        assertFalse(descendantOf(privileges, modal.lookup("#cleanModalBody")));
        double[] edges = UiTestSupport.onFx(() -> {
            Bounds note = privileges.localToScene(privileges.getBoundsInLocal());
            Node cancel = modal.lookup("#cleanCancel");
            return new double[]{note.getMaxX(),
                    cancel.localToScene(cancel.getBoundsInLocal()).getMinX()};
        });
        assertTrue(edges[0] <= edges[1], "the note never overlaps Cancel");
        dismiss(robot, modal);
    }

    /** AC-10: the leaf card reserves its detail slot, so nothing moves when the probe answers. */
    @Test
    void leafCardHoldsItsHeightWhileLoading(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.dependency().withInstalledLeaves(LONG_LEAVES),
                FakeDiskUsagePort.standard());
        gateway.gateLeaves();
        open(robot, waitForEnabledClean(robot));
        Node modal = waitForShell(robot);
        applyCss(modal);

        Node card = modal.lookup("#cleanLeavesCard");
        assertReservedSlot(modal, true);
        double cardHeight = sceneHeight(card);
        double buttonTop = sceneTop(modal.lookup("#cleanReclaim"));

        gateway.releaseLeaves();
        waitForLeaves(modal);
        applyCss(modal);
        assertFalse(modal.lookup("#cleanLeavesStatus").isVisible());
        assertFalse(modal.lookup("#cleanLeavesStatus").isManaged());
        assertFalse(modal.lookup("#cleanLeavesSpinner").isVisible());
        assertFalse(toggle(modal, "#cleanLeavesToggle").isDisabled());
        String inline = text(modal, "#cleanLeavesList");
        assertFalse(inline.contains("more"), "no +N suffix survives: " + inline);
        assertTrue(modal.lookup("#cleanLeavesDisclosure").isVisible(),
                "trimmed names keep the disclosure available");

        assertTrue(Math.abs(sceneHeight(card) - cardHeight) <= 2,
                "card " + cardHeight + " → " + sceneHeight(card));
        assertTrue(Math.abs(sceneTop(modal.lookup("#cleanReclaim")) - buttonTop) <= 2,
                "the footer moved");
        dismiss(robot, modal);
    }

    /** The leaf disclosure opens every row inside the fixed three-row box, at one card height. */
    @Test
    void leafDisclosureShowsEveryRowInTheThreeRowBox(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.dependency().withInstalledLeaves(15),
                FakeDiskUsagePort.standard());
        atMinimumWindow(robot);
        Node modal = openWithLeaves(robot);

        Button disclosure = button(modal, "#cleanLeavesDisclosure");
        double height = sceneHeight(modal.lookup("#cleanLeavesCard"));
        double reclaim = sceneTop(modal.lookup("#cleanReclaim"));
        double left = sceneLeft(disclosure);
        assertEquals("Show All 15 Ports", disclosure.getText());
        assertFalse(modal.lookup("#cleanLeavesScroll").isManaged());
        assertEquals(7, text(modal, "#cleanLeavesList").split(" · ").length);
        assertEquals(sceneLeft(modal.lookup("#cleanBuildsDisclosure")), left, 0.5,
                "both disclosure links share the row indent");
        Node count = modal.lookup("#cleanLeavesCount");
        assertTrue(sceneTop(count) >= sceneTop(disclosure) + sceneHeight(disclosure) - 0.5,
                "the count line sits on its own row below the link");
        double cardRight = sceneLeft(modal.lookup("#cleanLeavesCard"))
                + sceneWidth(modal.lookup("#cleanLeavesCard"));
        assertTrue(left < cardRight - 100, "the link is not right-aligned: " + left
                + " vs " + cardRight);

        robot.interact(disclosure::fire);
        applyCss(modal);
        ScrollPane box = (ScrollPane) modal.lookup("#cleanLeavesScroll");
        assertTrue(box.isManaged());
        assertTrue(box.lookup(".scroll-bar:vertical").isVisible(), "every row lives in the box");
        assertEquals(15, ((javafx.scene.layout.VBox) modal.lookup("#cleanLeavesRows"))
                .getChildren().size());
        assertBoxRows(modal, "#cleanLeavesScroll", "#cleanLeafRow-0", 3);
        assertFalse(modal.lookup("#cleanLeavesList").isManaged());
        assertEquals("Show Less", disclosure.getText());
        assertEquals(left, sceneLeft(modal.lookup("#cleanLeafRow-0")), 0.5,
                "the link lines up with the first leaf name");
        assertEquals(height, sceneHeight(modal.lookup("#cleanLeavesCard")), 0.5,
                "the three-row box keeps the card height");
        assertEquals(reclaim, sceneTop(modal.lookup("#cleanReclaim")), 0.5,
                "Reclaim stays put when the box opens");

        robot.interact(disclosure::fire);
        applyCss(modal);
        assertTrue(modal.lookup("#cleanLeavesList").isManaged());
        assertFalse(modal.lookup("#cleanLeavesScroll").isManaged());
        assertEquals("Show All 15 Ports", disclosure.getText());
        assertEquals(height, sceneHeight(modal.lookup("#cleanLeavesCard")), 0.5);
        dismiss(robot, modal);
    }

    /** At 1000 × 680 the body fits: no page bar and the wheel cannot move the sheet. */
    @Test
    void cleanSheetBodyNeverScrollsAtTheMinimumWindow(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.dependency().withInstalledLeaves(15),
                FakeDiskUsagePort.withBuilds(5));
        atMinimumWindow(robot);
        Node modal = openWithLeaves(robot);
        robot.interact(() -> {
            button(modal, "#cleanBuildsDisclosure").fire();
            button(modal, "#cleanLeavesDisclosure").fire();
        });
        applyCss(modal);

        ScrollPane body = (ScrollPane) modal.lookup("#cleanModalBody");
        assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED, body.getVbarPolicy(),
                "the body only scrolls when it overflows");
        assertFalse(vbarVisible(body), "no page scrollbar");
        double summary = sceneTop(modal.lookup("#cleanSummary"));
        wheel(modal.lookup("#cleanSummary"), -120);
        wheel(modal.lookup("#cleanLeavesCard"), -120);
        applyCss(modal);
        assertEquals(summary, sceneTop(modal.lookup("#cleanSummary")), 0.5,
                "the wheel leaves the sheet in place");
        assertEquals(0.0, body.getVvalue(), 0.001);
        assertTrue(((ScrollPane) modal.lookup("#cleanBuildScroll"))
                .lookup(".scroll-bar:vertical").isVisible());
        assertTrue(((ScrollPane) modal.lookup("#cleanLeavesScroll"))
                .lookup(".scroll-bar:vertical").isVisible());
        double cardBottom = sceneTop(modal.lookup("#cleanModalCard"))
                + sceneHeight(modal.lookup("#cleanModalCard"));
        assertTrue(cardBottom <= stage.getScene().getHeight(), "the sheet fits: " + cardBottom);
        dismiss(robot, modal);
    }

    /** At the 560 px application minimum one outer bar appears and the third card is reachable. */
    @Test
    void cleanSheetBodyScrollsWhenTheWindowCannotHoldTheCards(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.dependency().withInstalledLeaves(15),
                FakeDiskUsagePort.withBuilds(5));
        atWindow(robot, 560);
        Node modal = openWithLeaves(robot);
        ScrollPane body = (ScrollPane) modal.lookup("#cleanModalBody");

        assertTrue(body.getVmax() > 0, "the body owns the overflow");
        assertTrue(vbarVisible(body), "exactly one outer bar appears");
        wheel(modal.lookup("#cleanSummary"), -120);
        applyCss(modal);
        assertTrue(body.getVvalue() > 0, "the wheel moves the body");

        robot.interact(() -> body.setVvalue(body.getVmax()));
        applyCss(modal);
        Node leaves = modal.lookup("#cleanLeavesCard");
        assertEquals(sceneTop(body) + sceneHeight(body),
                sceneTop(leaves) + sceneHeight(leaves), 1,
                "max scroll brings the whole leaves card inside the viewport");
        for (String id : List.of("#cleanCancel", "#cleanReclaim")) {
            assertTrue(button(modal, id).isVisible() && !button(modal, id).isDisabled(),
                    id + " stays usable");
        }
        dismiss(robot, modal);
    }

    /** Space and Enter operate the disclosure without flipping the card's checkbox. */
    @Test
    void disclosureKeyboardDoesNotFlipTheCardCheckbox(FxRobot robot) throws Exception {
        reopen(robot, FakePortsGateway.dependency().withInstalledLeaves(15),
                FakeDiskUsagePort.standard());
        atMinimumWindow(robot);
        Node modal = openWithLeaves(robot);

        Button disclosure = button(modal, "#cleanLeavesDisclosure");
        CheckBox leaves = toggle(modal, "#cleanLeavesToggle");
        UiTestSupport.onFx(() -> {
            disclosure.requestFocus();
            return true;
        });
        robot.push(KeyCode.ENTER);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(modal.lookup("#cleanLeavesScroll").isManaged(), "Enter opens the box");
        assertFalse(leaves.isSelected(), "the disclosure never flips the checkbox");

        robot.push(KeyCode.SPACE);
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(modal.lookup("#cleanLeavesScroll").isManaged(), "Space collapses");
        assertFalse(leaves.isSelected());
        dismiss(robot, modal);
    }

    /** AC-11: every size label follows the one precision rule (B/KB 0, MB 1, GB 2 decimals). */
    @Test
    void sizesUseOnePrecisionRule(FxRobot robot) throws Exception {
        Node modal = openWithLeaves(robot);

        Pattern small = Pattern.compile("^\\d+(\\.\\d)? (B|KB|MB)$");
        Pattern wide = Pattern.compile("^\\d+\\.\\d{2} (GB|TB)$");
        for (String id : List.of("#cleanSummaryTotal", "#cleanBuildsSize", "#cleanDistfilesSize",
                "#cleanLeavesSize", "#cleanBuildSize-0", "#cleanBuildSize-1")) {
            String value = text(modal, id);
            assertTrue(small.matcher(value).matches() || wide.matcher(value).matches(),
                    id + " = " + value);
        }
        dismiss(robot, modal);
    }

    /** AC-12: defaults follow the data; an empty section keeps its card and explains itself. */
    @Test
    void defaultsAndEmptySections(FxRobot robot) throws Exception {
        open(robot, waitForEnabledClean(robot));
        Node modal = waitForShell(robot);
        assertTrue(toggle(modal, "#cleanBuildsToggle").isSelected());
        assertTrue(toggle(modal, "#cleanDistfilesToggle").isSelected());
        assertFalse(toggle(modal, "#cleanLeavesToggle").isSelected());
        waitForLeaves(modal);
        assertFalse(toggle(modal, "#cleanLeavesToggle").isSelected(), "leaves stay off");
        dismiss(robot, modal);

        reopen(robot, FakeDiskUsagePort.noInactiveBuilds());
        robot.interact(() -> gateway.setLeaves(Set.of("libpng")));
        open(robot, waitForEnabledClean(robot));
        modal = waitForShell(robot);
        assertTrue(toggle(modal, "#cleanBuildsToggle").isDisabled());
        assertFalse(toggle(modal, "#cleanBuildsToggle").isSelected());
        assertTrue(modal.lookup("#cleanBuildsEmpty").isManaged());
        waitForLeaves(modal);
        assertEquals(ByteSizes.formatCompact(
                        FakeDiskUsagePort.DISTFILES + FakeDiskUsagePort.SOFTWARE.get("libpng")),
                text(modal, "#cleanSummaryTotal"));
        dismiss(robot, modal);

        reopen(robot, FakeDiskUsagePort.noDistfiles());
        open(robot, waitForEnabledClean(robot));
        modal = waitForShell(robot);
        assertTrue(toggle(modal, "#cleanDistfilesToggle").isDisabled());
        assertFalse(toggle(modal, "#cleanDistfilesToggle").isSelected());
        assertTrue(modal.lookup("#cleanDistfilesEmpty").isManaged());
        dismiss(robot, modal);
    }

    @Test
    void distfilesOnlyStillReclaimsOnceBecauseReclaimIsAtomic(FxRobot robot) throws Exception {
        Node modal = openWithLeaves(robot);

        robot.interact(() -> toggle(modal, "#cleanBuildsToggle").setSelected(false));
        robot.interact(button(modal, "#cleanReclaim")::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> hasChain(gateway, List.of(List.of("-N", "reclaim"))));
        synchronized (gateway.privilegedCommands) {
            assertTrue(gateway.privilegedCommands.stream()
                    .allMatch(chain -> chain.size() == 1), "never two reclaim runs");
        }
    }

    @Test
    void reclaimIncludesLeavesAndRunsAfterConfirmOnly(FxRobot robot) throws Exception {
        Node modal = openWithLeaves(robot);

        robot.interact(() -> toggle(modal, "#cleanLeavesToggle").setSelected(true));
        robot.interact(button(modal, "#cleanReclaim")::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> hasChain(gateway,
                List.of(List.of("-N", "reclaim"), List.of("-N", "uninstall", "leaves"))));
    }

    @Test
    void unresolvedLeafSizeIsHonestInsteadOfAPartialNumber(FxRobot robot) throws Exception {
        reopen(robot, FakeDiskUsagePort.withoutSoftwareSizes());
        robot.interact(() -> gateway.setLeaves(Set.of("aom", "libpng")));
        Node modal = openWithLeaves(robot);

        assertEquals("Size unknown", text(modal, "#cleanLeavesSize"));
        assertEquals("1 leaf port", text(modal, "#cleanLeavesCount"));
        robot.interact(() -> toggle(modal, "#cleanLeavesToggle").setSelected(true));
        assertEquals("3.40 GB", text(modal, "#cleanSummaryTotal"));
        assertEquals("Reclaim 3.40 GB", button(modal, "#cleanReclaim").getText(),
                "an unknown leaf size never enters the amount");
        assertFalse(button(modal, "#cleanReclaim").isDisabled());
        dismiss(robot, modal);
    }

    /** The four-row box and its disclosure keep one card height at 4, 5 and 12 builds. */
    @Test
    void buildsDisclosureKeepsTheCardHeightForFourFiveAndTwelve(FxRobot robot) throws Exception {
        double heightAtFour = 0;
        double heightAtFive = 0;
        double heightAtTwelve = 0;
        for (int count : new int[]{4, 5, 12}) {
            reopen(robot, FakeDiskUsagePort.withBuilds(count));
            atMinimumWindow(robot);
            robot.interact(() -> gateway.setLeaves(Set.of("libpng")));
            open(robot, waitForEnabledClean(robot));
            Node modal = waitForShell(robot);
            waitForLeaves(modal);

            Button disclosure = button(modal, "#cleanBuildsDisclosure");
            double collapsed = sceneHeight(modal.lookup("#cleanBuildsCard"));
            assertEquals(Math.min(count, 4), managedRows(modal, "#cleanBuildRows"));
            if (count == 4) {
                assertFalse(disclosure.isVisible(), "no disclosure without a hidden row");
                heightAtFour = collapsed;
                dismiss(robot, modal);
                continue;
            }
            assertEquals("Show All " + count + " Builds", disclosure.getText());
            assertTrue(disclosure.isVisible());
            if (count == 5) {
                heightAtFive = collapsed;
            } else {
                heightAtTwelve = collapsed;
            }

            robot.interact(disclosure::fire);
            applyCss(modal);
            assertEquals(count, managedRows(modal, "#cleanBuildRows"));
            assertTrue(((ScrollPane) modal.lookup("#cleanBuildScroll"))
                    .lookup(".scroll-bar:vertical").isVisible(), "the box scrolls");
            assertBoxRows(modal, "#cleanBuildScroll", "#cleanBuildItem-0", 4);
            assertEquals(collapsed, sceneHeight(modal.lookup("#cleanBuildsCard")), 0.5,
                    "expanded rows never change the card height");

            robot.interact(disclosure::fire);
            applyCss(modal);
            assertEquals(4, managedRows(modal, "#cleanBuildRows"));
            assertEquals("Show All " + count + " Builds", disclosure.getText());
            dismiss(robot, modal);
        }
        assertEquals(heightAtFour, heightAtFive, 0.5, "4 and 5 builds share one card height");
        assertEquals(heightAtFive, heightAtTwelve, 0.5, "5 and 12 builds share one card height");
    }

    /** Zero, failure and timeout all keep the card and its reserved slot in place (edge case 3). */
    @Test
    void leafProbeStatesStayInPlace(FxRobot robot) throws Exception {
        Button clean = waitForEnabledClean(robot);
        gateway.setLeaves(Set.of());
        open(robot, clean);
        Node modal = waitForShell(robot);
        waitForStatus(modal, "No unused leaf dependencies found.");
        assertReservedSlot(modal, false);
        dismiss(robot, modal);

        gateway.failLeaves(true);
        open(robot, clean);
        modal = waitForShell(robot);
        waitForStatus(modal, "Could not check leaf dependencies.");
        assertReservedSlot(modal, false);
        dismiss(robot, modal);

        gateway.failLeavesWithTimeout();
        open(robot, clean);
        modal = waitForShell(robot);
        waitForStatus(modal, "Leaf dependency check timed out.");
        assertReservedSlot(modal, false);
        dismiss(robot, modal);
    }

    @Test
    void unknownRequestedScopeKeepsTheCardWithoutARead(FxRobot robot) throws Exception {
        Button clean = waitForEnabledClean(robot);
        robot.interact(() -> context.state().requestedTotal().set(AppState.UNKNOWN_TOTAL));

        open(robot, clean);
        Node modal = waitForShell(robot);
        WaitForAsyncUtils.waitForFxEvents();

        assertTrue(modal.lookup("#cleanLeavesCard").isVisible());
        assertTrue(modal.lookup("#cleanLeavesCard").isManaged());
        assertFalse(modal.lookup("#cleanLeavesStatus").isManaged());
        assertTrue(toggle(modal, "#cleanLeavesToggle").isDisabled());
        assertEquals(0, gateway.leavesCallCount(),
                "an unknown requested scope must not read leaves");

        dismiss(robot, modal);
        assertEquals(0, gateway.leavesCallCount(), "closing the dialog must not read leaves");
    }

    /** Swaps the context and gates on a signal owned by the new fake before any lookup. */
    private void reopen(FxRobot robot, FakeDiskUsagePort replacement) throws Exception {
        reopen(robot, FakePortsGateway.dependency(), replacement);
    }

    private void reopen(FxRobot robot, FakePortsGateway replacementGateway,
                        FakeDiskUsagePort replacement) throws Exception {
        context = UiTestSupport.swap(robot, stage, context, home, UiTestSupport.MAIN_VIEW,
                replacementGateway, replacement);
        gateway = replacementGateway;
        diskUsage = replacement;
        WaitForAsyncUtils.waitForFxEvents();
        UiTestSupport.awaitNode(stage, "#portsTable");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> replacement.scanCount() > 0);
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** The card keeps its reserved slot; {@code spinner} is the loading phase, not a settled read. */
    private static void assertReservedSlot(Node modal, boolean spinner) {
        assertTrue(modal.lookup("#cleanLeavesCard").isVisible());
        assertTrue(modal.lookup("#cleanLeavesCard").isManaged());
        assertTrue(modal.lookup("#cleanLeavesStatus").isVisible());
        assertTrue(modal.lookup("#cleanLeavesStatus").isManaged());
        assertEquals(spinner, modal.lookup("#cleanLeavesSpinner").isVisible());
        assertFalse(modal.lookup("#cleanLeavesList").isManaged());
        assertFalse(modal.lookup("#cleanLeavesScroll").isManaged());
        assertFalse(modal.lookup("#cleanLeavesMeta").isManaged());
        assertFalse(modal.lookup("#cleanLeavesSize").isManaged());
        assertFalse(modal.lookup("#cleanLeavesCount").isManaged());
        assertTrue(toggle(modal, "#cleanLeavesToggle").isDisabled());
        assertFalse(toggle(modal, "#cleanLeavesToggle").isSelected());
    }

    /** The default verification window: 1000 × 680. */
    private void atMinimumWindow(FxRobot robot) {
        atWindow(robot, 680);
    }

    /** Sets the window the sheet is sized against; 560 is the application minimum height. */
    private void atWindow(FxRobot robot, double height) {
        robot.interact(() -> {
            stage.setWidth(1000);
            stage.setHeight(height);
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** One synthetic vertical wheel event that bubbles from {@code target} into the scroll skin. */
    private static void wheel(Node target, double deltaY) {
        UiTestSupport.onFx(() -> {
            target.fireEvent(new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0,
                    false, false, false, false, false, false,
                    0, deltaY, 0, deltaY,
                    ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                    ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null));
            return true;
        });
    }

    private static double sceneLeft(Node node) {
        return UiTestSupport.onFx(() -> node.localToScene(node.getBoundsInLocal()).getMinX());
    }

    private static double sceneWidth(Node node) {
        return UiTestSupport.onFx(() -> node.localToScene(node.getBoundsInLocal()).getWidth());
    }

    private static boolean vbarVisible(ScrollPane pane) {
        return UiTestSupport.onFx(() -> pane.getChildrenUnmodifiable().stream()
                .filter(ScrollBar.class::isInstance)
                .map(ScrollBar.class::cast)
                .anyMatch(bar -> bar.getOrientation() == Orientation.VERTICAL
                        && bar.isVisible()));
    }

    private static void assertBoxRows(Node modal, String boxId, String rowId, int rows) {
        double box = sceneHeight(modal.lookup(boxId));
        double row = sceneHeight(modal.lookup(rowId));
        assertTrue(box >= rows * row - 1 && box <= (rows + 0.5) * row + 1,
                boxId + " holds " + rows + " rows: box " + box + ", row " + row);
    }

    private static int managedRows(Node modal, String id) {
        javafx.scene.layout.VBox box = (javafx.scene.layout.VBox) modal.lookup(id);
        return (int) box.getChildren().stream().filter(Node::isManaged).count();
    }

    /** Opens the sheet and waits for the leaves probe: the common start of the content cases. */
    private Node openWithLeaves(FxRobot robot) throws Exception {
        open(robot, waitForEnabledClean(robot));
        Node modal = waitForShell(robot);
        waitForLeaves(modal);
        return modal;
    }

    private static Node waitForLeaves(Node modal) throws Exception {
        Node list = modal.lookup("#cleanLeavesList");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, list::isManaged);
        return modal.lookup("#cleanLeavesCard");
    }

    private static void waitForStatus(Node modal, String expected) throws Exception {
        Node status = modal.lookup("#cleanLeavesStatus");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> expected.equals(((Label) status).getText()));
    }

    private Button waitForEnabledClean(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () ->
                robot.lookup("#cleanButton").tryQuery().isPresent());
        Button clean = robot.lookup("#cleanButton").queryAs(Button.class);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> clean.getText().equals("Reclaim Space…") && !clean.isDisabled());
        return clean;
    }

    private static void open(FxRobot robot, Button clean) {
        robot.interact(() -> Platform.runLater(clean::fire));
    }

    private static void dismiss(FxRobot robot, Node modal) throws Exception {
        robot.interact(button(modal, "#cleanCancel")::fire);
        waitForClosed(robot);
    }

    private static Node waitForShell(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> shell(robot) != null);
        return shell(robot);
    }

    private static void waitForClosed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> shell(robot) == null);
    }

    private static Node shell(FxRobot robot) {
        return robot.lookup("#cleanModal").tryQuery().orElse(null);
    }

    /** One synthetic primary click on the node so the bubbling card handler runs exactly once. */
    private static void click(Node modal, String id) {
        UiTestSupport.onFx(() -> {
            Node node = modal.lookup(id);
            assertNotNull(node, id);
            node.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false,
                    false, true, null));
            return true;
        });
    }

    private static CheckBox toggle(Node modal, String id) {
        CheckBox toggle = (CheckBox) modal.lookup(id);
        assertNotNull(toggle, id);
        return toggle;
    }

    private static Button button(Node modal, String id) {
        Button button = (Button) modal.lookup(id);
        assertNotNull(button, id);
        return button;
    }

    private static String text(Node modal, String id) {
        Node node = modal.lookup(id);
        assertNotNull(node, id);
        return ((Label) node).getText();
    }

    private static void applyCss(Node modal) {
        UiTestSupport.onFx(() -> {
            modal.applyCss();
            if (modal instanceof Parent parent) {
                parent.layout();
            }
            return true;
        });
    }

    private static void assertFontSize(Node modal, String id, double expected) {
        double actual = UiTestSupport.onFx(() ->
                ((Labeled) modal.lookup(id)).getFont().getSize());
        assertEquals(expected, actual, 0.01, id);
    }

    private static String family(Node node) {
        return UiTestSupport.onFx(() -> ((Labeled) node).getFont().getFamily());
    }

    private static javafx.scene.paint.Paint fill(Label label) {
        return UiTestSupport.onFx(label::getTextFill);
    }

    private static double sceneTop(Node node) {
        return UiTestSupport.onFx(() -> node.localToScene(node.getBoundsInLocal()).getMinY());
    }

    private static double sceneHeight(Node node) {
        return UiTestSupport.onFx(() -> node.localToScene(node.getBoundsInLocal()).getHeight());
    }

    private static boolean descendantOf(Node node, Node ancestor) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (current == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static List<String> labelTexts(Node root) {
        List<String> texts = new ArrayList<>();
        collect(root, texts);
        return texts;
    }

    private static void collect(Node node, List<String> into) {
        if (node instanceof Label label && label.getText() != null) {
            into.add(label.getText());
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, into);
            }
        }
    }

    private static String cleanCss() throws IOException {
        String css = Files.readString(Path.of("src", "main", "resources", "com", "drfits",
                "ports", "portsgui", "styles", "app.css"), StandardCharsets.UTF_8);
        int start = css.indexOf("/* Clean sheet (#115)");
        int end = css.indexOf("/* Installed-row context menu rows. */");
        assertTrue(start >= 0 && end > start, "clean stylesheet block markers");
        return css.substring(start, end);
    }

    private static String rule(String css, String selector) {
        int start = css.indexOf(selector + " {");
        assertTrue(start >= 0, selector);
        return css.substring(start, css.indexOf('}', start));
    }

    private static boolean hasChain(FakePortsGateway gateway, List<List<String>> chain) {
        synchronized (gateway.privilegedCommands) {
            return gateway.privilegedCommands.stream().anyMatch(chain::equals);
        }
    }
}
