package com.drfits.ports.portsgui.ui.ports;

import atlantafx.base.theme.PrimerLight;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.ui.AppStylesheet;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.components.ModalHost;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import javafx.application.Application;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Update All confirmation (#118): named list, facts, checkbox modes, height and dismissal. */
@ExtendWith(ApplicationExtension.class)
class UpdateAllConfirmationDialogTest {

    private final I18n i18n = new I18n(Locale.ENGLISH);
    private final ModalRelay modals = new ModalRelay();
    private ModalHost host;

    @Start
    void start(Stage stage) {
        Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
        host = new ModalHost();
        Scene scene = new Scene(new StackPane(new Label("host"), host), 900, 700);
        AppStylesheet.install(scene);
        stage.setScene(scene);
        stage.show();
        modals.attach(host);
    }

    @Test
    void titleAndRowsFollowTheCount(FxRobot robot) {
        assertHeading(robot, 1, "1 Port Outdated");
        assertHeading(robot, 3, "3 Ports Outdated");
        assertHeading(robot, 4, "4 Ports Outdated");
        assertHeading(robot, 10, "10 Ports Outdated");
        assertHeading(robot, 12, "12 Ports Outdated");
    }

    @Test
    void disclosureExpandsEveryRowInsideTheSameBox(FxRobot robot) {
        mount(robot, ports(10), new AtomicReference<>());

        assertEquals(4, rowCount(), "collapsed shows four rows");
        assertEquals("Show All 10 Ports", toggle().getText());
        assertTrue(toggle().isVisible());
        layout(robot);
        assertChevron(Feather.CHEVRON_DOWN);

        robot.interact(() -> toggle().fire());
        layout(robot);

        assertEquals(10, rowCount());
        assertTrue(verticalListScrollbarVisible(), "the fixed box scrolls once expanded");
        assertEquals("Show Less", toggle().getText());
        assertChevron(Feather.CHEVRON_UP);

        robot.interact(() -> toggle().fire());
        layout(robot);

        assertEquals(4, rowCount());
        assertEquals("Show All 10 Ports", toggle().getText());
        assertFalse(verticalListScrollbarVisible(), "collapsed four rows fit the box");
        assertChevron(Feather.CHEVRON_DOWN);
    }

    @Test
    void cardHeightIsContentHeightAndDoesNotMoveOnExpansion(FxRobot robot) {
        mount(robot, ports(3), new AtomicReference<>());
        assertEquals(389, cardHeight(robot), 0.5);
        assertFalse(toggle().isVisible(), "no disclosure at four rows or fewer");
        close(robot);

        for (int count : List.of(10, 12)) {
            mount(robot, ports(count), new AtomicReference<>());
            double collapsed = cardHeight(robot);
            assertEquals(439, collapsed, 0.5);
            robot.interact(() -> toggle().fire());
            assertEquals(collapsed, cardHeight(robot), 0.5, "expansion keeps the card height");
            close(robot);
        }
    }

    @Test
    void checkboxSwapsTheIndexFactHelpAndPrimaryButNotTheTitle(FxRobot robot) {
        mount(robot, ports(3), new AtomicReference<>());

        assertEquals("Access", label("#updateAllFactAccess").getText());
        assertEquals("Administrator rights. macOS asks for the password in a system dialog.",
                label("#updateAllFactAccessValue").getText());
        assertEquals("Port index", label("#updateAllFactIndex").getText());
        assertEquals("Refreshed first, so the upgrade can cover more ports than shown.",
                label("#updateAllFactIndexValue").getText());
        assertEquals("Fetch archives and source files instead of upgrading them.",
                label("#updateAllHelp").getText());
        assertEquals("Update All", button("#updateAllConfirm").getText());

        robot.interact(() -> downloadOnly().setSelected(true));

        assertEquals("3 Ports Outdated", label("#updateAllModalTitle").getText(),
                "the title is count-aware in both modes");
        assertEquals("Not refreshed; downloads use the current index.",
                label("#updateAllFactIndexValue").getText());
        assertEquals("Fetch archives and source files to the local cache. Nothing is installed.",
                label("#updateAllHelp").getText());
        assertEquals("Download Updates", button("#updateAllConfirm").getText());

        robot.interact(() -> downloadOnly().setSelected(false));

        assertEquals("Refreshed first, so the upgrade can cover more ports than shown.",
                label("#updateAllFactIndexValue").getText());
        assertEquals("Update All", button("#updateAllConfirm").getText());
    }

    @Test
    void localeSwitchRefreshesTheOpenCard(FxRobot robot) {
        mount(robot, ports(10), new AtomicReference<>());

        robot.interact(() -> i18n.setLocale(Locale.GERMAN));

        assertEquals(i18n.t("dialog.updateAll.title.other", 10),
                label("#updateAllModalTitle").getText());
        assertEquals(i18n.t("dialog.updateAll.fact.index"),
                label("#updateAllFactIndex").getText());
        assertEquals(i18n.t("dialog.updateAll.help"), label("#updateAllHelp").getText());
        assertEquals(i18n.t("ports.updateAll"), button("#updateAllConfirm").getText());
        assertEquals(i18n.t("dialog.updateAll.showAll", 10), toggle().getText(),
                "the disclosure follows the locale too");
    }

    @Test
    void showsTheFooterAndMacOsOrder(FxRobot robot) {
        mount(robot, ports(3), new AtomicReference<>());

        CheckBox downloadOnly = downloadOnly();
        assertEquals("Download only", downloadOnly.getText());
        assertFalse(downloadOnly.isSelected(), "the historical upgrade path is the default");

        assertEquals(List.of("updateAllCancel", "updateAllConfirm"), footerOrder());
        Button cancel = button("#updateAllCancel");
        Button confirm = button("#updateAllConfirm");
        assertEquals("Cancel", cancel.getText());
        assertFalse(cancel.isDefaultButton(), "Cancel must not be the default action");
        assertFalse(cancel.getStyleClass().contains("accent"));
        assertEquals("Update All", confirm.getText());
        assertTrue(confirm.isDefaultButton(), "Return confirms the accent action");
        assertTrue(confirm.getStyleClass().contains("accent"), "one accent action");
    }

    @Test
    void uncheckedConfirmReportsUpdateAndUnmountsFirst(FxRobot robot) throws Exception {
        AtomicReference<UpdateAllConfirmationDialog.Mode> chosen = new AtomicReference<>();
        mount(robot, ports(2), chosen);

        robot.interact(() -> button("#updateAllConfirm").fire());
        awaitClosed(robot);

        assertEquals(UpdateAllConfirmationDialog.Mode.UPDATE, chosen.get());
        assertFalse(host.showing(), "the card is gone before the controller starts a command");
    }

    @Test
    void checkedConfirmReportsDownload(FxRobot robot) throws Exception {
        AtomicReference<UpdateAllConfirmationDialog.Mode> chosen = new AtomicReference<>();
        mount(robot, ports(2), chosen);

        robot.interact(() -> downloadOnly().setSelected(true));
        robot.interact(() -> button("#updateAllConfirm").fire());
        awaitClosed(robot);

        assertEquals(UpdateAllConfirmationDialog.Mode.DOWNLOAD, chosen.get());
    }

    @Test
    void cancelEscapeAndBackdropRunNothing(FxRobot robot) throws Exception {
        AtomicReference<UpdateAllConfirmationDialog.Mode> chosen = new AtomicReference<>();

        mount(robot, ports(2), chosen);
        robot.interact(() -> button("#updateAllCancel").fire());
        awaitClosed(robot);

        mount(robot, ports(2), chosen);
        fireEscape(robot);
        awaitClosed(robot);

        mount(robot, ports(2), chosen);
        Region backdrop = (Region) host.lookup("#updateAllModalBackdrop");
        robot.interact(() -> backdrop.fireEvent(press()));
        awaitClosed(robot);

        mount(robot, ports(2), chosen);
        assertNull(host.lookup("#updateAllModalClose"), "no corner close control remains");
        robot.interact(() -> button("#updateAllCancel").fire());
        awaitClosed(robot);

        assertNull(chosen.get(), "no dismissal path chooses an action");
        assertFalse(host.showing());
    }

    @Test
    void rejectedMountRunsNothing(FxRobot robot) {
        AtomicReference<UpdateAllConfirmationDialog.Mode> chosen = new AtomicReference<>();
        mount(robot, ports(2), chosen);
        mount(robot, ports(2), chosen);

        assertNull(chosen.get());
        assertTrue(host.showing(), "the first card stays mounted");
    }

    private void assertHeading(FxRobot robot, int count, String title) {
        mount(robot, ports(count), new AtomicReference<>());

        assertEquals(title, label("#updateAllModalTitle").getText());
        assertEquals(Math.min(count, 4), rowCount());
        assertEquals(count > 4, toggle().isVisible(), "disclosure only above four rows");
        assertEquals(count > 4 ? "Show All " + count + " Ports" : "", toggle().getText());
        assertEquals("port01", rowNames().get(0), "the list is sorted by name");
        assertEquals("1.0_0 → 1.1_0", label("#updateAllRow0Version").getText(),
                "the row names the installed and pending versions");
        close(robot);
    }

    @Test
    void expandedListTakesKeyboardFocusAndScrollsWhileCancelKeepsInitialFocus(FxRobot robot)
            throws Exception {
        mount(robot, ports(10), new AtomicReference<>());

        awaitFocus("updateAllCancel");
        layout(robot);
        ScrollPane scroll = (ScrollPane) onFx(() -> host.lookup("#updateAllListScroll"));
        assertFalse(onFx(scroll::isFocusTraversable), "collapsed rows are not a tab stop");
        Color unfocusedBorder = borderColor(scroll);

        robot.interact(() -> toggle().fire());
        assertTrue(onFx(scroll::isFocusTraversable), "expanded rows are reachable with Tab");

        fireKey(robot, button("#updateAllCancel"), KeyCode.TAB);
        fireKey(robot, button("#updateAllConfirm"), KeyCode.TAB);
        assertEquals("updateAllListScroll", focusId(), "Tab cycles into the viewport");
        layout(robot);

        assertNotEquals(unfocusedBorder, borderColor(scroll), "focus draws the ring");
        assertEquals(1.0, onFx(() -> scroll.getBorder().getStrokes().get(0)
                .getWidths().getTop()), "the ring keeps the 1 px box border");

        double before = onFx(scroll::getVvalue);
        fireKey(robot, scroll, KeyCode.PAGE_DOWN);
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(onFx(scroll::getVvalue) > before, "Page Down scrolls the rows");
    }

    private void mount(FxRobot robot, List<PortRow> ports,
                       AtomicReference<UpdateAllConfirmationDialog.Mode> chosen) {
        robot.interact(() -> UpdateAllConfirmationDialog.show(modals, i18n, ports,
                chosen::set));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static List<PortRow> ports(int count) {
        List<PortRow> list = new ArrayList<>(count);
        for (int index = 1; index <= count; index++) {
            list.add(new PortRow(new PortEntry(String.format("port%02d", index), "1.0_0", true),
                    "1.1_0"));
        }
        Collections.reverse(list);
        return list;
    }

    private int rowCount() {
        return onFx(() -> list().getChildren().size());
    }

    private List<String> rowNames() {
        return onFx(() -> list().getChildren().stream()
                .map(HBox.class::cast)
                .map(row -> ((Label) row.getChildren().get(0)).getText())
                .toList());
    }

    private void assertChevron(Feather expected) {
        onFx(() -> {
            FontIcon icon = (FontIcon) toggle().getGraphic();
            assertEquals(expected, icon.getIconCode());
            assertEquals(11, icon.getIconSize());
            assertTrue(icon.getStyleClass().contains("update-all-chevron"));
            return null;
        });
    }

    private Color borderColor(ScrollPane scroll) {
        return onFx(() -> (Color) scroll.getBorder().getStrokes().get(0).getTopStroke());
    }

    private void awaitFocus(String id) throws Exception {
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS,
                () -> id.equals(focusId()));
    }

    private String focusId() {
        return onFx(() -> {
            Node owner = host.getScene().getFocusOwner();
            return owner == null ? null : owner.getId();
        });
    }

    private VBox list() {
        return (VBox) host.lookup("#updateAllList");
    }

    private boolean verticalListScrollbarVisible() {
        return onFx(() -> {
            ScrollPane scroll = (ScrollPane) host.lookup("#updateAllListScroll");
            return scroll.lookupAll(".scroll-bar").stream()
                    .anyMatch(node -> node instanceof ScrollBar bar
                            && bar.getOrientation() == Orientation.VERTICAL && bar.isVisible());
        });
    }

    private double cardHeight(FxRobot robot) {
        layout(robot);
        return onFx(() -> ((Region) host.lookup("#updateAllModalCard")).getHeight());
    }

    private void layout(FxRobot robot) {
        robot.interact(() -> {
            Parent root = host.getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private Button toggle() {
        return (Button) host.lookup("#updateAllToggle");
    }

    private void close(FxRobot robot) {
        robot.interact(() -> button("#updateAllCancel").fire());
        try {
            awaitClosed(robot);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private void awaitClosed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, java.util.concurrent.TimeUnit.SECONDS,
                () -> !onFx(host::showing));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void fireEscape(FxRobot robot) {
        Node target = host.lookup("#updateAllCancel");
        robot.interact(() -> target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.ESCAPE, false, false, false, false)));
    }

    private void fireKey(FxRobot robot, Node target, KeyCode code) {
        robot.interact(() -> target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                code, false, false, false, false)));
    }

    private Label label(String selector) {
        return (Label) onFx(() -> host.lookup(selector));
    }

    private Button button(String selector) {
        return (Button) onFx(() -> host.lookup(selector));
    }

    private CheckBox downloadOnly() {
        return (CheckBox) onFx(() -> host.lookup("#updateAllDownloadOnly"));
    }

    private List<String> footerOrder() {
        return onFx(() -> ((Region) host.lookup("#updateAllModalFoot"))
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
    private static <T> T onFx(Callable<T> callable) {
        return WaitForAsyncUtils.waitForAsyncFx(5000, callable);
    }
}
