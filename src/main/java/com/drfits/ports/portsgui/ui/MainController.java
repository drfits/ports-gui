package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.backend.PortIndexPort;
import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.config.SettingsService;
import com.drfits.ports.portsgui.core.ByteSizes;
import com.drfits.ports.portsgui.core.DiskUsage;
import com.drfits.ports.portsgui.core.IndexSyncText;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.core.PrefixLayout;
import com.drfits.ports.portsgui.core.RefreshStamp;
import com.drfits.ports.portsgui.ui.components.ModalHost;
import com.drfits.ports.portsgui.ui.nav.NavDestination;
import com.drfits.ports.portsgui.ui.nav.NavItemView;
import com.drfits.ports.portsgui.ui.operation.OperationSheet;
import com.drfits.ports.portsgui.ui.shortcuts.OverlayDismissal;
import com.drfits.ports.portsgui.ui.shortcuts.ShortcutLayer;
import com.drfits.ports.portsgui.ui.toast.ToastHost;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.Tooltip;
import javafx.scene.Parent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.kordamp.ikonli.feather.Feather;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

/**
 * Shell controller: sidebar navigation, route host, theme toggle, language selector and the
 * status bar. The diagnostics tooltip reads cached state only; it never runs MacPorts.
 */
public final class MainController implements AutoCloseable, WindowLifecycle {

    public static final String PORTS_VIEW =
            "/com/drfits/ports/portsgui/ui/ports/ports-view.fxml";
    public static final String SETTINGS_VIEW =
            "/com/drfits/ports/portsgui/ui/settings-view.fxml";
    public static final String SEARCH_VIEW =
            "/com/drfits/ports/portsgui/ui/search/search-view.fxml";
    public static final String GUARD_VIEW =
            "/com/drfits/ports/portsgui/ui/guard/guard-view.fxml";

    /** Sidebar height below which the hint card would crowd the nav; see #55. */
    private static final double SIDEBAR_CARD_MIN_HEIGHT = 340;
    /** Higher floor for the marker legend: it disappears before the nav or the hint card shrink. */
    private static final double SIDEBAR_LEGEND_MIN_HEIGHT = 430;
    /** Collapsed sidebar: a 56 px icon rail instead of hiding the navigation (#135). */
    private static final double SIDEBAR_RAIL_WIDTH = 56;

    private final AppState state;
    private final ThemeManager themeManager;
    private final SettingsService settings;
    private final ViewLoader viewLoader;
    private final UrlOpener urlOpener;
    private final I18n i18n;
    private final AppActions actions;
    private final PortIndexPort indexPort;
    private final Tooltip diskTooltip = new Tooltip();
    private final Tooltip macPortsTooltip = new Tooltip();
    private final Tooltip appsTooltip = new Tooltip();
    private final Tooltip portsTooltip = new Tooltip();
    private final Tooltip searchTooltip = new Tooltip();
    private final Tooltip guardTooltip = new Tooltip();
    private final Tooltip settingsTooltip = new Tooltip();
    private final Tooltip lastRefreshTooltip = new Tooltip();
    private final Tooltip guardCountTooltip = new Tooltip();
    private final Tooltip sidebarTooltip = new Tooltip();
    /** Scene width feeds the narrow auto-hide without a second listener per scene. */
    private final ChangeListener<Number> sidebarWidthListener = (obs, old, width) -> {
        applySidebarWidth(width.doubleValue());
        applyStatusPriority(width.doubleValue());
    };
    /** True only while the current narrow width hid the sidebar itself; a manual choice clears it. */
    private boolean sidebarAutoHidden;
    /** Collapsed-but-present sidebar; the narrow breakpoint has no room for it (see #135). */
    private final javafx.beans.property.BooleanProperty sidebarRail =
            new javafx.beans.property.SimpleBooleanProperty(this, "sidebarRail", false);
    /** Last scene width, so a collapse knows whether the rail fits. */
    private double lastSceneWidth;
    private final javafx.beans.property.BooleanProperty statusNarrow =
            new javafx.beans.property.SimpleBooleanProperty(false);
    private final Tooltip indexTooltip = new Tooltip();
    private final Tooltip baseOutdatedTooltip = new Tooltip();
    private final InvalidationListener localeListener;
    private AppMenuBar appMenu;
    private ShortcutLayer shortcuts;
    private AboutDialog aboutDialog;
    private Parent portsView;
    private Parent settingsView;
    private Parent searchView;
    private Parent guardView;
    private String guardViewResource;
    private NavItemView installedNav;
    private NavItemView searchNav;
    private NavItemView guardNav;
    private NavItemView settingsNav;
    private Route route = Route.PORTS;
    private boolean indexInFlight;
    private IndexSyncText indexView;
    /** Route toolbars resolve once from their cached view, then survive parentless between visits. */
    private Node portsToolbar;
    private Node searchToolbar;
    private Node guardToolbar;
    private OperationSheet operationSheet;

