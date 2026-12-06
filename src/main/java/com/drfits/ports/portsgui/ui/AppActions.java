package com.drfits.ports.portsgui.ui;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Late-bound hooks from the shell to the ports screen and the About dialog. The controllers bind
 * their handlers once they exist; calls before that are silent no-ops. FX thread only.
 */
public final class AppActions {

    private volatile Runnable checkForUpdates;
    private volatile Runnable prefetchUpdates;
    private volatile Runnable showOperationLog;
    private volatile Runnable cleanDiskSpace;
    private volatile Runnable updateAll;
    private volatile Runnable upgradeSelected;
    private volatile Runnable activateSelected;
    private volatile Runnable uninstallSelected;
    private volatile Runnable focusSearch;
    private volatile Runnable searchQueryFocus;
    private volatile Runnable shellFocusSearch;
    private volatile Runnable navigateInstalled;
    private volatile Runnable navigateSearch;
    private volatile Runnable navigateGuard;
    private volatile Runnable refreshGuard;
    private volatile Runnable guardDiagnose;
    private volatile Runnable guardRepair;
    private volatile Runnable guardCopyDiagnostics;
    private volatile String guardViewPath;
    private final ReadOnlyBooleanWrapper guardViewBound = new ReadOnlyBooleanWrapper(false);
    private volatile Runnable about;
    private volatile Runnable settings;
    private volatile Runnable refreshIndex;
    private volatile Runnable selfupdate;
    private volatile Runnable refreshInstalled;
    private volatile Runnable restoreInstalledOrder;
    private volatile Consumer<String> selectInstalled;
    private volatile Runnable exportMyApps;
    private volatile Runnable importMyApps;
    private volatile Consumer<Boolean> trayEnabled;
    private volatile BooleanSupplier dismissContextMenu = () -> false;

    /** Last bind wins; either argument may be null to disable that action. */
    public void bind(Runnable checkForUpdates, Runnable prefetchUpdates) {
        bind(checkForUpdates, prefetchUpdates, null);
    }

    /** Last bind wins; any argument may be null to disable that action. */
    public void bind(Runnable checkForUpdates, Runnable prefetchUpdates,
                     Runnable showOperationLog) {
        this.checkForUpdates = checkForUpdates;
        this.prefetchUpdates = prefetchUpdates;
        this.showOperationLog = showOperationLog;
    }

    /** Shell-owned Show handler (#112): reopens the sheet whichever route is mounted. */
    public void bindShowOperationLog(Runnable handler) {
        this.showOperationLog = handler;
    }

    /** Last bind wins; any argument may be null to disable that action. */
    public void bindPorts(Runnable clean, Runnable updateAll, Runnable upgrade,
                          Runnable activate, Runnable uninstall, Runnable focusSearch) {
        this.cleanDiskSpace = clean;
        this.updateAll = updateAll;
        this.upgradeSelected = upgrade;
        this.activateSelected = activate;
        this.uninstallSelected = uninstall;
        this.focusSearch = focusSearch;
    }

    /** Last bind wins; null disables the action. */
    public void bindAbout(Runnable about) {
        this.about = about;
    }

    /** Shell-owned route entries used by the View menu and their accelerators. */
    public void bindNavigation(Runnable installed, Runnable search) {
        this.navigateInstalled = installed;
        this.navigateSearch = search;
    }

    /**
     * Guards the sidebar seam (#54): the Guard screen owner (#74) registers its FXML resource here.
     * Until then the Guard nav item stays disabled – no placeholder screen and no fake counter.
     */
    public void bindGuardView(String resource) {
        String value = resource == null || resource.isBlank() ? null : resource;
        guardViewPath = value;
        guardViewBound.set(value != null);
    }

    /** Read-only flag the shell binds the Guard nav item's disabled state to. */
    public ReadOnlyBooleanProperty guardViewBound() {
        return guardViewBound.getReadOnlyProperty();
    }

    /** Registered Guard FXML resource, or {@code null} while #74 has not landed. */
    public String guardViewPath() {
        return guardViewPath;
    }

    /** Shell-owned Guard route; bound by the shell so menus and #86 accelerators can reuse it. */
    public void bindNavigationGuard(Runnable guard) {
        this.navigateGuard = guard;
    }

    /**
     * Guard view refresh hook (#74): re-evaluates the warning aggregate every time the route opens.
     * Bound by the Guard controller; a silent no-op before the view exists.
     */
    public void bindGuardRefresh(Runnable refresh) {
        this.refreshGuard = refresh;
    }

    /**
     * Health-checks actions (#43): the Guard controller binds the same handlers its card buttons
     * use, so the `Ports` menu, the accelerators layer and the card share one implementation.
     */
    public void bindGuardChecks(Runnable diagnose, Runnable repair, Runnable copy) {
        this.guardDiagnose = diagnose;
        this.guardRepair = repair;
        this.guardCopyDiagnostics = copy;
    }

    /**
     * Escape chain (#86): the ports screen registers the live row context menu here so the shell
     * can close it in order. Absent binder means "nothing open".
     */
    public void bindContextMenuDismiss(BooleanSupplier dismissal) {
        this.dismissContextMenu = dismissal == null ? () -> false : dismissal;
    }

    /** Hides the open row context menu; {@code true} when one was showing. */
    public boolean dismissContextMenu() {
        return dismissContextMenu.getAsBoolean();
    }

