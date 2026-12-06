package com.drfits.ports.portsgui.ui.ports;

import atlantafx.base.theme.PrimerLight;
import com.drfits.ports.portsgui.core.MyAppsProfile;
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
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Import confirmation (#122): lead, stat strip, checkbox rows, chips, master and empty card. */
@ExtendWith(ApplicationExtension.class)
class MyAppsImportDialogTest {

    private static final List<String> MANY_VARIANTS = List.of(
            "+universal", "+docs", "+gcc14", "+legacy", "+nls",
            "+quic", "+sndfile", "+x11", "+threads", "+tests");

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
    void leadAndStatsShowTwelveFoundNineInstalledThreeToInstall(FxRobot robot) throws Exception {
        mount(robot, i18n, plan(12, 9), entries -> { });
        awaitLayout(robot);

        assertEquals("Choose the ports to install. Entries already installed are skipped.",
                label("#myAppsImportLead").getText());
        assertEquals("12", label("#myAppsImportFound").getText());
        assertEquals("9", label("#myAppsImportInstalled").getText());
        assertEquals("3", label("#myAppsImportToInstall").getText());
        assertEquals("found", label("#myAppsImportFoundLabel").getText());
        assertEquals("already installed", label("#myAppsImportInstalledLabel").getText());
        assertEquals("to install", label("#myAppsImportToInstallLabel").getText());
        assertEquals(15, label("#myAppsImportFound").getFont().getSize(), 0.5,
                "stat numbers are 15 px");
        assertTrue(label("#myAppsImportToInstall").getStyleClass().contains("import-stat-accent"),
                "only the to-install number is accent");
        assertFalse(label("#myAppsImportFound").getStyleClass().contains("import-stat-accent"));
    }

    @Test
    void selectAllCyclesNoneMixedAllAndNoneWithoutChangingItsLabel(FxRobot robot) throws Exception {
        mount(robot, i18n, plan(12, 9), entries -> { });
        awaitLayout(robot);

        CheckBox master = checkBox("#myAppsImportSelectAll");
        assertEquals("Install 3 ports", label("#myAppsImportListTitle").getText());
        assertEquals("Select All", master.getText());
        assertTrue(master.isSelected());
        assertFalse(master.isIndeterminate());
        assertFalse(button("#myAppsImportInstall").isDisable());

        robot.interact(() -> {
            checkBox("#importPort-port01").setSelected(false);
            checkBox("#importPort-port02").setSelected(false);
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(master.isIndeterminate(), "one of three checked is mixed");
        assertFalse(master.isSelected());
        assertEquals("Select All", master.getText(), "mixed state is the glyph only");
        assertFalse(button("#myAppsImportInstall").isDisable());

        robot.interact(() -> checkBox("#importPort-port03").setSelected(false));
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(master.isSelected());
        assertFalse(master.isIndeterminate());
        assertTrue(button("#myAppsImportInstall").isDisable(), "nothing ticked disables install");

        robot.interact(() -> master.fire());
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(master.isSelected());
        assertFalse(master.isIndeterminate());
        assertTrue(checkBox("#importPort-port01").isSelected());
        assertTrue(checkBox("#importPort-port02").isSelected());
        assertTrue(checkBox("#importPort-port03").isSelected());
        assertFalse(button("#myAppsImportInstall").isDisable());

        robot.interact(() -> master.fire());
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(master.isSelected());
        assertFalse(master.isIndeterminate());
        assertFalse(checkBox("#importPort-port01").isSelected());
        assertFalse(checkBox("#importPort-port02").isSelected());
        assertFalse(checkBox("#importPort-port03").isSelected());
        assertEquals("Select All", master.getText());
    }

    @Test
    void rowsAreCheckedMonoTwentySevenPixelsWithVariantChips(FxRobot robot) throws Exception {
        mount(robot, i18n, plan(12, 9), entries -> { });
        awaitLayout(robot);

        CheckBox box = checkBox("#importPort-port01");
        Label name = (Label) UiFx.onFx(() -> host.lookup("#importName-port01"));
        HBox chips = (HBox) UiFx.onFx(() -> host.lookup("#importChips-port01"));

        assertTrue(box.isSelected(), "every row is checked by default");
        assertEquals(27, box.getHeight(), 0.5, "the row control is 27 px");
        assertEquals(27, box.getPrefHeight(), 0.5);
        Region boxNode = (Region) UiFx.onFx(() -> box.lookup(".box"));
        assertEquals(13, boxNode.getWidth(), 0.5, "checkbox box is 13 px");
        assertEquals(13, boxNode.getHeight(), 0.5);

        assertEquals("port01", name.getText());
        assertTrue(name.getStyleClass().contains("mono"));
        assertTrue(name.getStyleClass().contains("import-name"));
        assertEquals(11.5, name.getFont().getSize(), 0.5);
        assertEquals(name.prefWidth(-1), name.getWidth(), 1.0, "the name keeps its width");

        assertEquals(MANY_VARIANTS, chips.getChildren().stream()
                .map(node -> ((Label) node).getText()).toList());
        Label chip = (Label) chips.getChildren().get(0);
        assertTrue(chip.getStyleClass().contains("mono"));
        assertTrue(chip.getStyleClass().contains("import-chip"));
        assertEquals(10.5, chip.getFont().getSize(), 0.5);
        assertEquals(17, chip.getHeight(), 0.5, "chips are 17 px tall");
        assertNotNull(chips.getClip(), "overflowing chips are clipped, not widened");
        assertTrue(chips.getWidth() < chips.prefWidth(-1) - 1,
                "long variant chips truncate inside the row");
        Label last = (Label) chips.getChildren().get(chips.getChildren().size() - 1);
        assertEquals(OverrunStyle.ELLIPSIS, last.getTextOverrun());
        assertTrue(last.getBoundsInParent().getMaxX() <= chips.getWidth() + 0.5,
                "chips ellipsize inside the box instead of being cut mid-glyph");
        assertTrue(box.getWidth() <= 460.5, "the row control stays inside the content width");
    }

    @Test
    void installDisablesWhenNothingIsTickedAndReturnsCheckedRowsInPlanOrder(FxRobot robot)
            throws Exception {
        AtomicReference<List<MyAppsProfile.Entry>> installed = new AtomicReference<>();
        mount(robot, i18n, plan(12, 9), entries -> {
            assertFalse(host.showing(), "the card unmounts before the progress window opens");
            installed.set(entries);
        });
        awaitLayout(robot);

        assertEquals(List.of("myAppsImportCancel", "myAppsImportInstall"), footerOrder());
        Button cancel = button("#myAppsImportCancel");
        Button install = button("#myAppsImportInstall");
        assertEquals("Cancel", cancel.getText());
        assertFalse(cancel.isDefaultButton(), "Cancel must not be the default action");
        assertFalse(cancel.getStyleClass().contains("accent"));
        assertEquals("Install Selected", install.getText());
        assertTrue(install.isDefaultButton());
        assertTrue(install.getStyleClass().contains("accent"));
        assertFalse(install.isDisable());

        robot.interact(() -> {
            checkBox("#importPort-port01").setSelected(false);
            checkBox("#importPort-port02").setSelected(false);
            checkBox("#importPort-port03").setSelected(false);
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(install.isDisable(), "empty selection keeps the verb present but disabled");

        robot.interact(() -> {
            checkBox("#importPort-port02").setSelected(true);
            checkBox("#importPort-port01").setSelected(true);
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(install.isDisable(), "the first tick re-enables the verb");

        robot.interact(install::fire);
        awaitClosed(robot);

        assertEquals(List.of("port01", "port02"), installed.get().stream()
                .map(MyAppsProfile.Entry::name).toList(), "checked rows return in plan order");
    }

    @Test
    void emptyCardShowsNothingToImportWithOneNeutralClose(FxRobot robot) throws Exception {
        AtomicReference<List<MyAppsProfile.Entry>> installed = new AtomicReference<>();
        mount(robot, i18n, plan(12, 12), installed::set);
        awaitLayout(robot);
        awaitFocus("myAppsImportClose");

        assertEquals("Nothing to Import", label("#myAppsImportDialogTitle").getText());
        assertEquals("Every port in this list is already installed.",
                label("#myAppsImportLead").getText());
        assertEquals("12", label("#myAppsImportFound").getText());
        assertEquals("12", label("#myAppsImportInstalled").getText());
        assertEquals("0", label("#myAppsImportToInstall").getText());
        assertEquals("No command runs. Close this sheet or pick a different list from the My Apps "
                + "card.", label("#myAppsImportNote").getText());
        assertNull(UiFx.onFx(() -> host.lookup("#myAppsImportInstall")),
                "the empty card has no accent verb");
        assertNull(UiFx.onFx(() -> host.lookup("#myAppsImportSelectAll")), "no master checkbox");
        assertNull(UiFx.onFx(() -> host.lookup("#myAppsImportScroll")), "no list");

        assertEquals(List.of("myAppsImportClose"), footerOrder());
        Button close = button("#myAppsImportClose");
        assertEquals("Close", close.getText());
        assertFalse(close.getStyleClass().contains("accent"));
        assertTrue(close.isDefaultButton(), "Return dismisses the empty card");

        robot.interact(close::fire);
        awaitClosed(robot);
        assertNull(installed.get());
    }

    @Test
    void germanCopyAppliesWhenTheLocaleChangesBeforeMount(FxRobot robot) throws Exception {
        I18n german = new I18n(Locale.ENGLISH);
        german.setLocale(Locale.GERMAN);
        mount(robot, german, plan(12, 9), entries -> { });
        awaitLayout(robot);

        assertEquals("Meine-Apps-Liste importieren",
                label("#myAppsImportDialogTitle").getText());
        assertEquals("Wähle die zu installierenden Ports. Bereits installierte Einträge werden "
                + "übersprungen.", label("#myAppsImportLead").getText());
        assertEquals("gefunden", label("#myAppsImportFoundLabel").getText());
        assertEquals("bereits installiert", label("#myAppsImportInstalledLabel").getText());
        assertEquals("zu installieren", label("#myAppsImportToInstallLabel").getText());
        assertEquals("3 Ports installieren", label("#myAppsImportListTitle").getText());
        assertEquals("Alle auswählen", checkBox("#myAppsImportSelectAll").getText());
        assertEquals("Auswahl installieren", button("#myAppsImportInstall").getText());
    }

    @Test
    void rowNameTogglesTheCheckboxAndExposesTheEntryLine(FxRobot robot) throws Exception {
        mount(robot, i18n, plan(12, 9), entries -> { });
        awaitLayout(robot);

        CheckBox box = checkBox("#importPort-port02");
        assertEquals("port02 +credential_osxkeychain", box.getAccessibleText(),
                "the checkbox announces the visible row text");
        assertTrue(box.isSelected());

        robot.clickOn(label("#importName-port02"));
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(box.isSelected(), "clicking the row name toggles the checkbox");

        robot.clickOn(label("#importName-port02"));
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(box.isSelected(), "the second click toggles it back");
    }

    @Test
    void cancelEscapeAndBackdropRunNothing(FxRobot robot) throws Exception {
        AtomicReference<List<MyAppsProfile.Entry>> installed = new AtomicReference<>();

        mount(robot, i18n, plan(12, 9), installed::set);
        awaitLayout(robot);
        awaitFocus("myAppsImportCancel");
        robot.interact(() -> button("#myAppsImportCancel").fire());
        awaitClosed(robot);

        mount(robot, i18n, plan(12, 9), installed::set);
        awaitLayout(robot);
        fireEscape(robot, "#myAppsImportCancel");
        awaitClosed(robot);

        mount(robot, i18n, plan(12, 9), installed::set);
        awaitLayout(robot);
        Region backdrop = (Region) UiFx.onFx(() -> host.lookup("#myAppsImportDialogBackdrop"));
        robot.interact(() -> backdrop.fireEvent(press()));
        awaitClosed(robot);

        assertNull(installed.get(), "no dismissal path installs anything");
        assertFalse(host.showing());
    }

    @Test
    void listIsTwoHundredFortyPixelsWithMoreThanNineRowsAndNoHorizontalBar(FxRobot robot)
            throws Exception {
        mount(robot, i18n, plan(12, 0), entries -> { });
        awaitLayout(robot);

        ScrollPane scroll = (ScrollPane) UiFx.onFx(() -> host.lookup("#myAppsImportScroll"));
        assertEquals(240, scroll.getPrefViewportHeight(), 0.5);
        assertEquals(240, scroll.getMaxHeight(), 0.5);
        assertEquals(240, scroll.getHeight(), 0.5, "the fixed list keeps 240 px");
        assertTrue(verticalListScrollbarVisible(), "twelve rows overflow the fixed list");
        assertFalse(horizontalListScrollbarVisible(), "no horizontal bar in the list");
        Region card = (Region) UiFx.onFx(() -> host.lookup("#myAppsImportDialogCard"));
        assertTrue(card.getWidth() >= 520, "the shared card width is unchanged");
        CheckBox row = checkBox("#importPort-port01");
        assertTrue(row.getWidth() <= card.getWidth() - 48, "rows stay inside the card padding");
    }

    private void mount(FxRobot robot, I18n messages, MyAppsProfile.Plan plan,
                       Consumer<List<MyAppsProfile.Entry>> onInstall) {
        robot.interact(() -> MyAppsImportDialog.show(modals, messages, plan, onInstall));
        WaitForAsyncUtils.waitForFxEvents();
    }

    /** Twelve entries; the first three are installable unless {@code installedCount} covers them. */
    private static MyAppsProfile.Plan plan(int total, int installedCount) {
        List<MyAppsProfile.Entry> entries = new ArrayList<>();
        for (int index = 1; index <= total; index++) {
            String name = String.format("port%02d", index);
            List<String> variants = index == 1 ? MANY_VARIANTS
                    : index == 2 ? List.of("+credential_osxkeychain") : List.of();
            entries.add(new MyAppsProfile.Entry(name, variants));
        }
        List<String> installed = new ArrayList<>();
        for (int index = total - installedCount + 1; index <= total; index++) {
            installed.add(String.format("port%02d", index));
        }
        return MyAppsProfile.plan(entries, installed);
    }

    private void awaitLayout(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> host.lookup("#myAppsImportDialogCard") != null
                        && host.lookup("#myAppsImportDialogCard").getLayoutBounds().getWidth() > 0);
        robot.interact(() -> {
            Parent root = host.getScene().getRoot();
            root.applyCss();
            root.layout();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void awaitFocus(String id) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> id.equals(UiFx.onFx(() -> {
            Node owner = host.getScene().getFocusOwner();
            return owner == null ? null : owner.getId();
        })));
    }

    private void awaitClosed(FxRobot robot) throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !UiFx.onFx(host::showing));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void fireEscape(FxRobot robot, String selector) {
        Node target = UiFx.onFx(() -> host.lookup(selector));
        robot.interact(() -> target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.ESCAPE, false, false, false, false)));
    }

    private boolean verticalListScrollbarVisible() {
        return UiFx.onFx(() -> {
            ScrollPane scroll = (ScrollPane) host.lookup("#myAppsImportScroll");
            return scroll.lookupAll(".scroll-bar").stream()
                    .anyMatch(node -> node instanceof ScrollBar bar
                            && bar.getOrientation() == Orientation.VERTICAL && bar.isVisible());
        });
    }

    private boolean horizontalListScrollbarVisible() {
        return UiFx.onFx(() -> {
            ScrollPane scroll = (ScrollPane) host.lookup("#myAppsImportScroll");
            return scroll.lookupAll(".scroll-bar").stream()
                    .anyMatch(node -> node instanceof ScrollBar bar
                            && bar.getOrientation() == Orientation.HORIZONTAL && bar.isVisible());
        });
    }

    private Label label(String selector) {
        return (Label) UiFx.onFx(() -> host.lookup(selector));
    }

    private Button button(String selector) {
        return (Button) UiFx.onFx(() -> host.lookup(selector));
    }

    private CheckBox checkBox(String selector) {
        return (CheckBox) UiFx.onFx(() -> host.lookup(selector));
    }

    private List<String> footerOrder() {
        return UiFx.onFx(() -> ((Region) host.lookup("#myAppsImportDialogFoot"))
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