    @FXML
    private Button portsButton;
    @FXML
    private Button searchButton;
    @FXML
    private Button guardButton;
    @FXML
    private Button settingsButton;
    @FXML
    private Label libraryLabel;
    @FXML
    private VBox sidebar;
    @FXML
    private VBox masterDetailCard;
    @FXML
    private VBox markerLegendCard;
    @FXML
    private Label markerLegendTitle;
    @FXML
    private Label markerLegendUpdate;
    @FXML
    private Label markerLegendHomebrew;
    @FXML
    private Label markerLegendInactive;
    @FXML
    private Label masterDetailTitle;
    @FXML
    private Label masterDetailBody;
    @FXML
    private Label sidebarProductLabel;
    @FXML
    private Label sidebarVersionLabel;
    @FXML
    private Button sidebarToggle;
    @FXML
    private HBox sidebarFooterRow;
    @FXML
    private HBox mainToolbar;
    @FXML
    private HBox toolbarSlot;
    @FXML
    private StackPane contentHost;
    @FXML
    private ToastHost toastHost;
    @FXML
    private ModalHost modalHost;
    @FXML
    private StackPane operationLayer;
    @FXML
    private Label macPortsLabel;
    @FXML
    private Label prefixLabel;
    @FXML
    private Label prefixSeparator;
    @FXML
    private Label installedLabel;
    @FXML
    private Label diskLabel;
    @FXML
    private Label indexSeparator;
    @FXML
    private HBox statusBar;
    @FXML
    private HBox operationIndicator;
    @FXML
    private Label operationIndicatorLabel;
    @FXML
    private Button operationShowLogButton;
    @FXML
    private Button indexSyncButton;
    @FXML
    private HBox lastRefreshGroup;
    @FXML
    private Label lastRefreshLabel;
    @FXML
    private HBox baseOutdatedNotice;
    @FXML
    private Label baseOutdatedLabel;
    @FXML
    private Button baseOutdatedButton;
    @FXML
    private MenuBar menuBar;

    public MainController(AppState state, ThemeManager themeManager, SettingsService settings,
                          ViewLoader viewLoader, UrlOpener urlOpener, I18n i18n,
                          AppActions actions, PortIndexPort indexPort) {
        this.state = state;
        this.themeManager = themeManager;
        this.settings = settings;
        this.viewLoader = viewLoader;
        this.urlOpener = urlOpener;
        this.i18n = i18n;
        this.actions = actions;
        this.indexPort = indexPort;
        this.localeListener = observable -> {
            applyLocale();
            settings.setLanguage(i18n.localeValue());
            state.toasts().success("language",
                    i18n.t("toast.languageChanged", i18n.nativeName(i18n.localeValue())));
        };
    }

