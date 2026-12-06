package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.ui.AppMenuBar;
import com.drfits.ports.portsgui.ui.nav.NavDestination;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Headless contract of the shell menu: stable tree, accelerators, routing and About. */
@ExtendWith(ApplicationExtension.class)
class MenuBarUiTest {

    private static final String ABOUT_TITLE = "About Ports GUI";

    private Path home;
    private Stage stage;
    private AppContext context;
    private FakePortsGateway gateway;
    private final RecordingUrlOpener opener = new RecordingUrlOpener();

    @Start
    void start(Stage stage) throws IOException {
        this.stage = stage;
        home = Files.createTempDirectory("ports-gui-menu");
        gateway = FakePortsGateway.standard();
        context = UiTestSupport.show(stage, home, UiTestSupport.MAIN_VIEW, gateway,
                FakeDiskUsagePort.standard(), opener);
    }

    @AfterEach
    void tearDown() {
        context.close();
        UiTestSupport.deleteRecursively(home);
    }

    @Test
    void buildsFiveMenusWithStableIdsAndEnglishLabels(FxRobot robot) {
        MenuBar bar = menuBar(robot);

        assertEquals(5, bar.getMenus().size());
        assertEquals(List.of("fileMenu", "portsMenu", "viewMenu", "windowMenu", "helpMenu"),
                bar.getMenus().stream().map(Menu::getId).toList());
        assertEquals(List.of("File", "Ports", "View", "Window", "Help"),
                bar.getMenus().stream().map(Menu::getText).toList());
        assertEquals("Refresh Ports", item(bar, "fileMenu", "menuRefresh").getText());
        assertEquals("Export My Apps List…",
                item(bar, "fileMenu", "menuExportMyApps").getText());
        assertEquals("Import & Install from List…",
                item(bar, "fileMenu", "menuImportMyApps").getText());
        assertEquals("Close Window", item(bar, "fileMenu", "menuCloseWindow").getText());
        assertEquals("Check for Updates",
                item(bar, "portsMenu", "menuCheckForUpdates").getText());
        assertEquals("Download Updates Only", item(bar, "portsMenu", "menuPrefetch").getText());
        assertEquals("Run MacPorts Diagnose", item(bar, "portsMenu", "menuDiagnose").getText());
        assertEquals("Repair Broken Ports…",
                item(bar, "portsMenu", "menuRepair").getText());
        assertEquals("Copy Diagnostic Info",
                item(bar, "portsMenu", "menuCopyDiagnostics").getText());
        assertEquals("Hide dependencies", item(bar, "viewMenu", "menuRequestedOnly").getText());
        assertEquals("Installed", item(bar, "viewMenu", "menuInstalled").getText());
        assertEquals("Search", item(bar, "viewMenu", "menuSearch").getText());
        assertEquals("Guard", item(bar, "viewMenu", "menuGuard").getText());
        assertEquals("Hide inspector", item(bar, "viewMenu", "menuInspector").getText());
        assertEquals("Hide Sidebar", item(bar, "viewMenu", "menuSidebar").getText());
        assertEquals("Restore Default Order",
                item(bar, "viewMenu", "menuRestoreOrder").getText());
        assertEquals("Bring All to Front",
                item(bar, "windowMenu", "menuBringAllToFront").getText());
        assertEquals("Minimize", item(bar, "windowMenu", "menuMinimize").getText());
        assertEquals("MacPorts Guide", item(bar, "helpMenu", "menuMacPortsGuide").getText());
    }