    /** Re-evaluates the Guard aggregate without running any CLI command. */
    public void refreshGuard() {
        run(refreshGuard);
    }

    /** Search screen focus hook; bound when the search view is created. */
    public void bindSearchFocus(Runnable searchQueryFocus) {
        this.searchQueryFocus = searchQueryFocus;
    }

    /** Route-aware focus hook: the shell picks the active view's search input. */
    public void bindShellFocusSearch(Runnable shellFocusSearch) {
        this.shellFocusSearch = shellFocusSearch;
    }

    /** Shell-owned Settings route, used by the menu item and the macOS Preferences handler. */
    public void bindSettings(Runnable settings) {
        this.settings = settings;
    }

    /** Shell-owned PortIndex probe; screens call it whenever the footer should re-evaluate. */
    public void bindIndex(Runnable refreshIndex) {
        this.refreshIndex = refreshIndex;
    }

    /** Privileged {@code port selfupdate}, bound by the ports screen after its window exists. */
    public void bindSelfupdate(Runnable selfupdate) {
        this.selfupdate = selfupdate;
    }

    /**
     * Installed-screen hooks: refresh after an install and select a port by name. Bound by the
     * ports controller; calls before the route exists are silent no-ops.
     */
    public void bindInstalledActions(Runnable refreshInstalled, Consumer<String> selectInstalled) {
        this.refreshInstalled = refreshInstalled;
        this.selectInstalled = selectInstalled;
    }

    /** View-menu hook: clears the Installed column sort and restores the default order (#111). */
    public void bindInstalledOrder(Runnable restoreDefaultOrder) {
        this.restoreInstalledOrder = restoreDefaultOrder;
    }

    /**
     * Menu-bar lifecycle hook: the application installs or removes the live tray as the Settings
     * switch changes. Unbound in unit tests, where the call stays silent.
     */
    public void bindTray(Consumer<Boolean> handler) {
        this.trayEnabled = handler;
    }

    /** Applies the persisted menu-bar switch now instead of on the next launch. */
    public void setTrayEnabled(boolean enabled) {
        Consumer<Boolean> handler = trayEnabled;
        if (handler != null) {
            handler.accept(enabled);
        }
    }

    /**
     * My Apps profile hooks: export the requested ports and import a list. Bound by the ports
     * controller; the Settings card from #73 binds the same actions to its two buttons.
     */
    public void bindMyAppsProfile(Runnable export, Runnable importFromList) {
        this.exportMyApps = export;
        this.importMyApps = importFromList;
    }

    public void checkForUpdates() {
        run(checkForUpdates);
    }

    public void prefetchUpdates() {
        run(prefetchUpdates);
    }

    public void showOperationLog() {
        run(showOperationLog);
    }

    public void cleanDiskSpace() {
        run(cleanDiskSpace);
    }

    public void updateAll() {
        run(updateAll);
    }

    public void upgradeSelected() {
        run(upgradeSelected);
    }

    public void activateSelected() {
        run(activateSelected);
    }

    public void uninstallSelected() {
        run(uninstallSelected);
    }

    public void focusSearch() {
        run(focusSearch);
    }

    public void searchFocus() {
        run(searchQueryFocus);
    }

    public void shellFocusSearch() {
        run(shellFocusSearch);
    }

    public void navigateInstalled() {
        run(navigateInstalled);
    }

    public void navigateSearch() {
        run(navigateSearch);
    }

    /** Opens the Guard route; a silent no-op until #74 calls {@link #bindGuardView(String)}. */
    public void navigateGuard() {
        run(navigateGuard);
    }

    /** Routes to Guard, then starts the read-only diagnose run bound by its controller. */
    public void diagnoseGuard() {
        run(navigateGuard);
        run(guardDiagnose);
    }

    /** Routes to Guard, then opens the repair confirmation bound by its controller. */
    public void repairBrokenPorts() {
        run(navigateGuard);
        run(guardRepair);
    }

    /** Routes to Guard, then copies the bounded diagnostic report. */
    public void copyDiagnosticInfo() {
        run(navigateGuard);
        run(guardCopyDiagnostics);
    }

    public void about() {
        run(about);
    }

    public void settings() {
        run(settings);
    }

    public void refreshIndex() {
        run(refreshIndex);
    }

    public void selfupdate() {
        run(selfupdate);
    }

    /** Refreshes the Installed table and counters after a successful install. */
    public void refreshInstalled() {
        run(refreshInstalled);
    }

    /** Restores the Installed table's PortsOrdering order; a silent no-op before the view exists. */
    public void restoreInstalledOrder() {
        run(restoreInstalledOrder);
    }

    /** Exports the requested `My Apps` ports to a text file. */
    public void exportMyApps() {
        run(exportMyApps);
    }

    /** Imports a `My Apps` text file and installs only the entries the user confirms. */
    public void importMyApps() {
        run(importMyApps);
    }

    /** Selects an installed port by name, navigating to the Installed route first if needed. */
    public void selectInstalled(String name) {
        Consumer<String> action = selectInstalled;
        if (action != null && name != null && !name.isBlank()) {
            action.accept(name.strip());
        }
    }

    private static void run(Runnable action) {
        if (action != null) {
            action.run();
        }
    }
}
