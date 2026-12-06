package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.ui.nav.NavDestination;
import com.drfits.ports.portsgui.ui.shortcuts.ShortcutMap;
import javafx.beans.binding.Bindings;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCombination;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Presenter over the FXML {@link MenuBar}. Builds the fixed menu tree once, routes every item
 * through {@link AppActions}, and mutates only labels on retranslate.
 * The bar is built on every host but never takes layout space: hidden off macOS, and on macOS only
 * the system menu bar is shown. FX thread only.
 */
public final class AppMenuBar {

    /** Help menu destination: the official MacPorts guide. */
    public static final String MACPORTS_GUIDE = "https://guide.macports.org/";

    private final MenuBar bar;
    private final AppState state;
    private final Supplier<Window> ownerWindow;
    private final Menu fileMenu = new Menu();
    private final Menu portsMenu = new Menu();
    private final Menu viewMenu = new Menu();
    private final Menu windowMenu = new Menu();
    private final Menu helpMenu = new Menu();
    private final MenuItem refreshItem = new MenuItem();
    private final MenuItem cleanItem = new MenuItem();
    private final MenuItem openProgressItem = new MenuItem();
    /**
     * Settings is app-level: macOS renders it in the system app menu through the Desktop
     * Preferences handler. The item stays off the tree but keeps the chord in the shortcut table,
     * so ⌘, works on every host and while testing (#130).
     */
    private final MenuItem settingsItem = new MenuItem();
    private final MenuItem exportMyAppsItem = new MenuItem();
    private final MenuItem importMyAppsItem = new MenuItem();
    private final MenuItem macPortsGuideItem = new MenuItem();
    private final RadioMenuItem installedItem = new RadioMenuItem();
    private final RadioMenuItem searchItem = new RadioMenuItem();
    private final RadioMenuItem guardItem = new RadioMenuItem();
    private final CheckMenuItem inspectorItem = new CheckMenuItem();
    private final CheckMenuItem sidebarItem = new CheckMenuItem();
    private final ToggleGroup viewGroup = new ToggleGroup();
    private final MenuItem updateAllItem = new MenuItem();
    private final MenuItem checkForUpdatesItem = new MenuItem();
    private final MenuItem prefetchItem = new MenuItem();
    private final MenuItem upgradeItem = new MenuItem();
    private final MenuItem activateItem = new MenuItem();
    private final MenuItem uninstallItem = new MenuItem();
    private final MenuItem diagnoseItem = new MenuItem();
    private final MenuItem repairItem = new MenuItem();
    private final MenuItem copyDiagnosticsItem = new MenuItem();
    private final MenuItem focusSearchItem = new MenuItem();
    private final MenuItem minimizeItem = new MenuItem();
    private final MenuItem closeItem = new MenuItem();
    private final MenuItem bringAllToFrontItem = new MenuItem();
    private final CheckMenuItem requestedOnlyItem = new CheckMenuItem();
    private final CheckMenuItem activeOnlyItem = new CheckMenuItem();
    private final MenuItem restoreOrderItem = new MenuItem();
    private final Map<KeyCombination, Runnable> shortcutActions;
    private final Map<MenuItem, KeyCombination> accelerators;
    private I18n i18n;