    @FXML
    private void initialize() {
        state.toasts().attach(toastHost);
        state.modals().attach(modalHost);
        operationSheet = new OperationSheet(operationLayer, i18n, state.operation(),
                settings == null ? null : settings::autoCloseProgress);
        state.operations().attach(operationSheet);
        actions.bindShowOperationLog(operationSheet::expand);
        installedNav = installNav(portsButton, NavDestination.INSTALLED, portsTooltip);
        searchNav = installNav(searchButton, NavDestination.SEARCH, searchTooltip);
        guardNav = installNav(guardButton, NavDestination.GUARD, guardTooltip);
        settingsNav = installNav(settingsButton, NavDestination.SETTINGS, settingsTooltip);
        portsButton.getStyleClass().add("active");

        guardNav.bindCount(state.guardWarningCount());
        Tooltip.install(guardNav.countBadge(), guardCountTooltip);
        state.guardWarningCount().addListener((obs, old, value) -> updateNavCountTooltips());
        actions.bindGuardView(GUARD_VIEW);
        guardButton.disableProperty().bind(actions.guardViewBound().not());

        installSidebarFooter();
        installSidebarToggle();

        bindFooter();
        macPortsTooltip.textProperty().bind(macPortsLabel.textProperty());
        appsTooltip.textProperty().bind(installedLabel.textProperty());
        macPortsLabel.setTooltip(macPortsTooltip);
        installedLabel.setTooltip(appsTooltip);
        bindOperationIndicator();
        indexSyncButton.setTooltip(indexTooltip);
        baseOutdatedButton.setTooltip(baseOutdatedTooltip);
        baseOutdatedNotice.visibleProperty().bind(state.baseOutdated());
        baseOutdatedNotice.managedProperty().bind(state.baseOutdated());
        state.indexStamp().addListener((obs, old, value) -> updateIndexSync());
        actions.bindIndex(this::refreshIndex);
        diskLabel.setTooltip(diskTooltip);
        state.diskUsage().addListener((obs, old, usage) -> updateDiskTooltip(usage));

        appMenu = new AppMenuBar(menuBar, state, actions, this::ownerWindow, urlOpener::open);
        actions.bindAbout(this::onAbout);
        actions.bindSettings(this::showSettings);
        actions.bindNavigation(this::showPorts, this::showSearch);
        actions.bindNavigationGuard(this::showGuard);
        actions.bindShellFocusSearch(this::focusActiveSearch);
        shortcuts = new ShortcutLayer(appMenu.shortcuts(), actions::checkForUpdates,
                new OverlayDismissal(List.of(this::dismissDialog, this::dismissMenus,
                        actions::dismissContextMenu, this::dismissOperationSheet,
                        this::dismissToasts)));
        shortcuts.setEditingListener(appMenu::setAcceleratorsSuspended);
        contentHost.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (oldScene != null) {
                oldScene.widthProperty().removeListener(sidebarWidthListener);
            }
            if (scene == null) {
                shortcuts.detach();
            } else {
                shortcuts.attach(scene);
                scene.widthProperty().addListener(sidebarWidthListener);
                applySidebarWidth(scene.getWidth());
                applyStatusPriority(scene.getWidth());
                updateWindowTitle(destinationFor(route));
            }
        });

        i18n.locale().addListener(localeListener);
        applyLocale();
        refreshIndex();

        Platform.runLater(() -> {
            if (contentHost.getChildren().isEmpty()) {
                showPorts();
            }
        });
    }

    private void bindFooter() {
        macPortsLabel.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.t("shell.macPorts",
                        state.macPortsStatus().get().label(i18n.messages())),
                state.macPortsStatus(), i18n.locale()));
        prefixLabel.textProperty().bind(Bindings.createStringBinding(() -> {
            MacPortsStatus status = state.macPortsStatus().get();
            if (status instanceof MacPortsStatus.Available available
                    && available.executable() != null) {
                return PrefixLayout.fromExecutable(available.executable())
                        .map(layout -> layout.prefix().toString())
                        .orElse("–");
            }
            return "–";
        }, state.macPortsStatus()));
        installedLabel.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.t("shell.apps", requestedText(), state.installedTotal().get()),
                state.requestedTotal(), state.installedTotal(), i18n.locale()));
        diskLabel.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.t("shell.diskUsed", diskText(state.diskUsage().get())),
                state.diskUsage(), i18n.locale()));
        indexSyncButton.textProperty().bind(Bindings.createStringBinding(
                this::indexText, state.indexStamp(), i18n.locale()));
        lastRefreshGroup.visibleProperty().bind(
                state.refreshedAt().isNotNull().and(statusNarrow.not()));
        lastRefreshGroup.managedProperty().bind(
                state.refreshedAt().isNotNull().and(statusNarrow.not()));
        lastRefreshLabel.textProperty().bind(Bindings.createStringBinding(
                () -> state.refreshedAt().get() == null
                        ? ""
                        : i18n.t("shell.lastRefreshed",
                                RefreshStamp.format(state.refreshedAt().get(),
                                        ZoneId.systemDefault())),
                state.refreshedAt(), i18n.locale()));
        lastRefreshLabel.setTooltip(lastRefreshTooltip);
        lastRefreshTooltip.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.t("shell.lastRefreshedTooltip"), i18n.locale()));
        lastRefreshLabel.accessibleTextProperty().bind(lastRefreshLabel.textProperty());
    }

    /** One footer indicator; visible/managed are bound, so a locale switch never duplicates it. */
    private void bindOperationIndicator() {
        operationIndicator.visibleProperty().bind(state.operation().indicatorVisible());
        operationIndicator.managedProperty().bind(state.operation().indicatorVisible());
        // The indicator outranks the shrinkable metrics while it is visible (BUG-112-02).
        operationIndicator.setMinWidth(Region.USE_PREF_SIZE);
        operationIndicatorLabel.setMinWidth(Region.USE_PREF_SIZE);
        operationShowLogButton.setMinWidth(Region.USE_PREF_SIZE);
        operationIndicatorLabel.textProperty().bind(Bindings.createStringBinding(
                () -> state.operation().indicatorVisible().get()
                        ? i18n.t("operation.backgroundIndicator",
                                state.operation().title().get().format(i18n.messages()),
                                operationSheet.elapsedText().get())
                        : "",
                state.operation().indicatorVisible(), state.operation().title(),
                operationSheet.elapsedText(), i18n.locale()));
        operationShowLogButton.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.t("operation.showLog"), i18n.locale()));
    }

    @FXML
    private void onShowOperationLog() {
        actions.showOperationLog();
    }

    /** Re-applies every shell-owned string after a locale change; bindings carry their own. */
    private void applyLocale() {
        libraryLabel.setText(i18n.t("nav.library"));
        masterDetailTitle.setText(i18n.t("sidebar.masterDetailTitle"));
        masterDetailBody.setText(i18n.t("sidebar.masterDetailBody"));
        masterDetailCard.setAccessibleText(
                masterDetailTitle.getText() + ". " + masterDetailBody.getText());
        markerLegendTitle.setText(i18n.t("ports.column.status"));
        markerLegendUpdate.setText(i18n.t("ports.status.updateShort"));
        markerLegendHomebrew.setText(i18n.t("ports.row.homebrewTooltip"));
        markerLegendInactive.setText(i18n.t("ports.status.inactive"));
        markerLegendCard.setAccessibleText(markerLegendTitle.getText() + ". "
                + markerLegendUpdate.getText() + ". " + markerLegendHomebrew.getText() + ". "
                + markerLegendInactive.getText());
        updateSidebarVersion();
        localizeNav(NavDestination.INSTALLED, installedNav, portsTooltip);
        localizeNav(NavDestination.SEARCH, searchNav, searchTooltip);
        localizeNav(NavDestination.GUARD, guardNav, guardTooltip);
        localizeNav(NavDestination.SETTINGS, settingsNav, settingsTooltip);
        updateNavCountTooltips();
        baseOutdatedLabel.setText(i18n.t("shell.baseOutdated"));
        baseOutdatedButton.setText(i18n.t("shell.baseOutdatedAction"));
        baseOutdatedButton.setAccessibleText(i18n.t("shell.baseOutdatedAction"));
        baseOutdatedTooltip.setText(i18n.t("shell.baseOutdatedTooltip"));
        if (appMenu != null) {
            appMenu.retranslate(i18n);
        }
        updateDiskTooltip(state.diskUsage().get());
        updateIndexSync();
        sidebarToggle.setAccessibleText(i18n.t("sidebar.toggleTooltip"));
        sidebarTooltip.setText(i18n.t("sidebar.toggleTooltip"));
        updateWindowTitle(destinationFor(route));

        if (aboutDialog != null && aboutDialog.isShowing()) {
            aboutDialog.update(AboutModel.capture(i18n.messages(),
                    state.macPortsStatus().get(), OsPlatform.detect(), System.getProperties(),
                    themeManager.effectiveTheme()));
        }
    }

    /** Reparents the route toolbar into the shell slot so one row holds the view switch. */
    private void mountViewToolbar(Node toolbar) {
        if (toolbar == null) {
            return;
        }
        if (toolbar.getParent() instanceof Pane parent) {
            parent.getChildren().remove(toolbar);
        }
        toolbarSlot.getChildren().setAll(toolbar);
        HBox.setHgrow(toolbar, Priority.ALWAYS);
        if (toolbar instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
    }

    /** Resolves a route toolbar once; the first mount detaches it, so a later lookup returns null. */
    private static Node resolveToolbar(Parent view, Node cached, String selector) {
        return cached != null ? cached : view.lookup(selector);
    }

    /** Other routes clear the slot; the cached ports toolbar stays owned by the ports view. */
    private void clearViewToolbar() {
        toolbarSlot.getChildren().clear();
    }

    /** Window title mirrors the current view name, localized on every locale change. */
    private void updateWindowTitle(NavDestination destination) {
        Window window = statusBar.getScene() == null ? null : statusBar.getScene().getWindow();
        if (window instanceof Stage stage) {
            stage.setTitle(i18n.t(destination.titleKey()));
        }
    }

    private static NavDestination destinationFor(Route route) {
        return switch (route) {
            case PORTS -> NavDestination.INSTALLED;
            case SEARCH -> NavDestination.SEARCH;
            case GUARD -> NavDestination.GUARD;
            case SETTINGS -> NavDestination.SETTINGS;
        };
    }

    /** Loads the ports route once and keeps its controller alive across other visits. */
    private void showPorts() {
        if (portsView == null) {
            portsView = viewLoader.loadView(PORTS_VIEW);
        }
        route = Route.PORTS;
        clearViewToolbar();
        contentHost.getChildren().setAll(portsView);
        portsToolbar = resolveToolbar(portsView, portsToolbar, "#portsToolbar");
        mountViewToolbar(portsToolbar);
        markActive(NavDestination.INSTALLED);
        updateWindowTitle(NavDestination.INSTALLED);
        // Route entry focus (#131): the table the user came to use, never window chrome.
        Platform.runLater(() -> {
            if (route == Route.PORTS && portsView != null) {
                Node table = portsView.lookup("#portsTable");
                if (table != null) {
                    table.requestFocus();
                }
            }
        });
    }

    /** Loads the search route once; its controller owns the query, catalog and filters. */
    private void showSearch() {
        if (searchView == null) {
            searchView = viewLoader.loadView(SEARCH_VIEW);
        }
        route = Route.SEARCH;
        clearViewToolbar();
        contentHost.getChildren().setAll(searchView);
        searchToolbar = resolveToolbar(searchView, searchToolbar, "#searchToolbar");
        mountViewToolbar(searchToolbar);
        markActive(NavDestination.SEARCH);
        updateWindowTitle(NavDestination.SEARCH);
        // Route entry and Cmd+F share one path; the view is attached, so the field has a scene.
        focusActiveSearch();
    }

    /** Settings replaces the ports root, so the inspector and its reopen rail are gone. */
    private void showSettings() {
        if (settingsView == null) {
            settingsView = viewLoader.loadView(SETTINGS_VIEW);
        }
        route = Route.SETTINGS;
        clearViewToolbar();
        contentHost.getChildren().setAll(settingsView);
        // The Settings root is a ScrollPane: build its skin before asking a control inside it to
        // take focus, otherwise the request lands on a node without a scene (#131).
        settingsView.applyCss();
        settingsView.layout();
        markActive(NavDestination.SETTINGS);
        updateWindowTitle(NavDestination.SETTINGS);
        // Route entry focus (#131): the first control in reading order.
        Node first = settingsView.lookup("#traySwitch");
        if (first != null) {
            first.requestFocus();
        }
    }

    /**
     * Guard route (#74 owns the screen). The nav item is disabled until a view resource is
     * registered, so this is the only path and it never shows a placeholder.
     */
    private void showGuard() {
        String resource = actions.guardViewPath();
        if (resource == null) {
            return;
        }
        boolean fresh = guardView == null || !resource.equals(guardViewResource);
        if (fresh) {
            guardView = viewLoader.loadView(resource);
            guardViewResource = resource;
        }
        route = Route.GUARD;
        clearViewToolbar();
        contentHost.getChildren().setAll(guardView);
        // The Guard root is a ScrollPane, so its content joins the scene graph only after the skin
        // is created; resolve the toolbar after that first CSS pass.
        guardView.applyCss();
        guardToolbar = resolveToolbar(guardView, guardToolbar, "#guardToolbar");
        mountViewToolbar(guardToolbar);
        markActive(NavDestination.GUARD);
        updateWindowTitle(NavDestination.GUARD);
        if (!fresh) {
            actions.refreshGuard();
        }
        // Route entry focus (#131): when Guard has something to fix, land on Retry/Refresh.
        if (state.guardWarningCount().get() > 0) {
            Platform.runLater(() -> {
                if (route == Route.GUARD && guardView != null) {
                    Node refresh = guardView.lookup("#guardRefreshButton");
                    if (refresh != null) {
                        refresh.requestFocus();
                    }
                }
            });
        }
    }

    /** `Cmd+F` focuses the search input of the route the user is looking at. */
    private void focusActiveSearch() {
        if (route == Route.SEARCH) {
            actions.searchFocus();
        } else if (route == Route.PORTS) {
            actions.focusSearch();
        }
    }

    private void markActive(NavDestination active) {
        state.activeDestination().set(active);
        for (NavDestination destination : NavDestination.values()) {
            Button button = navItem(destination).button();
            button.getStyleClass().remove("active");
            if (destination == active && !button.getStyleClass().contains("active")) {
                button.getStyleClass().add("active");
            }
        }
    }

    private NavItemView navItem(NavDestination destination) {
        return switch (destination) {
            case INSTALLED -> installedNav;
            case SEARCH -> searchNav;
            case GUARD -> guardNav;
            case SETTINGS -> settingsNav;
        };
    }

    /** Builds one row from the #54 metadata and wires its click to the destination. */
    private NavItemView installNav(Button button, NavDestination destination, Tooltip tooltip) {
        NavItemView item = NavItemView.wrap(button, destination);
        button.setTooltip(tooltip);
        button.setOnAction(event -> navigate(destination));
        return item;
    }

    private void navigate(NavDestination destination) {
        switch (destination) {
            case INSTALLED -> showPorts();
            case SEARCH -> showSearch();
            case GUARD -> showGuard();
            case SETTINGS -> showSettings();
        }
    }

    /** Localized title, tooltip and accessible text for one item. FX thread only. */
    private void localizeNav(NavDestination destination, NavItemView item, Tooltip tooltip) {
        String title = i18n.t(destination.titleKey());
        item.setTitle(title);
        item.button().setAccessibleText(i18n.t(destination.accessibleKey()));
        // The rail shows only the glyph, so the hover tooltip carries the short destination name.
        tooltip.setText(title);
    }

    /** Guard counter tooltip; the Installed row no longer carries a port-count badge. */
    private void updateNavCountTooltips() {
        String guard = i18n.t("nav.guardWarningsTooltip", state.guardWarningCount().get());
        guardCountTooltip.setText(guard);
        guardNav.countBadge().setAccessibleText(guard);
    }

    /** Stale label is the only clickable state; the fresh and unknown states are inert text. */
    @FXML
    private void onIndexSync() {
        if (indexView != null && indexView.outdated()) {
            actions.checkForUpdates();
        }
    }

    /** The notice button is the only path to selfupdate; nothing runs implicitly. */
    @FXML
    private void onSelfupdateBase() {
        actions.selfupdate();
    }

    /** Opens About from the cached snapshot: no gateway call, no process on the FX thread. */
    private void onAbout() {
        if (aboutDialog == null) {
            aboutDialog = new AboutDialog(state.modals(), urlOpener);
        }
        aboutDialog.show(AboutModel.capture(i18n.messages(), state.macPortsStatus().get(),
                OsPlatform.detect(), System.getProperties(), themeManager.effectiveTheme()));
    }

    /** Escape layer 1 (#86): the open modal card closes before anything behind it. */
    private boolean dismissDialog() {
        return state.modals().dismiss();
    }

    /** Escape layer 2: any shown menu-bar menu; bounded by the four fixed menus. */
    private boolean dismissMenus() {
        boolean closed = false;
        for (Menu menu : menuBar.getMenus()) {
            if (menu.isShowing()) {
                menu.hide();
                closed = true;
            }
        }
        return closed;
    }

    /** Escape layer 4 (#112): the visible operation sheet answers before any toast. */
    private boolean dismissOperationSheet() {
        return operationSheet != null && operationSheet.handleEscape();
    }

    /** Escape layer 5: every visible toast, highest layer of the prototype order. */
    private boolean dismissToasts() {
        return toastHost.dismissAll() > 0;
    }

    /** The shell window, resolved lazily so About works before the stage is shown. */
    private Window ownerWindow() {
        return sidebarToggle.getScene() == null
                ? null
                : sidebarToggle.getScene().getWindow();
    }

    /** Unknown and unavailable states both render an em dash, never {@code 0 B}. */
    private String diskText(DiskUsage usage) {
        return usage == null ? "–" : ByteSizes.format(usage.totalArchiveBytes(), 1);
    }

    private String requestedText() {
        int requested = state.requestedTotal().get();
        return requested < 0 ? "–" : Integer.toString(requested);
    }

    private void updateDiskTooltip(DiskUsage usage) {
        String value = diskLabel.getText();
        if (usage == null) {
            diskTooltip.setText(value + "\n" + i18n.t("shell.diskUnavailable"));
            return;
        }
        String text = i18n.t("shell.diskTooltip",
                ByteSizes.format(usage.totalArchiveBytes(), 1),
                ByteSizes.format(usage.inactiveArchiveBytes(), 1),
                ByteSizes.format(usage.distfilesBytes(), 1));
        if (!usage.complete()) {
            text += "\n" + i18n.t("shell.diskIncomplete");
        }
        diskTooltip.setText(value + "\n" + text);
    }

    /**
     * Footer wiring for #55: icon, the height-driven card collapse and the version row. The card
     * hides and unmanages below {@link #SIDEBAR_CARD_MIN_HEIGHT} so the nav never clips; remove the
     * two bindings to make it always visible again.
     */
    private void installSidebarFooter() {
        masterDetailTitle.setGraphic(Icons.of(Feather.SIDEBAR));
        markerLegendTitle.setGraphic(Icons.of(Feather.INFO));
        BooleanBinding cardFits = sidebar.heightProperty().greaterThan(SIDEBAR_CARD_MIN_HEIGHT)
                .and(state.sidebarVisible());
        masterDetailCard.visibleProperty().bind(cardFits);
        masterDetailCard.managedProperty().bind(cardFits);
        // The legend sits above the hint card and collapses first, so short windows never squeeze
        // the navigation above it.
        BooleanBinding legendFits = sidebar.heightProperty()
                .greaterThan(SIDEBAR_LEGEND_MIN_HEIGHT)
                .and(state.sidebarVisible());
        markerLegendCard.visibleProperty().bind(legendFits);
        markerLegendCard.managedProperty().bind(legendFits);
    }

    /**
     * One shared sidebar visibility (#94): the header toggle, the View menu item and the narrow
     * auto-hide all write {@link AppState#sidebarVisible()}; the sidebar only binds to it.
     */
    private void installSidebarToggle() {
        sidebarToggle.setGraphic(Icons.of(Feather.SIDEBAR));
        Tooltip.install(sidebarToggle, sidebarTooltip);
        // Collapsing never hides the navigation: the sidebar folds to an icon rail (#135). Only
        // the labels and the footer leave, so every destination keeps its tooltip and shortcut.
        libraryLabel.visibleProperty().bind(state.sidebarVisible());
        libraryLabel.managedProperty().bind(state.sidebarVisible());
        sidebarFooterRow.visibleProperty().bind(state.sidebarVisible());
        sidebarFooterRow.managedProperty().bind(state.sidebarVisible());
        for (NavItemView item : List.of(installedNav, searchNav, guardNav, settingsNav)) {
            item.bindExpanded(state.sidebarVisible());
        }
        sidebar.visibleProperty().bind(state.sidebarVisible().or(sidebarRail));
        sidebar.managedProperty().bind(state.sidebarVisible().or(sidebarRail));
        state.sidebarVisible().addListener((obs, old, expanded) -> applySidebarMode());
        applySidebarMode();
    }

    /**
     * Expanded, rail or hidden: a manual collapse keeps 56 px of icons, while the narrow breakpoint
     * still hides the sidebar because the inspector needs that width.
     */
    private void applySidebarMode() {
        boolean expanded = state.sidebarVisible().get();
        boolean narrow = lastSceneWidth > 0
                && LayoutBreakpoint.of(lastSceneWidth) == LayoutBreakpoint.NARROW;
        boolean rail = !expanded && !narrow;
        sidebarRail.set(rail);
        applySidebarRail(rail);
    }

    /** Rail mode pins the width so the icon column never drifts with the labels. */
    private void applySidebarRail(boolean rail) {
        sidebar.getStyleClass().remove("rail");
        if (rail) {
            sidebar.getStyleClass().add("rail");
            sidebar.setMinWidth(SIDEBAR_RAIL_WIDTH);
            sidebar.setPrefWidth(SIDEBAR_RAIL_WIDTH);
            sidebar.setMaxWidth(SIDEBAR_RAIL_WIDTH);
        } else {
            sidebar.setMinWidth(Region.USE_COMPUTED_SIZE);
            sidebar.setPrefWidth(Region.USE_COMPUTED_SIZE);
            sidebar.setMaxWidth(Region.USE_COMPUTED_SIZE);
        }
    }

    /** Header toggle: a manual choice wins over the narrow auto-hide until the next crossing. */
    @FXML
    private void onSidebarToggle() {
        sidebarAutoHidden = false;
        state.sidebarVisible().set(!state.sidebarVisible().get());
    }

    /**
     * Below the narrow breakpoint the sidebar would squeeze the content; hide it once. Returning to
     * 720 px or more restores only a sidebar this method hid, never one the user hid by hand.
     */
    private void applySidebarWidth(double sceneWidth) {
        if (sceneWidth <= 0) {
            return;
        }
        lastSceneWidth = sceneWidth;
        boolean narrow = LayoutBreakpoint.of(sceneWidth) == LayoutBreakpoint.NARROW;
        if (narrow && state.sidebarVisible().get()) {
            sidebarAutoHidden = true;
            state.sidebarVisible().set(false);
        } else if (!narrow && sidebarAutoHidden) {
            sidebarAutoHidden = false;
            state.sidebarVisible().set(true);
        }
        applySidebarMode();
    }

    /**
     * Status priority at narrow widths (#124): keep MacPorts, the installed count and disk usage at
     * full width; drop the optional prefix, index state and last-refresh stamp together with their
     * preceding separators. Order: MacPorts → installed count → disk → prefix → index → refresh.
     */
    private void applyStatusPriority(double sceneWidth) {
        if (sceneWidth <= 0) {
            return;
        }
        boolean narrow = sceneWidth < LayoutBreakpoint.COMPACT_MIN_WIDTH;
        statusNarrow.set(narrow);
        setStatusShown(prefixLabel, !narrow);
        setStatusShown(prefixSeparator, !narrow);
        setStatusShown(indexSyncButton, !narrow);
        setStatusShown(indexSeparator, !narrow);
    }

    private static void setStatusShown(javafx.scene.Node node, boolean shown) {
        if (node == null) {
            return;
        }
        node.setVisible(shown);
        node.setManaged(shown);
    }

    /** Same string as the header pill and About dialog; blank metadata hides the version label. */
    private void updateSidebarVersion() {
        String version = HeaderIdentity.versionText(AboutModel.currentVersion());
        boolean present = !version.isEmpty();
        sidebarVersionLabel.setText(version);
        sidebarVersionLabel.setVisible(present);
        sidebarVersionLabel.setManaged(present);
        sidebarVersionLabel.setAccessibleText(present
                ? sidebarProductLabel.getText() + " " + version
                : sidebarProductLabel.getText());
    }

    /** Relative label from the current stamp and locale; never touches the filesystem. */
    private String indexText() {
        return IndexSyncText.render(state.indexStamp().get(), Instant.now(),
                i18n.messages(), i18n.localeValue()).label();
    }

    /** Keeps the tooltip, accessible text and warn class aligned with the rendered label. */
    private void updateIndexSync() {
        indexView = IndexSyncText.render(state.indexStamp().get(), Instant.now(),
                i18n.messages(), i18n.localeValue());
        indexTooltip.setText(indexView.tooltip());
        indexSyncButton.setAccessibleText(indexView.label());
        indexSyncButton.getStyleClass().remove("warn");
        if (indexView.outdated()) {
            indexSyncButton.getStyleClass().add("warn");
        }
    }

    /** One in-flight probe; refresh actions coalesce instead of queueing. FX thread only. */
    private void refreshIndex() {
        if (indexInFlight) {
            return;
        }
        indexInFlight = true;
        indexPort.newest().whenComplete((stamp, error) -> Platform.runLater(() -> {
            indexInFlight = false;
            state.indexStamp().set(error == null && stamp != null ? stamp.orElse(null) : null);
        }));
    }

    /**
     * Tray or Dock minimised: stop the transient shell work and drop the cached routes that are not
     * on screen. The active route clears its own data through {@link WindowLifecycle}; the tray
     * counters live in {@link AppState}, so the menu bar keeps showing them.
     */
    @Override
    public void windowHidden() {
        toastHost.dismissAll();
        if (operationSheet != null) {
            operationSheet.windowHidden();
        }
        if (route != Route.SEARCH) {
            releaseView(searchView);
            searchView = null;
            searchToolbar = null;
        }
        if (route != Route.SETTINGS) {
            releaseView(settingsView);
            settingsView = null;
        }
    }

    @Override
    public void windowShown() {
        if (operationSheet != null) {
            operationSheet.windowShown();
        }
    }

    private void releaseView(Parent view) {
        if (view != null) {
            viewLoader.releaseView(view);
        }
    }

    @Override
    public void close() {
        if (shortcuts != null) {
            shortcuts.detach();
        }
        i18n.locale().removeListener(localeListener);
        state.modals().detach(modalHost);
        modalHost.dispose();
        if (operationSheet != null) {
            state.operations().detach(operationSheet);
            operationSheet.dispose();
            operationSheet = null;
        }
        state.toasts().detach(toastHost);
        toastHost.dispose();
    }

    private enum Route {
        PORTS, SEARCH, GUARD, SETTINGS
    }
}