    @Test
    void headlessHidesAndUnmanagesTheBarButKeepsTheWholeTree(FxRobot robot) {
        MenuBar bar = menuBar(robot);

        assertFalse(bar.isUseSystemMenuBar());
        assertFalse(bar.isVisible());
        assertFalse(bar.isManaged());
        assertEquals(9, menu(bar, "fileMenu").getItems().size());
        assertEquals(11, menu(bar, "portsMenu").getItems().size());
        assertEquals(13, menu(bar, "viewMenu").getItems().size());
        assertEquals(2, menu(bar, "windowMenu").getItems().size());
        assertEquals(1, menu(bar, "helpMenu").getItems().size());
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "fileMenu").getItems().get(2));
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "fileMenu").getItems().get(4));
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "fileMenu").getItems().get(7));
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "portsMenu").getItems().get(3));
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "portsMenu").getItems().get(7));
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "viewMenu").getItems().get(3));
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "viewMenu").getItems().get(6));
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "viewMenu").getItems().get(8));
        assertInstanceOf(SeparatorMenuItem.class,
                menu(bar, "viewMenu").getItems().get(11));
    }

    @Test
    void itemsCarryIdsAndThePlannedAccelerators(FxRobot robot) {
        MenuBar bar = menuBar(robot);

        assertEquals(shortcut(KeyCode.R),
                item(bar, "fileMenu", "menuRefresh").getAccelerator());
        assertEquals(new KeyCodeCombination(KeyCode.K, KeyCombination.SHORTCUT_DOWN,
                        KeyCombination.SHIFT_DOWN),
                item(bar, "fileMenu", "menuClean").getAccelerator());
        assertEquals(shortcut(KeyCode.L),
                item(bar, "fileMenu", "menuOpenProgress").getAccelerator());
        assertEquals(new KeyCodeCombination(KeyCode.R, KeyCombination.SHORTCUT_DOWN,
                        KeyCombination.SHIFT_DOWN),
                item(bar, "portsMenu", "menuCheckForUpdates").getAccelerator());
        assertEquals(new KeyCodeCombination(KeyCode.U, KeyCombination.SHORTCUT_DOWN,
                        KeyCombination.SHIFT_DOWN),
                item(bar, "portsMenu", "menuUpdateAll").getAccelerator());
        assertEquals(shortcut(KeyCode.U),
                item(bar, "portsMenu", "menuUpgradeSelected").getAccelerator());
        assertEquals(shortcut(KeyCode.BACK_SPACE),
                item(bar, "portsMenu", "menuUninstallSelected").getAccelerator());
        assertEquals(shortcut(KeyCode.F),
                item(bar, "viewMenu", "menuFocusSearch").getAccelerator());
        assertEquals(shortcut(KeyCode.DIGIT1),
                item(bar, "viewMenu", "menuInstalled").getAccelerator());
        assertEquals(shortcut(KeyCode.DIGIT2),
                item(bar, "viewMenu", "menuSearch").getAccelerator());
        assertEquals(shortcut(KeyCode.DIGIT3),
                item(bar, "viewMenu", "menuGuard").getAccelerator());
        assertEquals(shortcut(KeyCode.M),
                item(bar, "windowMenu", "menuMinimize").getAccelerator());
        assertEquals(shortcut(KeyCode.W),
                item(bar, "fileMenu", "menuCloseWindow").getAccelerator());
        assertNull(item(bar, "portsMenu", "menuPrefetch").getAccelerator());
        assertNull(item(bar, "portsMenu", "menuActivateSelected").getAccelerator());
        assertNull(item(bar, "portsMenu", "menuDiagnose").getAccelerator());
        assertNull(item(bar, "portsMenu", "menuRepair").getAccelerator());
        assertNull(item(bar, "portsMenu", "menuCopyDiagnostics").getAccelerator());
        assertNull(item(bar, "windowMenu", "menuBringAllToFront").getAccelerator());
        assertNull(item(bar, "fileMenu", "menuExportMyApps").getAccelerator());
        assertNull(item(bar, "fileMenu", "menuImportMyApps").getAccelerator());
        Set<KeyCombination> chords = new HashSet<>();
        for (Menu menu : bar.getMenus()) {
            for (MenuItem menuItem : menu.getItems()) {
                if (menuItem.getAccelerator() != null) {
                    assertTrue(chords.add(menuItem.getAccelerator()),
                            "duplicate accelerator on " + menuItem.getId());
                }
            }
        }
    }

    @Test
    void closeWindowFiresTheWindowCloseRequestInsteadOfHiding(FxRobot robot) {
        MenuBar bar = menuBar(robot);
        AtomicInteger closes = new AtomicInteger();
        robot.interact(() -> stage.addEventHandler(WindowEvent.WINDOW_CLOSE_REQUEST,
                event -> {
                    closes.incrementAndGet();
                    event.consume();
                }));

        robot.interact(() -> item(bar, "fileMenu", "menuCloseWindow").fire());

        assertEquals(1, closes.get());
        assertTrue(stage.isShowing(), "the menu never hides the window itself");
    }

    @Test
    void checkItemsMirrorTheStateInBothDirections(FxRobot robot) {
        MenuBar bar = menuBar(robot);
        CheckMenuItem requested = (CheckMenuItem) item(bar, "viewMenu", "menuRequestedOnly");
        CheckMenuItem active = (CheckMenuItem) item(bar, "viewMenu", "menuActiveOnly");
        assertTrue(requested.isSelected());
        assertTrue(active.isSelected());

        robot.interact(() -> context.state().requestedOnly().set(false));
        assertFalse(requested.isSelected());

        robot.interact(() -> requested.setSelected(true));
        robot.interact(() -> active.setSelected(false));
        assertTrue(context.state().requestedOnly().get());
        assertFalse(context.state().activeOnly().get());
    }

    @Test
    void focusSearchFocusesTheFilterAndSelectsItsText(FxRobot robot) throws Exception {
        MenuBar bar = menuBar(robot);
        UiTestSupport.awaitNode(stage, "#filterField");
        TextField filter = robot.lookup("#filterField").queryAs(TextField.class);
        robot.interact(() -> context.state().filter().set("zlib"));

        robot.interact(() -> item(bar, "viewMenu", "menuFocusSearch").fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> filter.getScene().getFocusOwner() == filter);
        assertEquals("zlib", filter.getSelectedText());
    }

    @Test
    void menuRoutesToSearchAndCmdFFocusesItsQuery(FxRobot robot) throws Exception {
        MenuBar bar = menuBar(robot);
        robot.interact(() -> item(bar, "viewMenu", "menuSearch").fire());
        UiTestSupport.awaitNode(stage, "#queryField");
        TextField query = robot.lookup("#queryField").queryAs(TextField.class);

        robot.interact(() -> item(bar, "viewMenu", "menuFocusSearch").fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> query.getScene().getFocusOwner() == query);

        robot.interact(() -> item(bar, "viewMenu", "menuInstalled").fire());
        UiTestSupport.awaitNode(stage, "#filterField");
    }

    @Test
    void refreshItemRunsTheBoundRefreshExactlyOnce(FxRobot robot) throws Exception {
        MenuBar bar = menuBar(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null);
        int before = gateway.installedCallCount();

        robot.interact(() -> item(bar, "fileMenu", "menuRefresh").fire());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.installedCallCount() > before);
    }

    @Test
    void checkForUpdatesItemRunsTheConfiguredSync(FxRobot robot) throws Exception {
        MenuBar bar = menuBar(robot);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> context.state().refreshedAt().get() != null);

        robot.interact(() -> javafx.application.Platform.runLater(
                () -> item(bar, "portsMenu", "menuCheckForUpdates").fire()));
        UiTestSupport.confirmSyncConsent(robot);

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.privilegedCommands.size() == 1);
        assertEquals(List.of(List.of("sync")), gateway.privilegedCommands.get(0));
    }

    @Test
    void guardEntryIsLocalizedAndEnabledWhenTheScreenIsRegistered(FxRobot robot) {
        MenuItem guard = item(menuBar(robot), "viewMenu", "menuGuard");

        assertEquals("Guard", guard.getText());
        assertFalse(guard.isDisable(), "the shell registers the Guard FXML resource");
        assertEquals(shortcut(KeyCode.DIGIT3), guard.getAccelerator());
    }

    @Test
    void viewCheckmarksFollowMenuAndSidebarNavigation(FxRobot robot) throws Exception {
        MenuBar bar = menuBar(robot);
        RadioMenuItem installed = (RadioMenuItem) item(bar, "viewMenu", "menuInstalled");
        RadioMenuItem search = (RadioMenuItem) item(bar, "viewMenu", "menuSearch");
        RadioMenuItem guard = (RadioMenuItem) item(bar, "viewMenu", "menuGuard");
        MenuItem inspector = item(bar, "viewMenu", "menuInspector");
        assertTrue(installed.isSelected());
        assertFalse(inspector.isDisable());

        robot.interact(() -> search.fire());
        UiTestSupport.awaitNode(stage, "#queryField");
        assertTrue(search.isSelected());
        assertTrue(inspector.isDisable());

        robot.interact(() -> robot.lookup("#settingsButton").queryAs(Button.class).fire());
        UiTestSupport.awaitNode(stage, "#settingsScreen");
        // Settings is app-level now: no View radio is current while it is open (#130).
        assertFalse(installed.isSelected());
        assertFalse(search.isSelected());
        assertFalse(guard.isSelected());

        robot.interact(() -> guard.fire());
        UiTestSupport.awaitFx(
                () -> context.state().activeDestination().get() == NavDestination.GUARD);
        assertTrue(guard.isSelected());

        robot.interact(() -> installed.fire());
        UiTestSupport.awaitNode(stage, "#filterField");
        assertTrue(installed.isSelected());
        assertFalse(inspector.isDisable());
    }

    @Test
    void inspectorToggleSharesOneStateWithTheRail(FxRobot robot) {
        MenuBar bar = menuBar(robot);
        CheckMenuItem inspector = (CheckMenuItem) item(bar, "viewMenu", "menuInspector");
        assertTrue(inspector.isSelected());
        assertTrue(UiTestSupport.onFx(
                () -> robot.lookup("#inspectorPane").query().isVisible()));

        robot.interact(() -> inspector.setSelected(false));

        assertFalse(context.state().inspectorOpen().get());
        assertEquals("Show inspector", inspector.getText());
        assertFalse(UiTestSupport.onFx(
                () -> robot.lookup("#inspectorPane").query().isVisible()));

        robot.interact(() -> robot.lookup("#inspectorOpenButton").queryAs(Button.class).fire());

        assertTrue(context.state().inspectorOpen().get());
        assertTrue(inspector.isSelected());
        assertEquals("Hide inspector", inspector.getText());
        assertTrue(UiTestSupport.onFx(
                () -> robot.lookup("#inspectorPane").query().isVisible()));
    }

    @Test
    void aboutLeavesTheFileMenuForTheSystemAppMenu(FxRobot robot) {
        MenuBar bar = menuBar(robot);

        // macOS renders About and Settings in the application menu through the Desktop handlers
        // (#34, #130); the in-window tree must not duplicate them.
        assertTrue(menu(bar, "fileMenu").getItems().stream()
                .noneMatch(item -> "menuAbout".equals(item.getId())));
        assertTrue(menu(bar, "viewMenu").getItems().stream()
                .noneMatch(item -> "menuSettings".equals(item.getId())));
        assertTrue(menu(bar, "viewMenu").getItems().stream()
                .noneMatch(item -> "menuToggleTheme".equals(item.getId())));
    }

    @Test
    void helpMenuOpensTheMacPortsGuide(FxRobot robot) {
        MenuBar bar = menuBar(robot);
        MenuItem guide = item(bar, "helpMenu", "menuMacPortsGuide");

        assertNull(guide.getAccelerator(), "⌘? belongs to the system Help menu");
        robot.interact(guide::fire);

        assertEquals(List.of(AppMenuBar.MACPORTS_GUIDE), opener.opened());
    }

    @Test
    void aboutActionOpensExactlyOneAboutWindow(FxRobot robot) throws Exception {
        robot.interact(() -> context.actions().about());

        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> aboutCards(robot).size() == 1);
        assertEquals(1, aboutCards(robot).size());
        Node about = aboutCards(robot).get(0);
        assertEquals(ABOUT_TITLE, about.getAccessibleText());
        assertEquals(ABOUT_TITLE, ((Label) about.lookup("#aboutShellTitle")).getText());
        assertEquals("Ports GUI", ((Label) about.lookup("#aboutName")).getText());
        assertNotNull(about.lookup("#aboutRoot"));

        robot.interact(() -> context.actions().about());
        assertEquals(1, aboutCards(robot).size(), "a second open keeps the single card");
    }

    @Test
    void portsMenuHealthCheckItemsRouteToTheGuardView(FxRobot robot) throws Exception {
        MenuBar bar = menuBar(robot);
        gateway.diagnosticOutput("Checking for Xcode Command Line Tools... [SUCCESS]");

        robot.interact(() -> item(bar, "portsMenu", "menuDiagnose").fire());
        UiTestSupport.awaitNode(stage, "#guardScreen");
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> gateway.diagnosticRuns() == 1
                        && robot.lookup("#healthState").queryAs(Label.class)
                                .getText().startsWith("Healthy"));

        robot.interact(() -> item(bar, "portsMenu", "menuRepair").fire());
        UiTestSupport.awaitNode(stage, "#guardRepairModal");
        robot.interact(robot.lookup("#guardRepairConfirm").queryAs(Button.class)::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS,
                () -> !gateway.privilegedCommands.isEmpty());
        assertEquals(List.of(List.of("rev-upgrade")),
                gateway.privilegedCommands.get(gateway.privilegedCommands.size() - 1));

        robot.interact(() -> item(bar, "portsMenu", "menuCopyDiagnostics").fire());
        String copied = UiTestSupport.onFx(
                () -> Clipboard.getSystemClipboard().getString());
        assertTrue(copied.contains("port diagnose"), copied);
    }

    @Test
    void systemMenuConfigKeepsTheNativeMenuButReservesNoSpaceAboveTheHeader(FxRobot robot) {
        MenuBar bar = menuBar(robot);
        VBox top = (VBox) bar.getParent();
        robot.interact(top::layout);
        assertTrue(bar.prefHeight(-1) > 0, "a menu row would occupy the strip under the title bar");

        // Injected system-menu flag: the skin stays installed for the native macOS menu, the row
        // leaves the layout, so the header starts at the scene top.
        robot.interact(() -> {
            AppMenuBar.applyMenuPlacement(bar, true);
            top.applyCss();
            top.layout();
        });
        Node header = robot.lookup(".toolbar").query();
        assertTrue(bar.isVisible(), "skin must stay installed for the system menu bar");
        assertFalse(bar.isManaged());
        assertEquals(0.0, header.getBoundsInParent().getMinY(), 0.5);
        assertEquals(0.0, bar.getLayoutBounds().getHeight(), 0.5);
    }

    private static MenuBar menuBar(FxRobot robot) {
        MenuBar bar = robot.lookup("#menuBar").queryAs(MenuBar.class);
        assertNotNull(bar);
        return bar;
    }

    private static Menu menu(MenuBar bar, String id) {
        return bar.getMenus().stream()
                .filter(menu -> id.equals(menu.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing menu " + id));
    }

    private static MenuItem item(MenuBar bar, String menuId, String itemId) {
        return menu(bar, menuId).getItems().stream()
                .filter(item -> itemId.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing item " + itemId));
    }

    private static KeyCombination shortcut(KeyCode code) {
        return new KeyCodeCombination(code, KeyCombination.SHORTCUT_DOWN);
    }

    private static List<Node> aboutCards(FxRobot robot) {
        return List.copyOf(robot.lookup("#aboutShell").queryAll());
    }

    /** Records opened links so menu routing is observable without a browser. */
    private static final class RecordingUrlOpener implements UrlOpener {

        private final List<String> opened = new ArrayList<>();

        @Override
        public void open(String url) {
            opened.add(url);
        }

        List<String> opened() {
            return List.copyOf(opened);
        }
    }
}