    public AppMenuBar(MenuBar bar, AppState state, AppActions actions,
                      Supplier<Window> ownerWindow, Consumer<String> linkOpener) {
        this.bar = Objects.requireNonNull(bar, "bar");
        this.state = Objects.requireNonNull(state, "state");
        Objects.requireNonNull(actions, "actions");
        this.ownerWindow = Objects.requireNonNull(ownerWindow, "ownerWindow");
        Objects.requireNonNull(linkOpener, "linkOpener");

        boolean headless = Boolean.getBoolean("testfx.headless")
                || "Monocle".equals(System.getProperty("glass.platform"));
        boolean mac = OsPlatform.detect() == OsPlatform.MAC;
        // macOS-only product: off macOS the bar is hidden and unmanaged so layout is unchanged.
        boolean systemMenu = mac && !headless;
        bar.setUseSystemMenuBar(systemMenu);
        applyMenuPlacement(bar, systemMenu);

        fileMenu.setId("fileMenu");
        portsMenu.setId("portsMenu");
        viewMenu.setId("viewMenu");
        windowMenu.setId("windowMenu");
        helpMenu.setId("helpMenu");

        configure(refreshItem, "menuRefresh", actions::refreshInstalled, ShortcutMap.REFRESH);
        configure(cleanItem, "menuClean", actions::cleanDiskSpace, ShortcutMap.CLEAN);
        configure(openProgressItem, "menuOpenProgress", actions::showOperationLog,
                ShortcutMap.OPEN_PROGRESS);
        configure(settingsItem, "menuSettings", actions::settings, ShortcutMap.SETTINGS);
        configure(exportMyAppsItem, "menuExportMyApps", actions::exportMyApps, null);
        configure(importMyAppsItem, "menuImportMyApps", actions::importMyApps, null);
        configure(closeItem, "menuCloseWindow", this::closeWindow, ShortcutMap.CLOSE_WINDOW);
        fileMenu.getItems().addAll(refreshItem, cleanItem, new SeparatorMenuItem(),
                openProgressItem, new SeparatorMenuItem(),
                exportMyAppsItem, importMyAppsItem, new SeparatorMenuItem(), closeItem);

        configure(checkForUpdatesItem, "menuCheckForUpdates", actions::checkForUpdates,
                ShortcutMap.CHECK_FOR_UPDATES);
        configure(updateAllItem, "menuUpdateAll", actions::updateAll, ShortcutMap.UPDATE_ALL);
        configure(prefetchItem, "menuPrefetch", actions::prefetchUpdates, null);
        configure(upgradeItem, "menuUpgradeSelected", actions::upgradeSelected,
                ShortcutMap.UPGRADE);
        configure(activateItem, "menuActivateSelected", actions::activateSelected, null);
        configure(uninstallItem, "menuUninstallSelected", actions::uninstallSelected,
                ShortcutMap.UNINSTALL);
        configure(diagnoseItem, "menuDiagnose", actions::diagnoseGuard, null);
        configure(repairItem, "menuRepair", actions::repairBrokenPorts, null);
        configure(copyDiagnosticsItem, "menuCopyDiagnostics", actions::copyDiagnosticInfo, null);
        diagnoseItem.disableProperty().bind(actions.guardViewBound().not());
        repairItem.disableProperty().bind(actions.guardViewBound().not());
        copyDiagnosticsItem.disableProperty().bind(actions.guardViewBound().not());
        portsMenu.getItems().addAll(checkForUpdatesItem, updateAllItem, prefetchItem,
                new SeparatorMenuItem(), upgradeItem, activateItem, uninstallItem,
                new SeparatorMenuItem(), diagnoseItem, repairItem, copyDiagnosticsItem);

        configure(focusSearchItem, "menuFocusSearch", actions::shellFocusSearch,
                ShortcutMap.FOCUS_SEARCH);
        configureView(installedItem, "menuInstalled", actions::navigateInstalled,
                ShortcutMap.INSTALLED);
        configureView(searchItem, "menuSearch", actions::navigateSearch, ShortcutMap.SEARCH);
        configureView(guardItem, "menuGuard", actions::navigateGuard, ShortcutMap.GUARD);
        guardItem.disableProperty().bind(actions.guardViewBound().not());
        inspectorItem.setId("menuInspector");
        inspectorItem.selectedProperty().bindBidirectional(state.inspectorOpen());
        inspectorItem.disableProperty().bind(Bindings.createBooleanBinding(
                () -> state.activeDestination().get() != NavDestination.INSTALLED,
                state.activeDestination()));
        sidebarItem.setId("menuSidebar");
        sidebarItem.selectedProperty().bindBidirectional(state.sidebarVisible());
        state.activeDestination().addListener((obs, old, value) -> selectView(value));
        state.inspectorOpen().addListener((obs, old, visible) -> applyInspectorText());
        state.sidebarVisible().addListener((obs, old, visible) -> applySidebarText());
        selectView(state.activeDestination().get());
        requestedOnlyItem.setId("menuRequestedOnly");
        activeOnlyItem.setId("menuActiveOnly");
        requestedOnlyItem.selectedProperty().bindBidirectional(state.requestedOnly());
        activeOnlyItem.selectedProperty().bindBidirectional(state.activeOnly());
        configure(restoreOrderItem, "menuRestoreOrder", actions::restoreInstalledOrder, null);
        viewMenu.getItems().addAll(installedItem, searchItem, guardItem,
                new SeparatorMenuItem(), inspectorItem, sidebarItem,
                new SeparatorMenuItem(), focusSearchItem, new SeparatorMenuItem(),
                requestedOnlyItem, activeOnlyItem,
                new SeparatorMenuItem(), restoreOrderItem);

        configure(minimizeItem, "menuMinimize", this::minimize, ShortcutMap.MINIMIZE);
        configure(bringAllToFrontItem, "menuBringAllToFront", this::bringAllToFront, null);
        windowMenu.getItems().addAll(minimizeItem, bringAllToFrontItem);

        configure(macPortsGuideItem, "menuMacPortsGuide",
                () -> linkOpener.accept(MACPORTS_GUIDE), null);
        helpMenu.getItems().add(macPortsGuideItem);

        bar.getMenus().setAll(fileMenu, portsMenu, viewMenu, windowMenu, helpMenu);
        shortcutActions = Map.copyOf(collectShortcuts());
        accelerators = Map.copyOf(collectAccelerators());
    }

    /**
     * Places the in-window bar for the active menu host. With the native macOS menu the items live
     * in the system bar, so the node stays visible (its skin owns that menu) but leaves the layout:
     * nothing is allocated above the header. Off macOS the row is hidden as before. The flag is a
     * parameter so the layout contract is testable without a real macOS session.
     */
    public static void applyMenuPlacement(MenuBar bar, boolean systemMenu) {
        Objects.requireNonNull(bar, "bar");
        bar.setVisible(systemMenu);
        bar.setManaged(false);
    }

    /** Re-applies every menu-owned label; the tree and its bindings are untouched. */
    public void retranslate(I18n i18n) {
        Objects.requireNonNull(i18n, "i18n");
        this.i18n = i18n;
        fileMenu.setText(i18n.t("menu.file"));
        portsMenu.setText(i18n.t("menu.ports"));
        viewMenu.setText(i18n.t("menu.view"));
        windowMenu.setText(i18n.t("menu.window"));
        helpMenu.setText(i18n.t("menu.help"));

        refreshItem.setText(i18n.t("menu.refresh"));
        cleanItem.setText(i18n.t("menu.clean"));
        openProgressItem.setText(i18n.t("menu.openProgress"));
        settingsItem.setText(i18n.t("menu.settings"));
        exportMyAppsItem.setText(i18n.t("menu.exportMyApps"));
        importMyAppsItem.setText(i18n.t("menu.importMyApps"));
        macPortsGuideItem.setText(i18n.t("menu.macPortsGuide"));
        updateAllItem.setText(i18n.t("menu.updateAll"));
        checkForUpdatesItem.setText(i18n.t("menu.checkForUpdates"));
        prefetchItem.setText(i18n.t("menu.prefetch"));
        upgradeItem.setText(i18n.t("menu.upgradeSelected"));
        activateItem.setText(i18n.t("menu.activateSelected"));
        uninstallItem.setText(i18n.t("menu.uninstallSelected"));
        diagnoseItem.setText(i18n.t("menu.diagnose"));
        repairItem.setText(i18n.t("menu.repair"));
        copyDiagnosticsItem.setText(i18n.t("menu.copyDiagnostics"));
        focusSearchItem.setText(i18n.t("menu.focusSearch"));
        installedItem.setText(i18n.t("menu.installed"));
        searchItem.setText(i18n.t("menu.search"));
        guardItem.setText(i18n.t("menu.guard"));
        applyInspectorText();
        applySidebarText();
        minimizeItem.setText(i18n.t("menu.minimize"));
        closeItem.setText(i18n.t("menu.closeWindow"));
        bringAllToFrontItem.setText(i18n.t("menu.bringAllToFront"));

        requestedOnlyItem.setText(i18n.t("ports.requestedOnly"));
        activeOnlyItem.setText(i18n.t("ports.activeOnly"));
        restoreOrderItem.setText(i18n.t("menu.restoreOrder"));
    }

    /**
     * Immutable chord-to-action table for the shell shortcut layer (#86). Firing the item keeps
     * the menu as the single owner of every action; the map is bounded by
     * {@link ShortcutMap#MAX_SHORTCUTS}.
     */
    public Map<KeyCombination, Runnable> shortcuts() {
        return shortcutActions;
    }

    /**
     * Native-menu guard (#86): with the system menu bar AppKit matches key equivalents before the
     * scene sees the event, so the key equivalents are dropped while a text field owns the key and
     * restored when it leaves. Idempotent and bounded by the accelerator table.
     */
    public void setAcceleratorsSuspended(boolean suspended) {
        for (Map.Entry<MenuItem, KeyCombination> entry : accelerators.entrySet()) {
            entry.getKey().setAccelerator(suspended ? null : entry.getValue());
        }
    }

    private Map<MenuItem, KeyCombination> collectAccelerators() {
        Map<MenuItem, KeyCombination> table = new LinkedHashMap<>(ShortcutMap.MAX_SHORTCUTS);
        for (MenuItem item : acceleratorItems()) {
            if (item.getAccelerator() != null) {
                table.put(item, item.getAccelerator());
            }
        }
        return table;
    }

    private Map<KeyCombination, Runnable> collectShortcuts() {
        Map<KeyCombination, Runnable> table = new LinkedHashMap<>(ShortcutMap.MAX_SHORTCUTS);
        for (MenuItem item : acceleratorItems()) {
            if (item.getAccelerator() != null) {
                table.put(item.getAccelerator(), item::fire);
            }
        }
        return table;
    }

    private MenuItem[] acceleratorItems() {
        return new MenuItem[]{refreshItem, cleanItem, openProgressItem, settingsItem,
                updateAllItem, checkForUpdatesItem, upgradeItem, uninstallItem, focusSearchItem,
                installedItem, searchItem, guardItem, minimizeItem, closeItem};
    }

    private static void configure(MenuItem item, String id, Runnable action,
                                  KeyCombination accelerator) {
        item.setId(id);
        item.setOnAction(event -> action.run());
        if (accelerator != null) {
            item.setAccelerator(accelerator);
        }
    }

    private void configureView(RadioMenuItem item, String id, Runnable action,
                               KeyCombination accelerator) {
        configure(item, id, action, accelerator);
        item.setToggleGroup(viewGroup);
    }

    /** One-way view sync: the sidebar owns navigation, the menu mirrors it. */
    private void selectView(NavDestination active) {
        if (active == null) {
            return;
        }
        switch (active) {
            case INSTALLED -> viewGroup.selectToggle(installedItem);
            case SEARCH -> viewGroup.selectToggle(searchItem);
            case GUARD -> viewGroup.selectToggle(guardItem);
            // Settings is app-level and lives in the system app menu; no View radio is current.
            case SETTINGS -> viewGroup.selectToggle(null);
        }
    }

    /** Menu label follows the shared inspector state and the current locale. */
    private void applyInspectorText() {
        if (i18n == null) {
            return;
        }
        inspectorItem.setText(i18n.t(state.inspectorOpen().get()
                ? "inspector.collapse"
                : "inspector.open"));
    }

    /** View › Show Sidebar mirrors the shared sidebar state. */
    private void applySidebarText() {
        if (i18n == null) {
            return;
        }
        sidebarItem.setText(i18n.t(state.sidebarVisible().get()
                ? "sidebar.hide"
                : "sidebar.show"));
    }

    private void minimize() {
        Window window = ownerWindow.get();
        if (window instanceof Stage stage) {
            stage.setIconified(true);
        }
    }

    /** One close path: the window's own close request decides between hide and quit. */
    private void closeWindow() {
        Window window = ownerWindow.get();
        if (window != null) {
            window.fireEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
        }
    }

    private void bringAllToFront() {
        Window window = ownerWindow.get();
        if (window instanceof Stage stage) {
            stage.toFront();
        }
        if (window != null) {
            window.requestFocus();
        }
    }
}
