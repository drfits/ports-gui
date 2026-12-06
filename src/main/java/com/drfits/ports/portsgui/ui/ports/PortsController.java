package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.backend.DiskUsagePort;
import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.backend.RunningProcess;
import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.config.SettingsService;
import com.drfits.ports.portsgui.config.UpdateCheckMode;
import com.drfits.ports.portsgui.core.ByteSizes;
import com.drfits.ports.portsgui.core.BaseOutdatedDetector;
import com.drfits.ports.portsgui.core.DiskUsage;
import com.drfits.ports.portsgui.core.FetchLogParser;
import com.drfits.ports.portsgui.core.FailureTail;
import com.drfits.ports.portsgui.core.InstallDateResolver;
import com.drfits.ports.portsgui.core.InstallDateText;
import com.drfits.ports.portsgui.core.InstallRequest;
import com.drfits.ports.portsgui.core.LineRing;
import com.drfits.ports.portsgui.core.LruCache;
import com.drfits.ports.portsgui.core.MacPortsCommands;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.MessageRef;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.HomebrewConflicts;
import com.drfits.ports.portsgui.core.MigrationDetector;
import com.drfits.ports.portsgui.core.MyAppsProfile;
import com.drfits.ports.portsgui.core.OperationExit;
import com.drfits.ports.portsgui.core.OutdatedPorts;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortDependencyParser;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortMonogram;
import com.drfits.ports.portsgui.core.PrefixLayout;
import com.drfits.ports.portsgui.core.PrivilegeOutcome;
import com.drfits.ports.portsgui.core.SelectGroup;
import com.drfits.ports.portsgui.core.SoftwareFolders;
import com.drfits.ports.portsgui.core.VariantTokens;
import com.drfits.ports.portsgui.ui.AppActions;
import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.WindowLifecycle;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.Icons;
import com.drfits.ports.portsgui.ui.LayoutBreakpoint;
import com.drfits.ports.portsgui.ui.ListKeyNavigation;
import com.drfits.ports.portsgui.ui.badges.ShortcutChip;
import com.drfits.ports.portsgui.ui.components.SearchField;
import com.drfits.ports.portsgui.ui.operation.OperationRun;
import com.drfits.ports.portsgui.ui.operation.OperationTitles;
import com.drfits.ports.portsgui.ui.shortcuts.ShortcutMap;
import com.drfits.ports.portsgui.ui.toast.ToastKind;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.skin.TableColumnHeader;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.text.Text;
import javafx.scene.input.PickResult;
import javafx.scene.layout.HBox;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Installed-ports screen. Rendering is binding-only; every CLI call goes through
 * the gateway on a background executor and returns to the FX thread.
 */
public final class PortsController implements AutoCloseable, WindowLifecycle {

    private static final int DETAILS_CACHE_SIZE = 50;

    private final AppState state;
    private final PortsGateway gateway;
    private final DiskUsagePort diskUsagePort;
    private final UrlOpener urlOpener;
    private final AppActions actions;
    private final I18n i18n;
    private final InstallDateResolver installDates;
    private final Supplier<UpdateCheckMode> updateCheckMode;
    private final Runnable refreshCatalogue;
    private final SettingsService settings;
    private final BooleanProperty operationBusy = new SimpleBooleanProperty(false);
    private final LruCache<String, PortDetails> detailsCache = new LruCache<>(DETAILS_CACHE_SIZE);
    /** Build dates and origins for the cached details; keeps a re-open off the FX disk path. */
    private final LruCache<String, BuildFacts> buildFactsCache =
            new LruCache<>(DETAILS_CACHE_SIZE);
    private final PauseTransition detailsDebounce = new PauseTransition(Duration.millis(150));
    /** True when the installed list was loaded before the window hid, so it is restored on show. */
    private boolean reloadOnShown;
    private final Tooltip cleanTooltip = new Tooltip();
    private final Tooltip checkUpdatesTooltip = new Tooltip();
    private final Tooltip migrationLockTooltip = new Tooltip();
    private final Tooltip updateAllTooltip = new Tooltip();
    private final FontIcon refreshIcon = Icons.of(Feather.REFRESH_CW);
    private final FontIcon downloadIcon = Icons.of(Feather.DOWNLOAD);
    private final FontIcon trashIcon = Icons.of(Feather.TRASH_2);
    private final ProgressIndicator checkSpinner = toolbarSpinner();
    private final ProgressIndicator updateSpinner = toolbarSpinner();
    private final Tooltip requestedOnlyTooltip = new Tooltip();
    private final Tooltip activeOnlyTooltip = new Tooltip();
    private final Tooltip installedViewTooltip = new Tooltip();
    private final Tooltip outdatedViewTooltip = new Tooltip();
    private final ToggleGroup viewGroup = new ToggleGroup();
    private final InvalidationListener localeListener = observable -> retranslate();

    private DiskScanScheduler diskScanScheduler;

    private FilteredList<PortRow> filtered;
    private FilteredList<PortRow> outdatedFiltered;
    private SortedList<PortRow> sorted;
    private SortedList<PortRow> outdatedSorted;
    /** Last column the user sorted, so a third header click can return to ascending. */
    private TableColumn<PortRow, ?> lastSortColumn;
    private boolean restoringDefaultOrder;
    private boolean sortCycleQueued;
    private boolean applyingViewMode;
    private RunningProcess runningProcess;
    private boolean stopRequested;
    private PortInspector inspector;
    private Set<String> installedNames = Set.of();
    /** Names from the already-fetched requested scope; drives the default group order. */
    private Set<String> requestedNames = Set.of();
    /** False while the requested scope is unknown; the context menu then hides its toggle. */
    private boolean requestedKnown;
    private PortRow pendingDetailsRow;
    /** Live row context menu; the shell Escape chain closes it (#86). */
    private ContextMenu rowContextMenu;
    /** Scene whose press/scroll filters this view owns; null while the view is detached. */
    private Scene menuHookScene;
    /** Main window whose focus loss hides the row menu; same lifetime as {@link #menuHookScene}. */
    private Window menuHookWindow;
    private final EventHandler<MouseEvent> menuOutsidePress = event -> dismissContextMenu();
    private final EventHandler<ScrollEvent> menuOutsideScroll = event -> dismissContextMenu();
    private final ChangeListener<Window> menuSceneWindow =
            (obs, previous, window) -> bindMenuWindow(window);
    private final ChangeListener<Boolean> menuWindowFocus = (obs, wasFocused, focused) -> {
        if (!focused) {
            // Deferred: a popup may take focus for its own key handling right after showing.
            Platform.runLater(this::dismissMenuIfFocusLeftApp);
        }
    };
    private final EventHandler<WindowEvent> windowHiddenHandler = event -> dismissContextMenu();
    private boolean menuHooksDisposed;
    /** Single pending inspector-navigation target; a newer click overwrites, never queues. */
    private String pendingNavigation;
    /** Build captured by {@link #runUninstall}; read on success to keep the inspector open. */
    private PortRow pendingUninstallRow;
    private int inspectorRequest;
    private boolean refreshQueued;
    private boolean refreshQueuedExplicit;
    /** Busy labels for the update actions (#38): which explicit action owns the progress window. */
    private boolean checkRunning;
    private boolean updateRunning;
    /** Check for Updates owns the next refresh's result toast instead of the generic one (#117). */
    private boolean updateCheckResultPending;
    /** Adaptive toolbar (#109): icon-only mode plus the measured expanded widths behind it. */
    private boolean toolbarCompact;
    private double cleanExpandedWidth;
    private double updateExpandedWidth;
    /** One My Apps file dialog / read at a time; a second menu click is ignored. */
    private boolean profileBusy;
    private List<SelectGroup> selectGroups = List.of();
    private boolean selectGroupsLoaded;
    private boolean selectGroupsFailed;
    private CompletableFuture<SelectLoad> selectGroupsFuture;
    /** Last successful {@code port outdated} map; authoritative keys for badges and pruning. */
    private Map<String, String> outdatedUpdates = Map.of();
    /** Bounded {@code name → short description} display cache; filled off the FX thread. */
    private Map<String, String> descriptions = Map.of();
    /** Bounded Homebrew conflict binary names; one detection per controller, never per cell. */
    private Set<String> homebrewBinaries = Set.of();
    /** Guards against a slower description answer overwriting a newer request. */
    private int descriptionRequest;
    private boolean homebrewRequested;

    /** Shared inspector visibility (#87); the #62 rail and the View menu read one property. */
    private final BooleanProperty inspectorOpen;
    /** Scene-width breakpoint (#94); every responsive decision reads this one value. */
    private final ObjectProperty<LayoutBreakpoint> breakpoint =
            new SimpleObjectProperty<>(this, "breakpoint", LayoutBreakpoint.WIDE);
    private final ChangeListener<Number> sceneWidthListener =
            (obs, old, width) -> applyBreakpoint(LayoutBreakpoint.of(width.doubleValue()));
    /** Bounded per-port inspector scroll offsets; access-ordered so the oldest entry goes first. */
    private final Map<String, Double> inspectorScrollPositions =
            new LinkedHashMap<>(16, 0.75f, true);
    private String inspectorScrollKey;
    private final Tooltip inspectorCollapseTooltip = new Tooltip();
    private final Tooltip inspectorOpenTooltip = new Tooltip();
    private final Tooltip inspectorNameTooltip = new Tooltip();
    private static final int MAX_INSPECTOR_SCROLL_POSITIONS = 64;
    /** Declared narrow column floors; only scaled down when the viewport is smaller than their sum. */
    private static final double[] NARROW_COLUMN_MIN = {120, 100, 78};
    private static final double NARROW_COLUMN_MIN_SUM = 298;
    private static final double WIDE_VERSION_WIDTH = 190;
    /** 96 px of date plus the 22 px the row-action overlay reserves on every row. */
    private static final double WIDE_INSTALLED_WIDTH = 130;
    /** Width the hover/selection overlay keeps clear on the right of the date. */
    private static final double ACTIONS_RESERVE = 22;
    private static final double WIDE_PORT_MIN = 54;
    private static final double TABLE_BORDER_INSET = 2;
    private boolean applyingColumnFit;

    @FXML
    private FlowPane portsToolbar;
    @FXML
    private HBox viewSwitch;
    @FXML
    private FlowPane scopeRow;
    @FXML
    private SearchField filterSearch;
    @FXML
    private TextField filterField;
    @FXML
    private CheckBox requestedOnlyCheck;
    @FXML
    private CheckBox activeOnlyCheck;
    @FXML
    private Region toolbarSpacerLeft;
    @FXML
    private Region toolbarSpacer;
    @FXML
    private Button checkUpdatesButton;
    @FXML
    private Button cleanButton;
    @FXML
    private Button updateAllButton;
    @FXML
    private VBox migrationBanner;
    @FXML
    private Label migrationReasonLabel;
    @FXML
    private Button recheckButton;
    @FXML
    private Button migrateButton;
    @FXML
    private TableView<PortRow> portsTable;
    @FXML
    private ScrollPane inspectorScroll;
    @FXML
    private VBox inspectorPane;
    @FXML
    private Label inspectorName;
    @FXML
    private Button inspectorCollapseButton;
    @FXML
    private VBox inspectorRail;
    @FXML
    private Button inspectorOpenButton;
    @FXML
    private Label inspectorRailLabel;
    @FXML
    private VBox inspectorActions;
    @FXML
    private VBox inspectorSummaryRow;
    @FXML
    private HBox inspectorButtonRow;
    @FXML
    private Region inspectorActionSpacer;
    @FXML
    private Button inspectorCancelButton;
    @FXML
    private Button inspectorApplyButton;
    @FXML
    private Label inspectorChangeSummary;
    @FXML
    private TableColumn<PortRow, PortRow> portColumn;
    @FXML
    private TableColumn<PortRow, String> versionColumn;
    @FXML
    private TableColumn<PortRow, String> installedDateColumn;
    @FXML
    private ToggleButton installedViewButton;
    @FXML
    private ToggleButton outdatedViewButton;
    @FXML
    private Label migrationTitleLabel;
    @FXML
    private ProgressIndicator busyIndicator;
    @FXML
    private VBox emptyState;
    @FXML
    private Label emptyStateIcon;
    @FXML
    private Label emptyStateTitle;
    @FXML
    private Label emptyStateText;
    @FXML
    private Button emptyStateAction;

    public PortsController(AppState state, PortsGateway gateway, DiskUsagePort diskUsagePort,
                           UrlOpener urlOpener, AppActions actions, I18n i18n) {
        this(state, gateway, diskUsagePort, urlOpener, actions, i18n,
                InstallDateResolver.unavailable());
    }

    /** Date-resolver seam: production passes the MacPorts software root, tests may fake it. */
    public PortsController(AppState state, PortsGateway gateway, DiskUsagePort diskUsagePort,
                           UrlOpener urlOpener, AppActions actions, I18n i18n,
                           InstallDateResolver installDates) {
        this(state, gateway, diskUsagePort, urlOpener, actions, i18n, installDates,
                () -> UpdateCheckMode.SYNC);
    }

    /** Update-check seam: the settings mode is read at click time, never cached (#38). */
    public PortsController(AppState state, PortsGateway gateway, DiskUsagePort diskUsagePort,
                           UrlOpener urlOpener, AppActions actions, I18n i18n,
                           InstallDateResolver installDates,
                           Supplier<UpdateCheckMode> updateCheckMode) {
        this(state, gateway, diskUsagePort, urlOpener, actions, i18n, installDates,
                updateCheckMode, null);
    }

    /**
     * Full seam: {@code settings} supplies the persisted last successful sync run (#9); a
     * {@code null} service keeps the dialog's honest never-run state and records nothing.
     */
    public PortsController(AppState state, PortsGateway gateway, DiskUsagePort diskUsagePort,
                           UrlOpener urlOpener, AppActions actions, I18n i18n,
                           InstallDateResolver installDates,
                           Supplier<UpdateCheckMode> updateCheckMode, SettingsService settings) {
        this(state, gateway, diskUsagePort, urlOpener, actions, i18n, installDates,
                updateCheckMode, settings, () -> { });
    }

    /**
     * Production seam: {@code refreshCatalogue} re-checks the PortIndex fingerprint after a
     * refresh or a successful sync, so a changed index rebuilds the disk cache without a restart.
     */
    public PortsController(AppState state, PortsGateway gateway, DiskUsagePort diskUsagePort,
                           UrlOpener urlOpener, AppActions actions, I18n i18n,
                           InstallDateResolver installDates,
                           Supplier<UpdateCheckMode> updateCheckMode, SettingsService settings,
                           Runnable refreshCatalogue) {
        this.state = state;
        this.inspectorOpen = state.inspectorOpen();
        this.gateway = gateway;
        this.diskUsagePort = diskUsagePort;
        this.urlOpener = urlOpener;
        this.actions = actions;
        this.i18n = i18n;
        this.installDates = installDates == null
                ? InstallDateResolver.unavailable()
                : installDates;
        this.updateCheckMode = updateCheckMode == null
                ? () -> UpdateCheckMode.SYNC
                : updateCheckMode;
        this.settings = settings;
        this.refreshCatalogue = refreshCatalogue == null ? () -> { } : refreshCatalogue;
    }

    @FXML
    private void initialize() {
        operationBusy.bind(state.operation().running());
        actions.bind(this::onCheckForUpdates, this::onPrefetch, this::showOperationLog);
        actions.bindSelfupdate(this::onSelfupdate);
        actions.bindInstalledActions(this::refresh, this::navigateTo);
        actions.bindInstalledOrder(this::restoreDefaultOrder);
        actions.bindMyAppsProfile(this::onExportMyApps, this::onImportMyApps);
        actions.bindPorts(this::onClean, this::onUpdateAll, this::onUpgrade, this::onActivate,
                this::onUninstall, this::onFocusSearch);
        actions.bindContextMenuDismiss(this::dismissContextMenu);
        configureToolbarTooltip(cleanTooltip);
        configureToolbarTooltip(checkUpdatesTooltip);
        configureToolbarTooltip(migrationLockTooltip);
        configureToolbarTooltip(updateAllTooltip);
        filterField = filterSearch.textField();
        filterSearch.setInputId("filterField");
        checkUpdatesButton.setGraphic(refreshIcon);
        checkUpdatesButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        checkUpdatesButton.setTooltip(checkUpdatesTooltip);
        cleanButton.setGraphic(trashIcon);
        cleanButton.setTooltip(cleanTooltip);
        updateAllButton.setGraphic(downloadIcon);
        updateAllButton.setTooltip(updateAllTooltip);
        emptyStateIcon.setGraphic(Icons.of(Feather.BOX));
        installFilterTooltip(requestedOnlyCheck, requestedOnlyTooltip);
        installFilterTooltip(activeOnlyCheck, activeOnlyTooltip);
        bindToolbarSpacer();
        bindToolbarAdaptive();
        installResponsiveChrome();
        bindBreakpoint();
        bindMenuDismissal();

        diskScanScheduler = new DiskScanScheduler(diskUsagePort, Platform::runLater,
                usage -> state.diskUsage().set(usage),
                scanning -> state.diskScanning().set(scanning));

        configureColumns();
        portsTable.setRowFactory(table -> new PortRowCell());
        portsTable.setFixedCellSize(34);
        portsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        installTableClip();
        portsTable.widthProperty().addListener(
                (obs, old, width) -> applyColumnFit(width.doubleValue()));
        portsTable.skinProperty().addListener(
                (obs, old, skin) -> Platform.runLater(this::installHeaderTooltips));
        portsTable.needsLayoutProperty().addListener((obs, was, needed) -> {
            if (!needed) {
                installHeaderTooltips();
            }
        });

        filtered = new FilteredList<>(state.ports(), this::visible);
        outdatedFiltered = new FilteredList<>(state.outdatedRows(), this::visibleInUpdates);
        sorted = new SortedList<>(filtered);
        outdatedSorted = new SortedList<>(outdatedFiltered);
        portsTable.setItems(sorted);
        // The comparators run on the SortedList; the table only owns the arrow and the click cycle.
        portsTable.setSortPolicy(table -> true);
        portsTable.getSortOrder().addListener(
                (ListChangeListener<TableColumn<PortRow, ?>>) change -> applySortOrder());
        configureViewSwitch();

        portsTable.addEventFilter(MouseEvent.MOUSE_PRESSED, this::onTablePressed);
        portsTable.addEventFilter(KeyEvent.KEY_PRESSED, this::onTableKeyPressed);
        inspector = new PortInspector(new InspectorActions(), state.loading().or(operationBusy),
                state.migrationRequired(), i18n);
        inspectorScroll.setContent(inspector);
        inspectorCollapseButton.setGraphic(Icons.of(Feather.CHEVRON_RIGHT));
        inspectorName.setTooltip(inspectorNameTooltip);
        inspectorOpenButton.setGraphic(Icons.of(Feather.SIDEBAR));
        Tooltip.install(inspectorCollapseButton, inspectorCollapseTooltip);
        Tooltip.install(inspectorOpenButton, inspectorOpenTooltip);
        BooleanBinding inspectorExpanded = Bindings.createBooleanBinding(
                () -> inspectorOpen.get() && !collapsedForSidebar(), breakpoint, inspectorOpen,
                state.sidebarVisible());
        inspectorPane.visibleProperty().bind(inspectorExpanded);
        inspectorPane.managedProperty().bind(inspectorExpanded);
        inspectorScroll.visibleProperty().bind(inspectorExpanded);
        inspectorScroll.managedProperty().bind(inspectorExpanded);
        inspectorRail.visibleProperty().bind(inspectorExpanded.not());
        inspectorRail.managedProperty().bind(inspectorExpanded.not());
        // A rail that is already showing a collapsed-open inspector has nothing to reopen.
        inspectorOpenButton.visibleProperty().bind(inspectorOpen.not());
        inspectorOpenButton.managedProperty().bind(inspectorOpen.not());
        BooleanBinding dirty = Bindings.createBooleanBinding(
                () -> inspector.changeProperty().get() != PortInspector.Change.NONE,
                inspector.changeProperty());
        // The bar is pinned for good: a bar that appears on the first edit would shrink the scroll
        // body and jump the inspector content. Verbs are inert until there is something to commit.
        BooleanBinding barLocked = state.loading().or(operationBusy)
                .or(state.migrationRequired()).or(dirty.not());
        inspectorApplyButton.disableProperty().bind(barLocked);
        inspectorCancelButton.disableProperty().bind(barLocked);
        inspectorCancelButton.setMinWidth(Region.USE_PREF_SIZE);
        inspectorApplyButton.setMinWidth(Region.USE_PREF_SIZE);
        inspectorChangeSummary.setTextOverrun(OverrunStyle.ELLIPSIS);
        inspector.changeProperty().addListener(
                (obs, old, value) -> updateInspectorChangeSummary());
        relocalizeInspectorBar();
        layoutInspectorActions(false);
        detailsDebounce.setOnFinished(event -> {
            PortRow pending = pendingDetailsRow;
            pendingDetailsRow = null;
            if (pending != null) {
                fetchDetails(pending);
            }
        });
        portsTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, row) -> onInspectorSelectionChanged(row));

        filterField.textProperty().bindBidirectional(state.filter());
        requestedOnlyCheck.selectedProperty().bindBidirectional(state.requestedOnly());        activeOnlyCheck.selectedProperty().bindBidirectional(state.activeOnly());
        state.filter().addListener((obs, old, value) -> refilter());
        state.activeOnly().addListener((obs, old, value) -> refilter());
        state.requestedOnly().addListener((obs, old, value) -> {
            refilter();
            refresh();
        });

        // Always managed: the indicator reserves its slot so the row never reflows while loading.
        busyIndicator.visibleProperty().bind(state.loading());
        requestedOnlyCheck.disableProperty().bind(state.loading().or(operationBusy));
        BooleanBinding showEmpty = Bindings.createBooleanBinding(() -> {
            if (state.loading().get()) {
                return false;
            }
            return state.outdatedView().get() ? outdatedFiltered.isEmpty() : filtered.isEmpty();
        }, filtered, outdatedFiltered, state.loading(), state.outdatedView());
        emptyState.visibleProperty().bind(showEmpty);
        emptyState.managedProperty().bind(showEmpty);

        state.ports().addListener((ListChangeListener<PortRow>) change -> updateEmptyText());
        state.outdatedRows().addListener(
                (ListChangeListener<PortRow>) change -> updateEmptyText());
        state.macPortsStatus().addListener((obs, old, value) -> updateEmptyText());

        bindActions();
        bindClean();
        bindMigration();
        installAccelerators();
        fitInspectorHeaderLabels();
        i18n.locale().addListener(localeListener);
        retranslate();

        // Defer the first CLI call until after the screen has painted.
        Platform.runLater(() -> {
            installHeaderTooltips();
            refresh();
        });
    }

    /** Toolbar tooltips share one bounded width so long localized copy wraps, never clips. */
    private static void configureToolbarTooltip(Tooltip tooltip) {
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(340);
    }

    /** Small in-button busy indicator (#109); both update actions own one. */
    private static ProgressIndicator toolbarSpinner() {
        ProgressIndicator spinner = new ProgressIndicator(-1);
        spinner.setPrefSize(13, 13);
        spinner.setMinSize(13, 13);
        spinner.setMaxSize(13, 13);
        spinner.getStyleClass().add("toolbar-spinner");
        return spinner;
    }

    /** One shared tooltip per filter checkbox; long sentences wrap inside a fixed width. */
    private static void installFilterTooltip(CheckBox check, Tooltip tooltip) {
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(420);
        check.setTooltip(tooltip);
    }

    /**
     * Single-row toolbar (#59, #109): the spacers absorb the leftover width so the three update
     * actions sit on the right at normal widths, and collapse to zero so the FlowPane wraps only
     * when even icon-only buttons cannot fit. While the text labels are shown the spacer reserves
     * their measured expanded widths, so the row cannot wrap before the compact switch lands.
     */
    private void bindToolbarSpacer() {
        // The filter's centre sits on the toolbar's centre, so switching to Search; whose toolbar
        // holds the same field between two equal growers, never moves the query horizontally
        // (#140). The leftover width still goes to the two spacers, so the actions stay flush
        // right and the FlowPane wraps only when the content genuinely does not fit.
        DoubleBinding leftover = Bindings.createDoubleBinding(() -> {
            double available = portsToolbar.getWidth() - portsToolbar.getInsets().getLeft()
                    - portsToolbar.getInsets().getRight() - usedToolbarWidth() - 1;
            return Math.max(0, available);
        }, portsToolbar.widthProperty(), portsToolbar.needsLayoutProperty(),
                viewSwitch.widthProperty(),
                checkUpdatesButton.widthProperty(), cleanButton.textProperty(),
                updateAllButton.textProperty());
        DoubleBinding left = Bindings.createDoubleBinding(() -> {
            double content = portsToolbar.getWidth() - portsToolbar.getInsets().getLeft()
                    - portsToolbar.getInsets().getRight() - 1;
            double fieldWidth = filterSearch.getWidth() > 0
                    ? filterSearch.getWidth() : filterSearch.prefWidth(-1);
            double gaps = 2 * portsToolbar.getHgap();
            double centred = content / 2 - fieldWidth / 2 - viewSwitch.getWidth() - gaps;
            return Math.max(0, Math.min(leftover.get(), centred));
        }, leftover, portsToolbar.widthProperty(), viewSwitch.widthProperty(),
                filterSearch.widthProperty());
        toolbarSpacerLeft.prefWidthProperty().bind(left);
        toolbarSpacer.prefWidthProperty().bind(leftover.subtract(left));
    }

    /** Re-evaluates the icon-only switch whenever width, labels, data or locale can move it. */
    private void bindToolbarAdaptive() {
        InvalidationListener listener = observable -> updateToolbarCompact();
        portsToolbar.widthProperty().addListener(listener);
        portsToolbar.needsLayoutProperty().addListener(listener);
        i18n.locale().addListener(listener);
        state.outdatedTotal().addListener(listener);
        state.diskUsage().addListener(listener);
        updateToolbarCompact();
    }

    /**
     * Geometry guards (#94): a VBox must never compress the content bar or the wrapping toolbar
     * below their content height, and the table may shrink instead of pushing the HBox past width.
     */
    private void installResponsiveChrome() {
        scopeRow.setMinHeight(Region.USE_PREF_SIZE);
        portsToolbar.setMinWidth(0);
        // TableView's default 400 px pref would push the VBox into squeezing the toolbar below
        // its wrapped height; the table grows into the leftover space instead.
        portsTable.setMinWidth(0);
        portsTable.setMinHeight(0);
        portsTable.setPrefHeight(0);
    }

    /**
     * At the narrow width a visible sidebar plus an open inspector would squeeze the table under
     * its 308 px budget; the inspector then collapses to the rail. Without a shell sidebar (route
     * fixtures) the inspector stays open, so 560 px keeps the 220 px pane.
     */
    private boolean collapsedForSidebar() {
        if (breakpoint.get() != LayoutBreakpoint.NARROW || !state.sidebarVisible().get()) {
            return false;
        }
        Scene scene = portsTable.getScene();
        if (scene == null) {
            return false;
        }
        Node sidebar = scene.lookup("#sidebar");
        return sidebar != null && sidebar.isVisible() && sidebar.isManaged();
    }

    /** One scene-width listener, moved with the view when a route swap detaches it. */
    private void bindBreakpoint() {        portsTable.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (oldScene != null) {
                oldScene.widthProperty().removeListener(sceneWidthListener);
            }
            if (scene != null) {
                scene.widthProperty().addListener(sceneWidthListener);
                applyBreakpoint(LayoutBreakpoint.of(scene.getWidth()));
            }
        });
        if (portsTable.getScene() != null) {
            portsTable.getScene().widthProperty().addListener(sceneWidthListener);
            applyBreakpoint(LayoutBreakpoint.of(portsTable.getScene().getWidth()));
        }
    }

    /**
     * One window-level dismissal seam (#96): any press or scroll in the owner scene hides the live
     * row menu; the popup owns its own scene, so in-menu clicks never reach these filters. Hooks
     * move with the view when a route swap detaches it; hiding the window only closes the menu, so
     * the tray reopen (#15) keeps working, and {@link #close()} removes every hook.
     */
    private void bindMenuDismissal() {
        portsTable.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (oldScene != null) {
                detachMenuHooks(oldScene);
            }
            if (scene != null) {
                attachMenuHooks(scene);
            }
        });
        if (portsTable.getScene() != null) {
            attachMenuHooks(portsTable.getScene());
        }
    }

    private void attachMenuHooks(Scene scene) {
        if (menuHooksDisposed) {
            return;
        }
        menuHookScene = scene;
        scene.addEventFilter(MouseEvent.MOUSE_PRESSED, menuOutsidePress);
        scene.addEventFilter(ScrollEvent.SCROLL, menuOutsideScroll);
        scene.windowProperty().addListener(menuSceneWindow);
        bindMenuWindow(scene.getWindow());
    }

    /** Removes every hook; called on route detach and on view teardown. */
    private void detachMenuHooks(Scene scene) {
        dismissContextMenu();
        scene.removeEventFilter(MouseEvent.MOUSE_PRESSED, menuOutsidePress);
        scene.removeEventFilter(ScrollEvent.SCROLL, menuOutsideScroll);
        scene.windowProperty().removeListener(menuSceneWindow);
        bindMenuWindow(null);
        if (menuHookScene == scene) {
            menuHookScene = null;
        }
    }

    /** Focus loss hides the menu unless the popup itself owns focus (it may, for key handling). */
    private void dismissMenuIfFocusLeftApp() {
        ContextMenu menu = rowContextMenu;
        if (menu == null || !menu.isShowing()) {
            return;
        }
        Scene popupScene = menu.getScene();
        Window popup = popupScene == null ? null : popupScene.getWindow();
        if (popup != null && popup.isFocused()) {
            return;
        }
        dismissContextMenu();
    }

    private void bindMenuWindow(Window window) {
        if (menuHookWindow != null) {
            menuHookWindow.focusedProperty().removeListener(menuWindowFocus);
            menuHookWindow.removeEventHandler(WindowEvent.WINDOW_HIDING, windowHiddenHandler);
            menuHookWindow = null;
        }
        if (window != null) {
            menuHookWindow = window;
            window.focusedProperty().addListener(menuWindowFocus);
            window.addEventHandler(WindowEvent.WINDOW_HIDING, windowHiddenHandler);
        }
    }

    /** Unhooks everything; safe to call more than once. */
    private void disposeMenuHooks() {
        menuHooksDisposed = true;
        if (menuHookScene != null) {
            detachMenuHooks(menuHookScene);
        } else {
            bindMenuWindow(null);
            dismissContextMenu();
        }
    }

    /** Applies the final breakpoint once; crossing two thresholds in one drag lands only here. */
    private void applyBreakpoint(LayoutBreakpoint next) {
        if (next == null || next == breakpoint.get()) {
            return;
        }
        breakpoint.set(next);
        updateToolbarCompact();
        applyColumnFit(portsTable.getWidth());
        layoutInspectorActions(next == LayoutBreakpoint.NARROW);
        portsTable.refresh();
        portsToolbar.requestLayout();
    }

    /**
     * Applies {@link ToolbarFitPolicy} to the two adaptive actions (Reclaim and Update All) using
     * measured expanded widths. The refresh symbol is always icon-only. Text, tooltips and
     * accessible names stay populated in both modes so icon-only never becomes an unexplained glyph.
     */
    private void updateToolbarCompact() {
        if (portsToolbar == null) {
            return;
        }
        boolean collapsed = breakpoint.get().collapsed();
        if (portsToolbar.getWidth() <= 0) {
            if (collapsed) {
                applyToolbarCompact(true);
            }
            return;
        }
        double required = cleanExpandedWidth + updateExpandedWidth;
        double available = availableForToolbarActions();
        boolean compact = ToolbarFitPolicy.compact(required, available, toolbarCompact,
                ToolbarFitPolicy.EXIT_SLACK);
        applyToolbarCompact(collapsed || compact);
    }

    private void applyToolbarCompact(boolean compact) {
        if (toolbarCompact == compact) {
            return;
        }
        toolbarCompact = compact;
        ContentDisplay display = compact ? ContentDisplay.GRAPHIC_ONLY : ContentDisplay.LEFT;
        for (Button button : toolbarActionButtons()) {
            button.setContentDisplay(display);
        }
        portsToolbar.requestLayout();
    }

    /**
     * Content width left for the three actions after the filter, checkboxes, spinner and gaps.
     * The spacer is excluded because it takes exactly the leftover.
     */
    private double availableForToolbarActions() {
        double content = portsToolbar.getWidth() - portsToolbar.getInsets().getLeft()
                - portsToolbar.getInsets().getRight();
        double others = 0;
        int managed = 0;
        for (Node child : portsToolbar.getChildren()) {
            if (!child.isManaged()) {
                continue;
            }
            managed++;
            if (isToolbarSpacer(child) || isToolbarAction(child)) {
                continue;
            }
            double pref = Math.ceil(child.prefWidth(-1));
            others += child instanceof Region region && region.getWidth() > 0
                    ? Math.max(region.getWidth(), pref)
                    : pref;
        }
        others += Math.max(0, managed - 1) * portsToolbar.getHgap();
        return content - others;
    }

    /** Sum of every managed toolbar child plus the gaps, with the adaptive actions sized by mode. */
    private double usedToolbarWidth() {
        measureToolbarActions();
        double actions = toolbarCompact
                ? liveActionWidth()
                : cleanExpandedWidth + updateExpandedWidth;
        double used = actions;
        int managed = 0;
        for (Node child : portsToolbar.getChildren()) {
            if (!child.isManaged()) {
                continue;
            }
            managed++;
            if (isToolbarSpacer(child) || isToolbarAction(child)) {
                continue;
            }
            double pref = Math.ceil(child.prefWidth(-1));
            used += child instanceof Region region && region.getWidth() > 0
                    ? Math.max(region.getWidth(), pref)
                    : pref;
        }
        used += Math.max(0, managed - 1) * portsToolbar.getHgap();
        return used;
    }

    /** Recomputes the two adaptive expanded widths; called whenever a label or locale changes. */
    private void measureToolbarActions() {
        if (cleanButton == null || updateAllButton == null) {
            return;
        }
        cleanExpandedWidth = measureExpandedWidth(cleanButton);
        updateExpandedWidth = measureExpandedWidth(updateAllButton);
    }

    /** Icon-only width, read from the laid-out buttons (fallback: the measured expanded width). */
    private double liveActionWidth() {
        double total = 0;
        for (Button button : toolbarActionButtons()) {
            double pref = Math.ceil(button.prefWidth(-1));
            total += pref > 0 ? pref : 0;
        }
        return total;
    }

    /**
     * Padding + icon + graphic gap + text, measured from the live button font. Never
     * {@code prefWidth}: that collapses to the icon once compact mode is applied and would make
     * the decision oscillate.
     */
    private static double measureExpandedWidth(Button button) {
        String text = button.getText() == null ? "" : button.getText();
        Text probe = new Text(text);
        probe.setFont(button.getFont());
        double icon = button.getGraphic() == null ? 0 : button.getGraphic().prefWidth(-1);
        double gap = button.getGraphic() == null ? 0 : button.getGraphicTextGap();
        return button.snappedLeftInset() + button.snappedRightInset() + icon + gap
                + Math.ceil(probe.getLayoutBounds().getWidth());
    }

    private List<Button> toolbarActionButtons() {
        return List.of(cleanButton, updateAllButton);
    }

    private boolean isToolbarAction(Node node) {
        return node == cleanButton || node == updateAllButton;
    }

    private boolean isToolbarSpacer(Node node) {
        return node == toolbarSpacer || node == toolbarSpacerLeft;
    }

    private void configureColumns() {
        portColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        portColumn.setCellFactory(column -> new PortCell());
        portColumn.setSortable(true);

        versionColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(cell.getValue().versionLabel()));
        versionColumn.setCellFactory(column -> new VersionCell());
        versionColumn.setSortable(true);

        installedDateColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                InstallDateText.date(cell.getValue().installedAt(), i18n.messages(),
                        i18n.localeValue())));
        installedDateColumn.setCellFactory(column -> new InstalledDateCell());
        installedDateColumn.setSortable(true);
        installedDateColumn.getStyleClass().add("installed-date-column");

        List.of(portColumn, versionColumn, installedDateColumn)
                .forEach(column -> {
                    column.setReorderable(false);
                    column.sortTypeProperty().addListener(
                            (obs, old, type) -> applySortOrder());
                });
    }

    /**
     * Real corner clip (#124): the table skin paints rows and the header square over the CSS
     * radius. A 10 px arc rectangle, inset 1 px so the border stays visible, is re-evaluated by its
     * bound width/height on every resize, so no listener double-fires.
     */
    private void installTableClip() {
        Rectangle clip = new Rectangle();
        clip.setArcWidth(10);
        clip.setArcHeight(10);
        clip.setX(1);
        clip.setY(1);
        clip.widthProperty().bind(Bindings.createDoubleBinding(
                () -> Math.max(0, portsTable.getWidth() - 2), portsTable.widthProperty()));
        clip.heightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.max(0, portsTable.getHeight() - 2), portsTable.heightProperty()));
        portsTable.setClip(clip);
    }

    /**
     * Keeps the four columns inside the real table viewport (#124). The declared narrow floors sum
     * to 308 px, two more than the 306 px viewport at the 560 px window; a constrained policy gives
     * up instead of shrinking, so below that budget the floors are scaled to the measured viewport
     * (table width minus the 1 px border on each side). Above it the declared floors return.
     */
    private void applyColumnFit(double tableWidth) {
        if (portsTable == null || portColumn == null || applyingColumnFit || tableWidth <= 0) {
            return;
        }
        List<TableColumn<PortRow, ?>> columns = List.of(portColumn, versionColumn,
                installedDateColumn);
        double available = Math.max(0,
                tableWidth - TABLE_BORDER_INSET - portsTable.getInsets().getLeft()
                        - portsTable.getInsets().getRight());
        applyingColumnFit = true;
        try {
            if (breakpoint.get() == LayoutBreakpoint.WIDE) {
                // Deterministic wide layout (#124): only Port flexes; the three technical columns
                // keep their prototype widths on first layout and after any resize history.
                // A finite max keeps the constrained policy from handing Port its Double.MAX_VALUE
                // width when the table is wider than the three prototype columns together.
                lockColumn(portColumn, WIDE_PORT_MIN, 340, Math.max(340, available));
                lockColumn(versionColumn, WIDE_VERSION_WIDTH, WIDE_VERSION_WIDTH,
                        WIDE_VERSION_WIDTH);
                lockColumn(installedDateColumn, WIDE_INSTALLED_WIDTH, WIDE_INSTALLED_WIDTH,
                        WIDE_INSTALLED_WIDTH);
            } else {
                portColumn.setMaxWidth(Double.MAX_VALUE);
                portColumn.setPrefWidth(340);
                versionColumn.setMaxWidth(Double.MAX_VALUE);
                versionColumn.setPrefWidth(168);
                installedDateColumn.setMaxWidth(Double.MAX_VALUE);
                installedDateColumn.setPrefWidth(78);
                double scale = available < NARROW_COLUMN_MIN_SUM
                        ? available / NARROW_COLUMN_MIN_SUM : 1;
                double used = 0;
                for (int i = 0; i < columns.size() - 1; i++) {
                    double value = Math.floor(NARROW_COLUMN_MIN[i] * scale);
                    columns.get(i).setMinWidth(Math.max(0, value));
                    used += value;
                }
                // The last column absorbs the rounding remainder so the sum never exceeds the
                // viewport; a constrained policy can then place all four columns.
                columns.get(columns.size() - 1)
                        .setMinWidth(Math.max(0, available - used));
            }
        } finally {
            applyingColumnFit = false;
        }
        portsTable.requestLayout();
    }

    private static void lockColumn(TableColumn<?, ?> column, double min, double pref, double max) {
        column.setMinWidth(min);
        column.setPrefWidth(pref);
        column.setMaxWidth(max);
    }

    /** Full header text in a tooltip so a narrow column never hides its label without a fallback. */
    private void installHeaderTooltips() {
        for (Node node : portsTable.lookupAll(".column-header")) {
            if (node instanceof TableColumnHeader header && header.getTableColumn() != null
                    && header.getProperties().get(Tooltip.class.getName()) == null) {
                Tooltip.install(header, new Tooltip(header.getTableColumn().getText()));
            }
        }
    }

    /** Keeps the header tooltips present and in sync after a locale switch. */
    private void refreshHeaderTooltips() {
        if (portsTable == null) {
            return;
        }
        for (Node node : portsTable.lookupAll(".column-header")) {
            if (node instanceof TableColumnHeader header && header.getTableColumn() != null) {
                Object existing = header.getProperties().get(Tooltip.class.getName());
                if (existing instanceof Tooltip tooltip) {
                    tooltip.setText(header.getTableColumn().getText());
                } else {
                    Tooltip.install(header,
                            new Tooltip(header.getTableColumn().getText()));
                }
            }
        }
    }

    /** One toggle group for the two views; the state property is the single source of truth. */
    private void configureViewSwitch() {
        installedViewButton.setToggleGroup(viewGroup);
        outdatedViewButton.setToggleGroup(viewGroup);
        installedViewButton.setSelected(true);
        Tooltip.install(installedViewButton, installedViewTooltip);
        Tooltip.install(outdatedViewButton, outdatedViewTooltip);
        installedViewButton.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.t("ports.view.installed"), i18n.locale()));
        outdatedViewButton.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.t("ports.view.updatesCount", updateCount()),
                state.outdatedTotal(), i18n.locale()));
        viewGroup.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (applyingViewMode) {
                return;
            }
            if (selected == null) {
                // Clicking the active toggle clears the group: restore the current view.
                applyViewMode(state.outdatedView().get());
                return;
            }
            state.outdatedView().set(selected == outdatedViewButton);
        });
        state.outdatedView().addListener((obs, old, value) -> applyViewMode(value));
        applyViewMode(state.outdatedView().get());
    }

    private void applyViewMode(boolean outdated) {
        applyingViewMode = true;
        (outdated ? outdatedViewButton : installedViewButton).setSelected(true);
        applyingViewMode = false;
        portsTable.getSelectionModel().clearSelection();
        portsTable.setItems(outdated ? outdatedSorted : sorted);
        updateEmptyText();
        portsTable.refresh();
    }
    private void bindActions() {
        // The three actions are independent (#109): Check keeps working at zero updates, Clean
        // owns its own enablement, and Update All only disables at zero or while busy.
        state.outdatedTotal().addListener((obs, old, value) -> renderUpdateControl());
        state.loading().addListener((obs, old, value) -> renderUpdateControl());
        state.prefetching().addListener((obs, old, value) -> renderUpdateControl());
        operationBusy.addListener((obs, old, value) -> renderUpdateControl());
        renderUpdateControl();
    }

    /** Repaints the toolbar actions from the live counters and the in-flight action. */
    private void renderUpdateControl() {
        boolean disabled = operationBusy.get() || state.loading().get()
                || state.prefetching().get();
        long count = updateCount();
        boolean busyUpdate = updateRunning || state.prefetching().get();

        checkUpdatesButton.setText(checkRunning
                ? i18n.t("ports.checking")
                : i18n.t("ports.checkForUpdates"));
        checkUpdatesButton.setGraphic(checkRunning ? checkSpinner : refreshIcon);
        checkUpdatesButton.setDisable(disabled || checkRunning);
        checkUpdatesButton.setAccessibleText(i18n.t("ports.accessible.checkUpdates"));
        checkUpdatesTooltip.setText(i18n.t("ports.checkForUpdatesTooltip"));

        updateAllButton.setText(busyUpdate
                ? i18n.t(state.prefetching().get() ? "ports.downloading" : "ports.updating")
                : i18n.t("ports.updateAll"));
        updateAllButton.setGraphic(busyUpdate ? updateSpinner : downloadIcon);
        updateAllButton.setDisable(count == 0 || disabled);
        updateAllButton.setAccessibleText(count > 0
                ? i18n.t("ports.accessible.updateAll")
                : i18n.t("ports.updateAll"));
        updateAllTooltip.setText(count > 0
                ? i18n.t("ports.updateAllTooltip", count)
                : i18n.t("ports.updateAll"));

        updateAllButton.setTooltip(state.migrationRequired().get()
                ? migrationLockTooltip
                : updateAllTooltip);
        measureToolbarActions();
        updateToolbarCompact();
    }

    private void bindClean() {
        cleanButton.textProperty().bind(Bindings.createStringBinding(
                () -> i18n.t("ports.clean"), i18n.locale()));
        cleanButton.disableProperty().bind(Bindings.createBooleanBinding(() -> {
            DiskUsage usage = state.diskUsage().get();
            return usage == null || usage.reclaimableBytes() <= 0
                    || state.loading().get() || operationBusy.get()
                    || state.diskScanning().get() || state.migrationRequired().get();
        }, state.diskUsage(), state.loading(), operationBusy, state.diskScanning(),
                state.migrationRequired()));
        state.diskUsage().addListener((obs, old, usage) -> updateCleanTooltip(usage));
        updateCleanTooltip(state.diskUsage().get());
    }

    /** Banner visibility, reason text and the shared lock tooltip for the toolbar actions. */
    private void bindMigration() {
        migrationBanner.visibleProperty().bind(state.migrationRequired());
        migrationBanner.managedProperty().bind(state.migrationRequired());
        // The state layer keeps a blank reason; the controller supplies the localized default.
        migrationReasonLabel.textProperty().bind(Bindings.createStringBinding(() -> {
            String reason = state.migrationReason().get();
            return reason == null || reason.isBlank()
                    ? i18n.t("migration.defaultReason")
                    : reason;
        }, state.migrationReason(), i18n.locale()));
        recheckButton.disableProperty().bind(operationBusy);
        migrateButton.disableProperty().bind(state.loading().or(operationBusy));
        migrateButton.setDefaultButton(false);
        state.migrationRequired().addListener((obs, old, locked) -> updateMigrationTooltips(locked));
        updateMigrationTooltips(state.migrationRequired().get());
    }

    /**
     * Update All stays enabled while the migration banner is up so the download-only choice stays
     * reachable (the accent chain is refused in the confirm callback); only its label is dimmed.
     */
    private void updateMigrationTooltips(boolean locked) {
        updateAllButton.getStyleClass().remove("migration-locked");
        if (locked) {
            updateAllButton.getStyleClass().add("migration-locked");
            updateAllButton.setTooltip(migrationLockTooltip);
        } else {
            updateAllButton.setTooltip(updateAllTooltip);
        }
    }

    private void updateCleanTooltip(DiskUsage usage) {
        if (usage == null) {
            cleanTooltip.setText(i18n.t("ports.cleanUnavailable"));
            return;
        }
        String text = i18n.t("ports.cleanActionTooltip",
                ByteSizes.format(usage.reclaimableBytes(), 2))
                + "\n" + i18n.t("ports.cleanTooltip",
                ByteSizes.format(usage.inactiveArchiveBytes(), 2),
                ByteSizes.format(usage.distfilesBytes(), 2));
        if (!usage.complete()) {
            text += "\n" + i18n.t("ports.cleanIncomplete");
        }
        cleanTooltip.setText(text);
    }

    private void installAccelerators() {
        portsTable.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) {
                return;
            }
            // Cmd+R, Cmd+F and the route chords are owned by the shell shortcut layer (#86); only
            // the view-local Escape semantics stay here.
            scene.getAccelerators().put(new KeyCodeCombination(KeyCode.ESCAPE),
                    () -> onEscape(scene));
        });
    }

    /** Focuses the shared search field and selects its text. */
    private void onFocusSearch() {
        filterSearch.focusAndSelect();
    }

    private void onEscape(Scene scene) {
        if (scene.getFocusOwner() instanceof TextInputControl) {
            // SearchField owns Escape while it has text; never steal focus from a text control.
            return;
        }
        portsTable.getSelectionModel().clearSelection();
    }

    /** Re-applies every controller-owned string; listeners are registered once. */
    private void retranslate() {
        if (filterSearch == null) {
            return;
        }
        filterSearch.setPromptText(i18n.t("ports.filterPrompt"));
        filterSearch.setClearText(i18n.t("search.clear"));
        requestedOnlyCheck.setText(i18n.t("ports.requestedOnly"));
        activeOnlyCheck.setText(i18n.t("ports.activeOnly"));
        requestedOnlyTooltip.setText(i18n.t("ports.requestedOnlyTooltip"));
        activeOnlyTooltip.setText(i18n.t("ports.activeOnlyTooltip"));
        installedViewTooltip.setText(i18n.t("ports.view.installedTooltip"));
        outdatedViewTooltip.setText(i18n.t("ports.view.updatesTooltip"));
        installedViewButton.setAccessibleText(i18n.t("ports.view.installedTooltip"));
        outdatedViewButton.setAccessibleText(i18n.t("ports.view.updatesTooltip"));

        checkUpdatesButton.setAccessibleText(i18n.t("ports.accessible.checkUpdates"));
        updateAllButton.setAccessibleText(i18n.t("ports.accessible.updateAll"));
        cleanButton.setAccessibleText(i18n.t("ports.accessible.clean"));
        renderUpdateControl();

        migrationTitleLabel.setText(i18n.t("ports.migrationTitle"));
        recheckButton.setText(i18n.t("ports.recheck"));
        migrateButton.setText(i18n.t("ports.migrate"));
        migrationLockTooltip.setText(i18n.t("ports.migrationLockedTooltip"));

        portColumn.setText(i18n.t("ports.column.port"));
        versionColumn.setText(i18n.t("ports.column.version"));
        installedDateColumn.setText(i18n.t("ports.column.installed"));
        refreshHeaderTooltips();
        installHeaderTooltips();

        emptyStateAction.setText(i18n.t("ports.empty.clearFilters"));
        emptyStateAction.setAccessibleText(i18n.t("ports.empty.clearFilters"));
        updateEmptyText();
        updateCleanTooltip(state.diskUsage().get());
        portsTable.refresh();
        relocalizeInspectorShell();
        relocalizeInspector();
    }

    /**
     * Width guard for the one-line inspector titles (#95): a fractional text advance can land on
     * the paint boundary and shave the last glyph's right stroke. Each label is capped at the
     * ceiling of its measured advance plus one pixel, so its paint width always clears the glyph
     * whatever the output scale; the header still wins when it is narrower, and the label's
     * {@link OverrunStyle#ELLIPSIS} then truncates instead of clipping.
     */
    private void fitInspectorHeaderLabels() {
        for (Label label : List.of(inspectorName, inspectorRailLabel)) {
            InvalidationListener fit = obs -> {
                Text measure = new Text(label.getText() == null ? "" : label.getText());
                measure.setFont(label.getFont());
                label.setMinWidth(0);
                double width = Math.ceil(measure.getLayoutBounds().getWidth()) + 1;
                label.setPrefWidth(width);
                label.setMaxWidth(width);
            };
            label.textProperty().addListener(fit);
            label.fontProperty().addListener(fit);
            fit.invalidated(null);
        }
    }

    /** Shell chrome: title, rail and the inspector icon buttons. */
    private void relocalizeInspectorShell() {
        if (inspectorName == null) {
            return;
        }
        refreshInspectorHeader(selectedRow());
        inspectorRailLabel.setText(i18n.t("inspector.rail"));
        String collapse = i18n.t("inspector.collapse");
        inspectorCollapseButton.setAccessibleText(collapse);
        inspectorCollapseTooltip.setText(collapse);
        String open = i18n.t("inspector.open");
        inspectorOpenButton.setAccessibleText(open);
        inspectorOpenTooltip.setText(open);
    }

    /** Rebuilds the open inspector from cached data and restores the scroll position once. */
    private void relocalizeInspector() {
        if (inspector == null) {
            return;
        }
        double scroll = inspectorScroll.getVvalue();
        inspector.retranslate();
        inspectorScroll.setVvalue(scroll);
        Platform.runLater(() -> inspectorScroll.setVvalue(scroll));
        relocalizeInspectorBar();
    }

    private void relocalizeInspectorBar() {
        if (inspectorCancelButton == null) {
            return;
        }
        inspectorCancelButton.setText(i18n.t("inspector.cancel"));
        inspectorApplyButton.setText(i18n.t("inspector.apply"));
        updateInspectorChangeSummary();
    }

    /**
     * Narrow (#124) puts the 11 px summary on its own centred line above the full-text verbs;
     * wider layouts keep the prototype single row. The bar stays a sibling of the scroll body.
     */
    private void layoutInspectorActions(boolean narrow) {
        if (inspectorActions == null || inspectorSummaryRow == null
                || inspectorButtonRow == null || inspectorChangeSummary == null) {
            return;
        }
        inspectorSummaryRow.setVisible(narrow);
        inspectorSummaryRow.setManaged(narrow);
        if (narrow) {
            inspectorSummaryRow.getChildren().setAll(inspectorChangeSummary);
            inspectorButtonRow.getChildren().setAll(inspectorCancelButton,
                    inspectorActionSpacer, inspectorApplyButton);
        } else {
            inspectorSummaryRow.getChildren().clear();
            inspectorButtonRow.getChildren().setAll(inspectorCancelButton,
                    inspectorChangeSummary, inspectorApplyButton);
            HBox.setHgrow(inspectorChangeSummary, Priority.ALWAYS);
        }
    }

    private void updateInspectorChangeSummary() {
        if (inspector == null || inspectorChangeSummary == null) {
            return;
        }
        String key = switch (inspector.changeProperty().get()) {
            case VERSION -> "inspector.change.version";
            case VARIANTS -> "inspector.change.variants";
            case BOTH -> "inspector.change.both";
            case NONE -> "";
        };
        inspectorChangeSummary.setText(key.isEmpty() ? "" : i18n.t(key));
    }

    @FXML
    private void onInspectorCancel() {
        inspector.cancelPendingChanges();
    }

    @FXML
    private void onInspectorApply() {
        inspector.applyPendingChanges();
    }

    /**
     * Tray or Dock minimised: stop the details debounce, empty both bounded detail caches, the
     * installed rows and the disk-usage snapshot. The counters the tray renders (installed,
     * outdated, guard warnings) live on {@link AppState} and stay untouched.
     */
    @Override
    public void windowHidden() {
        detailsDebounce.stop();
        descriptionRequest++;
        detailsCache.clear();
        buildFactsCache.clear();
        reloadOnShown = reloadOnShown || !state.ports().isEmpty();
        if (!state.ports().isEmpty()) {
            state.ports().clear();
        }
        if (!state.outdatedRows().isEmpty()) {
            state.outdatedRows().clear();
        }
        state.diskUsage().set(null);
    }

    /** Window visible again: a silent refresh repopulates the table it had before hiding. */
    @Override
    public void windowShown() {
        if (!reloadOnShown) {
            return;
        }
        reloadOnShown = false;
        refresh();
    }

    @Override
    public void close() {
        descriptionRequest++;
        i18n.locale().removeListener(localeListener);
        disposeMenuHooks();
    }

    /**
     * One explicit Update All entry for the toolbar, the header pill and the Ports menu (#109).
     * The confirmation card decides between the upgrade chain and the download-only path; a
     * rejected mount or a dismiss runs nothing, and the guard is re-checked after the card closes.
     */
    @FXML
    private void onUpdateAll() {
        if (state.prefetching().get() || operationBusy.get() || state.loading().get()
                || updateCount() == 0 || state.outdatedRows().isEmpty()) {
            return;
        }
        UpdateAllConfirmationDialog.show(state.modals(), i18n, state.outdatedRows(), mode -> {
            if (mode == UpdateAllConfirmationDialog.Mode.DOWNLOAD) {
                onPrefetch();
                return;
            }
            startUpdateAll();
        });
    }

    /** Unchecked Update All: the historical {@code selfupdate} + {@code upgradeOutdated} chain. */
    private void startUpdateAll() {
        if (state.migrationRequired().get() || state.prefetching().get()
                || operationBusy.get() || state.loading().get() || updateCount() == 0) {
            return;
        }
        updateRunning = true;
        renderUpdateControl();
        runPrivileged(MessageRef.of("operation.updateAll"),
                List.of(MacPortsCommands.selfupdate(), MacPortsCommands.upgradeOutdated()),
                line -> { }, exitCode -> {
                    updateRunning = false;
                    renderUpdateControl();
                    if (exitCode == 0) {
                        state.baseOutdated().set(false);
                    }
                });
    }

    /**
     * Explicit update check (#38): its one job is to refresh the PortIndex through the privileged
     * path, using the mode chosen in Settings. It never runs from a timer or on load, and a
     * canceled authorization stays neutral – no error surface, no count change, no refresh.
     */
    @FXML
    private void onCheckForUpdates() {
        if (operationBusy.get() || state.loading().get() || state.migrationRequired().get()) {
            return;
        }
        UpdateCheckMode mode = updateCheckMode.get();
        confirmNetworkRefresh(mode, () -> {
            if (operationBusy.get() || state.loading().get() || state.migrationRequired().get()) {
                return;
            }
            List<String> command = mode == UpdateCheckMode.SELFUPDATE
                    ? MacPortsCommands.selfupdate()
                    : MacPortsCommands.sync();
            checkRunning = true;
            renderUpdateControl();
            runPrivileged(MessageRef.of("operation.updateCheck"), List.of(command),
                    line -> { }, exitCode -> {
                        checkRunning = false;
                        renderUpdateControl();
                        if (!stopRequested && exitCode == 0) {
                            recordRun(mode);
                            updateCheckResultPending = true;
                            if (mode == UpdateCheckMode.SELFUPDATE) {
                                state.baseOutdated().set(false);
                            }
                        }
                    }, true);
        });
    }

    /** Explicit base refresh from the stale-base notice; never implicit, always confirmed. */
    private void onSelfupdate() {
        if (operationBusy.get() || state.loading().get() || state.migrationRequired().get()) {
            return;
        }
        confirmNetworkRefresh(UpdateCheckMode.SELFUPDATE, () -> {
            if (operationBusy.get() || state.loading().get()
                    || state.migrationRequired().get()) {
                return;
            }
            runPrivileged(MessageRef.of("operation.selfupdate"),
                    List.of(MacPortsCommands.selfupdate()), line -> { }, exitCode -> {
                        if (!stopRequested && exitCode == 0) {
                            recordRun(UpdateCheckMode.SELFUPDATE);
                            state.baseOutdated().set(false);
                        }
                    }, true);
        });
    }

    /**
     * One consent gate for both network refreshes (#9, #106): exact command, root reason, duration
     * and the persisted last successful run. The modal is in-window; only its run action calls
     * back, and a rejected mount (another modal already open) runs nothing.
     */
    private void confirmNetworkRefresh(UpdateCheckMode mode, Runnable onConfirmed) {
        MacPortsStatus current = state.macPortsStatus().get();
        String executable = current instanceof MacPortsStatus.Available available
                ? available.executable().toString()
                : "";
        SyncConsentDialog.show(state.modals(), i18n, mode, executable, lastRun(mode),
                onConfirmed);
    }

    private Optional<Instant> lastRun(UpdateCheckMode mode) {
        return settings == null || mode == null
                ? Optional.empty()
                : settings.lastUpdateCheckRun(mode);
    }

    /** Only a completed exit-code-0 run is a success worth remembering. */
    private void recordRun(UpdateCheckMode mode) {
        if (settings != null && mode != null) {
            settings.setLastUpdateCheckRun(mode, Instant.now());
        }
    }

    /** Downloads archives/distfiles for outdated ports; marks nothing unless the run succeeds. */
    @FXML
    private void onPrefetch() {
        if (operationBusy.get() || state.prefetching().get() || updateCount() == 0) {
            return;
        }
        FetchLogParser parser = new FetchLogParser();
        state.prefetching().set(true);
        runPrivileged(MessageRef.of("operation.prefetch"), List.of(MacPortsCommands.fetchOutdated()),
                parser::accept, exitCode -> {
                    state.prefetching().set(false);
                    if (exitCode != 0) {
                        return;
                    }
                    Set<String> fetched = prefetchKeys(parser.names(), outdatedUpdates);
                    Set<String> merged = new LinkedHashSet<>(state.prefetchedKeys());
                    merged.addAll(fetched);
                    state.replacePrefetched(merged);
                    portsTable.refresh();
                });
    }

    private void onUpgrade() {
        upgradePort(selectedRow());
    }

    /** The single explicit upgrade path shared by the Ports menu, row menu and inspector. */
    private void upgradePort(PortRow row) {
        if (state.migrationRequired().get() || operationBusy.get() || state.loading().get()) {
            return;
        }
        if (row == null || !row.outdated()) {
            return;
        }
        runPrivileged(MessageRef.of("operation.upgrade", row.name()),
                List.of(MacPortsCommands.upgrade(row.name())));
    }

    private void onActivate() {
        activatePort(selectedRow());
    }

    /** The single explicit activate path shared by the Ports menu, inspector and row menu. */
    private void activatePort(PortRow row) {
        if (state.migrationRequired().get() || operationBusy.get()) {
            return;
        }
        if (row == null || row.active()) {
            return;
        }
        String version = row.port().version();
        runPrivileged(MessageRef.of("operation.activate", row.name(), version),
                List.of(MacPortsCommands.activate(row.name(), version)));
    }

    private void onUninstall() {
        uninstallRow(selectedRow());
    }

    /** The single confirmation path shared by the Ports menu, inspector and row menu. */
    private void uninstallRow(PortRow row) {
        if (state.migrationRequired().get() || state.loading().get() || operationBusy.get()) {
            return;
        }
        UninstallRequest request = uninstallRequest(row);
        if (request == null) {
            return;
        }
        confirmUninstall(request, () -> runUninstall(request));
    }

    @FXML
    private void onClean() {
        DiskUsage usage = state.diskUsage().get();
        if (usage == null || usage.reclaimableBytes() <= 0 || state.loading().get()
                || operationBusy.get() || state.diskScanning().get()
                || state.migrationRequired().get()) {
            return;
        }
        CleanConfirmationDialog dialog = new CleanConfirmationDialog(state.modals(), usage,
                gateway, installedNames, requestedNames,
                state.requestedTotal().get() != AppState.UNKNOWN_TOTAL, i18n);
        dialog.show(selection -> {
            if (!selection.confirmed()) {
                return;
            }
            List<List<String>> commands = MacPortsCommands.cleanCommands(selection.reclaim(),
                    selection.uninstallLeaves());
            if (commands.isEmpty()) {
                return;
            }
            runPrivileged(MessageRef.of("operation.clean"), commands);
        });
    }

    /** Re-runs the refresh explicitly; only an explicit clean Available refresh clears the flag. */
    @FXML
    private void onRecheck() {
        if (operationBusy.get()) {
            return;
        }
        refresh(true);
    }

    /** Confirms and runs {@code port -N migrate} through the existing privileged path. */
    @FXML
    private void onMigrate() {
        if (operationBusy.get() || state.loading().get() || !state.migrationRequired().get()) {
            return;
        }
        MigrateConfirmationDialog.show(state.modals(), i18n, portExecutable(), () -> {
            if (operationBusy.get() || state.loading().get()
                    || !state.migrationRequired().get()) {
                return;
            }
            runPrivileged(MessageRef.of("operation.migrate"), List.of(MacPortsCommands.migrate()),
                    line -> { }, exitCode -> {
                        if (exitCode == 0) {
                            state.clearMigration();
                        }
                    });
        });
    }

    private void refresh() {
        refresh(false);
    }

    private void refresh(boolean explicit) {
        refreshCatalogue.run();
        if (state.loading().get()) {
            refreshQueued = true;
            refreshQueuedExplicit = refreshQueuedExplicit || explicit;
            return;
        }
        actions.refreshIndex();
        refreshQueued = false;
        refreshQueuedExplicit = false;
        boolean[] mismatch = {false};
        state.loading().set(true);
        boolean requestedOnly = state.requestedOnly().get();

        gateway.status()
                .handle((status, error) -> error == null
                        ? status
                        : new MacPortsStatus.Failed(rootMessage(error)))
                .thenCompose(status -> {
                    Platform.runLater(() -> state.macPortsStatus().set(status));
                    if (status instanceof MacPortsStatus.NotFound) {
                        return CompletableFuture.completedFuture(new Loaded(
                                List.<PortEntry>of(), List.<PortEntry>of(),
                                List.<PortEntry>of(), Map.of(), "", "", Map.of()));
                    }
                    CompletableFuture<Loaded> metadata = gateway.outdated()
                            .handle((map, error) -> new Loaded(List.of(), List.of(), List.of(),
                                    error == null ? map : Map.of(),
                                    error == null ? "" : rootMessage(error), "", Map.of()));
                    CompletableFuture<List<PortEntry>> all = gateway.installed(false);
                    CompletableFuture<Loaded> requested = gateway.installed(true)
                            .handle((entries, error) -> new Loaded(List.of(),
                                    List.of(), error == null ? entries : List.of(),
                                    Map.of(), "", error == null ? "" : rootMessage(error),
                                    Map.of()));
                    return all.thenCombine(metadata, (entries, meta) -> new Loaded(
                                    entries, entries, List.of(), meta.updates(),
                                    meta.outdatedError(), "", Map.of()))
                            .thenCombine(requested, (loaded, req) -> {
                                // Requested-scope failure degrades only Apps: show the full list.
                                List<PortEntry> displayed =
                                        requestedOnly && req.requestedError().isBlank()
                                                ? req.requestedEntries()
                                                : loaded.allEntries();
                                return new Loaded(displayed, loaded.allEntries(),
                                        req.requestedEntries(), loaded.updates(),
                                        loaded.outdatedError(), req.requestedError(), Map.of());
                            });
                })
                .thenApply(this::withInstallDates)
                .whenComplete((loaded, error) -> Platform.runLater(() -> {
                    state.loading().set(false);
                    detailsCache.clear();
                    buildFactsCache.clear();
                    invalidateSelectGroups();
                    if (error != null) {
                        mismatch[0] |= note(rootMessage(error), false);
                        state.updateCheckFailed().set(true);
                        fallbackPendingUpdateCheck();
                        state.toasts().error("ports-read",
                                i18n.t("status.readFailed", rootMessage(error)));
                        runQueuedRefresh();
                        applyPendingNavigation();
                        return;
                    }
                    mismatch[0] |= note(loaded.outdatedError(), false)
                            | note(loaded.requestedError(), false);
                    if (state.macPortsStatus().get() instanceof MacPortsStatus.Failed failed) {
                        mismatch[0] |= note(failed.message(), false);
                    }
                    installedNames = installedNames(loaded.allEntries());
                    state.installedTotal().set(loaded.allEntries().size());
                    state.requestedTotal().set(loaded.requestedError().isBlank()
                            ? distinctPortNames(loaded.requestedEntries())
                            : AppState.UNKNOWN_TOTAL);
                    if (loaded.requestedError().isBlank()) {
                        requestedNames = requestedNameSet(loaded.requestedEntries());
                        requestedKnown = true;
                    } else {
                        requestedKnown = false;
                    }
                    state.replacePorts(PortsOrdering.defaultOrder(toRows(loaded), requestedNames));
                    applySortOrder();
                    requestDescriptions(loaded.entries());
                    requestHomebrew();
                    if (loaded.outdatedError().isBlank()) {
                        state.updateCheckFailed().set(false);
                        outdatedUpdates = loaded.updates();
                        state.replaceOutdatedRows(outdatedRows(loaded.updates()));
                        state.replacePrefetched(
                                retainOutdated(state.prefetchedKeys(), outdatedUpdates));
                        publishPendingUpdateCheckResult(loaded.updates());
                    } else {
                        // A failed read must not leave rows that look like a successful check.
                        state.updateCheckFailed().set(true);
                        state.replaceOutdatedRows(List.of());
                        fallbackPendingUpdateCheck();
                    }
                    state.outdatedTotal().set(distinctOutdated(loaded.updates()));
                    Instant now = Instant.now();
                    state.refreshedAt().set(now);
                    if (state.macPortsStatus().get() instanceof MacPortsStatus.NotFound) {
                        state.requestedTotal().set(0);
                        diskScanScheduler.cancel();
                        state.diskUsage().set(null);
                    } else {
                        requestDiskScan(loaded.allEntries());
                    }
                    if (pendingNavigation == null && selectedRow() != null) {
                        reloadSelectedInspector();
                    }
                    if (explicit
                            && state.macPortsStatus().get() instanceof MacPortsStatus.Available
                            && !mismatch[0]) {
                        state.clearMigration();
                    }
                    runQueuedRefresh();
                    applyPendingNavigation();
                }));
    }

    /** Asks for a new scan with the latest active keys, or cancels when the key set overflowed. */
    private void requestDiskScan(List<PortEntry> allEntries) {
        if (!state.replaceActiveKeys(activeKeys(allEntries))) {
            diskScanScheduler.cancel();
            state.diskUsage().set(null);
            return;
        }
        diskScanScheduler.request(state.activeKeys());
    }

    /** {@code name@version} for every active installed entry, bounded like the installed rows. */
    private static Set<String> activeKeys(List<PortEntry> entries) {
        Set<String> keys = new LinkedHashSet<>();
        for (PortEntry entry : entries) {
            if (!entry.active()) {
                continue;
            }
            if (keys.size() > AppState.MAX_ACTIVE_KEYS) {
                break;
            }
            keys.add(entry.name() + "@" + entry.version());
        }
        return keys;
    }

    /** Distinct requested port names, not rows: one port with two versions counts once. */
    private static int distinctPortNames(List<PortEntry> entries) {
        Set<String> names = new LinkedHashSet<>();
        for (PortEntry entry : entries) {
            if (names.size() >= AppState.MAX_INSTALLED) {
                break;
            }
            if (!entry.name().isBlank()) {
                names.add(entry.name());
            }
        }
        return names.size();
    }

    /** Distinct requested port names, not rows, bounded like the installed rows. */
    private static Set<String> requestedNameSet(List<PortEntry> entries) {
        Set<String> names = new LinkedHashSet<>();
        for (PortEntry entry : entries) {
            if (names.size() >= AppState.MAX_INSTALLED) {
                break;
            }
            if (!entry.name().isBlank()) {
                names.add(entry.name());
            }
        }
        return Set.copyOf(names);
    }

    private void runQueuedRefresh() {
        if (!refreshQueued) {
            return;
        }
        boolean explicit = refreshQueuedExplicit;
        refreshQueued = false;
        refreshQueuedExplicit = false;
        refresh(explicit);
    }

    /** Records a detected platform mismatch; returns true when the text carried the marker. */
    private boolean note(String text, boolean sticky) {
        Optional<String> reason = MigrationDetector.detect(text);
        if (reason.isEmpty()) {
            return false;
        }
        state.markMigrationRequired(reason.get(), sticky);
        return true;
    }

    private static List<PortRow> toRows(Loaded loaded) {
        return loaded.entries().stream()
                .map(entry -> new PortRow(entry,
                        loaded.updates().get(entry.name() + "@" + entry.baseVersion()),
                        loaded.dates().get(entry.name() + "@" + entry.version())))
                .toList();
    }

    /**
     * One bounded batch lookup for the rows currently loaded; runs off the FX thread and only
     * refreshes the cells when it answers. A failed or stale answer leaves blanks, never an error.
     */
    private void requestDescriptions(List<PortEntry> entries) {
        if (!(state.macPortsStatus().get() instanceof MacPortsStatus.Available)
                || entries == null || entries.isEmpty()) {
            return;
        }
        Set<String> names = new LinkedHashSet<>();
        for (PortEntry entry : entries) {
            names.add(entry.name());
        }
        if (names.isEmpty()) {
            return;
        }
        int request = ++descriptionRequest;
        gateway.descriptions(Set.copyOf(names)).whenComplete((answer, error) ->
                Platform.runLater(() -> {
                    if (request != descriptionRequest || error != null || answer == null) {
                        return;
                    }
                    descriptions = boundedDescriptions(answer);
                    portsTable.refresh();
                }));
    }

    /** Homebrew conflicts are a session fact: one detection, never a per-cell filesystem scan. */
    private void requestHomebrew() {
        if (homebrewRequested
                || !(state.macPortsStatus().get() instanceof MacPortsStatus.Available)) {
            return;
        }
        homebrewRequested = true;
        gateway.homebrewDetails().whenComplete((report, error) ->
                Platform.runLater(() -> {
                    if (error != null || report == null) {
                        return;
                    }
                    homebrewBinaries = report.binaries();
                    if (inspector != null) {
                        inspector.setHomebrewConflicts(report);
                    }
                    portsTable.refresh();
                }));
    }

    private static Map<String, String> boundedDescriptions(Map<String, String> source) {
        Map<String, String> bounded = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getValue() == null || entry.getValue().isBlank()) {
                continue;
            }
            bounded.put(entry.getKey(), entry.getValue());
        }
        return Map.copyOf(bounded);
    }

    /**
     * True when a reported Homebrew binary belongs to this port: an exact binary name, or the port
     * name followed by a version or command separator. Conservative on purpose: a wrong chip is
     * worse than a missing one.
     */
    static boolean homebrewConflict(String name, Set<String> binaries) {
        if (binaries == null || binaries.isEmpty()) {
            return false;
        }
        for (String binary : binaries) {
            if (HomebrewConflicts.matches(name, binary)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Resolves every loaded entry's archive mtime once per refresh on the gateway thread. The map
     * is bounded by the installed cap and lives only inside this load; nothing is cached statically.
     */
    private Loaded withInstallDates(Loaded loaded) {
        if (!installDates.available() || loaded.allEntries().isEmpty()) {
            return loaded;
        }
        Map<String, Instant> dates = new HashMap<>();
        for (PortEntry entry : loaded.allEntries()) {
            if (dates.size() >= AppState.MAX_INSTALLED) {
                break;
            }
            installDates.installedAt(entry.name(), entry.version()).ifPresent(at ->
                    dates.put(entry.name() + "@" + entry.version(), at));
        }
        return new Loaded(loaded.entries(), loaded.allEntries(), loaded.requestedEntries(),
                loaded.updates(), loaded.outdatedError(), loaded.requestedError(),
                Map.copyOf(dates));
    }

    /** Build dates and origins for one port; bounded by the details version cap. */
    private BuildFacts buildFacts(PortDetails details) {
        if (!installDates.available() || details.installedVersions().isEmpty()) {
            return BuildFacts.empty();
        }
        Map<String, Instant> dates = new HashMap<>();
        Map<String, InstallDateResolver.Origin> origins = new HashMap<>();
        for (PortEntry build : details.installedVersions()) {
            installDates.installedAt(build.name(), build.version()).ifPresent(at ->
                    dates.put(build.version(), at));
            installDates.origin(build.name(), build.version()).ifPresent(origin ->
                    origins.put(build.version(), origin));
        }
        return new BuildFacts(Map.copyOf(dates), Map.copyOf(origins));
    }

    /** Updates-view rows come from the outdated map directly, not from the filtered table. */
    static List<PortRow> outdatedRows(Map<String, String> updates) {
        return OutdatedPorts.fromUpdates(updates).stream()
                .map(port -> new PortRow(
                        new PortEntry(port.name(), port.installed(), true), port.latest()))
                .toList();
    }

    /** Installed names from the full entries, so filters never fake missing dependencies. */
    private static Set<String> installedNames(List<PortEntry> entries) {
        Set<String> names = new LinkedHashSet<>();
        for (PortEntry entry : entries) {
            if (names.size() >= AppState.MAX_INSTALLED) {
                break;
            }
            names.add(entry.name());
        }
        return Set.copyOf(names);
    }

    /** Distinct outdated port names from the {@code name@version} update map, bounded. */
    private static int distinctOutdated(Map<String, String> updates) {
        Set<String> names = new LinkedHashSet<>();
        for (String key : updates.keySet()) {
            if (names.size() >= AppState.MAX_INSTALLED) {
                break;
            }
            int at = key.indexOf('@');
            String name = at < 0 ? key : key.substring(0, at);
            if (!name.isBlank()) {
                names.add(name);
            }
        }
        return names.size();
    }

    /**
     * Maps fetched port names onto the outdated map keys, so only ports that both downloaded and
     * still have an update are marked. Foreign names are ignored. Bounded by the map size.
     */
    static Set<String> prefetchKeys(Set<String> fetchedNames, Map<String, String> updates) {
        if (fetchedNames == null || fetchedNames.isEmpty()
                || updates == null || updates.isEmpty()) {
            return Set.of();
        }
        Set<String> keys = new LinkedHashSet<>();
        for (String key : updates.keySet()) {
            if (keys.size() >= AppState.MAX_PREFETCHED) {
                break;
            }
            int at = key.indexOf('@');
            String name = at < 0 ? key : key.substring(0, at);
            if (fetchedNames.contains(name)) {
                keys.add(key);
            }
        }
        return keys;
    }

    /** Keeps only prefetched keys that are still listed as outdated; bounded by the input. */
    static Set<String> retainOutdated(Set<String> keys, Map<String, String> updates) {
        if (keys == null || keys.isEmpty() || updates == null || updates.isEmpty()) {
            return Set.of();
        }
        Set<String> kept = new LinkedHashSet<>();
        for (String key : keys) {
            if (kept.size() >= AppState.MAX_PREFETCHED) {
                break;
            }
            if (key != null && updates.containsKey(key)) {
                kept.add(key);
            }
        }
        return kept;
    }

    private long updateCount() {
        return state.outdatedTotal().get();
    }

    private void runPrivileged(MessageRef title, List<List<String>> commands) {
        runPrivileged(title, commands, line -> { }, exitCode -> { });
    }

    /**
     * Runs a privileged chain through the one in-window sheet. {@code observer} sees every
     * buffered line on the FX thread, and {@code onExit} runs after all line callbacks, so a
     * streaming parser has its full input before the exit hook fires. The sheet owns the
     * batching, retention and chrome; {@code onExit} is invoked by
     * {@link com.drfits.ports.portsgui.ui.operation.OperationSheet#complete}.
     */
    private void runPrivileged(MessageRef title, List<List<String>> commands,
                               Consumer<String> observer, IntConsumer onExit) {
        runPrivileged(title, commands, observer, onExit, false);
    }

    /**
     * @param cancellable offers Stop; only network index refreshes opt in, because a stopped
     *     package operation could leave a partially applied state the UI does not refresh.
     */
    private void runPrivileged(MessageRef title, List<List<String>> commands,
                               Consumer<String> observer, IntConsumer onExit,
                               boolean cancellable) {
        if (operationBusy.get()) {
            return;
        }
        stopRequested = false;
        runningProcess = null;
        OperationRun run = new OperationRun(OperationTitles.action(title), title,
                portExecutable(), commands, observer, onExit, this::onOperationDismissed,
                cancellable ? this::requestStop : null);
        if (!state.operations().open(run)) {
            return;
        }
        state.operation().start(run.action());

        LineRing outputTail = new LineRing();
        BaseOutdatedDetector baseDetector = new BaseOutdatedDetector();
        Consumer<String> sink = line -> {
            outputTail.add(line);
            state.operations().append(line);
            if (baseDetector.accept(line)) {
                Platform.runLater(() -> state.baseOutdated().set(true));
            }
        };

        gateway.startPrivileged(commands, sink).whenComplete((process, startError) -> {
            if (startError != null) {
                OperationExit exit = OperationExit.of(null, "", true);
                Platform.runLater(() -> finishOperation(title, exit.outcome(), exit.code(),
                        rootMessage(startError)));
                return;
            }
            Platform.runLater(() -> {
                if (!state.operation().running().get()) {
                    return;
                }
                runningProcess = process;
                if (stopRequested) {
                    process.cancel();
                }
            });
            process.completion().whenComplete((result, error) -> Platform.runLater(() -> {
                String output = String.join("\n", outputTail.last(40));
                Integer rawCode = error != null || result == null ? null : result.exitCode();
                boolean canceledByUser = stopRequested || (result != null && result.cancelled());
                OperationExit exit = canceledByUser
                        ? new OperationExit(rawCode == null
                                ? OperationExit.UNKNOWN_FAILURE_CODE : rawCode,
                                PrivilegeOutcome.CANCELED)
                        : OperationExit.of(rawCode, output, error != null);
                if (exit.failed()) {
                    note(output, true);
                }
                String detail = error != null
                        ? rootMessage(error)
                        : exit.failed()
                                ? FailureTail.from(outputTail.last(FailureTail.LOOKBACK))
                                : "";
                runningProcess = null;
                try {
                    finishOperation(title, exit.outcome(), exit.code(), detail);
                } finally {
                    stopRequested = false;
                }
            }));
        });
    }

    /** Stop control: cancel the live handle, or arm the request until the handle exists. */
    private void requestStop() {
        stopRequested = true;
        RunningProcess process = runningProcess;
        if (process != null) {
            process.cancel();
        }
    }

    /** Owner window for dialogs, or null before the first layout. */
    private Window owner() {
        return portsTable.getScene() == null ? null : portsTable.getScene().getWindow();
    }

    /** Publishes the result to the state and the window, then refreshes the table list. */
    private void finishOperation(MessageRef title, PrivilegeOutcome outcome, int exitCode,
                                 String detail) {
        PortRow uninstalled = pendingUninstallRow;
        pendingUninstallRow = null;
        String label = title.format(i18n.messages());
        if (outcome == PrivilegeOutcome.SUCCEEDED) {
            state.operation().succeed();
        } else if (outcome == PrivilegeOutcome.CANCELED) {
            state.operation().cancel();
        } else {
            state.operation().fail(exitCode, detail);
        }
        // Only a failure has a useful tail; success and cancellation must not show one.
        state.operations().complete(outcome, exitCode,
                outcome == PrivilegeOutcome.FAILED ? detail : "");
        if (outcome == PrivilegeOutcome.SUCCEEDED) {
            String survivor = activeSurvivor(uninstalled);
            if (survivor != null) {
                // Removed one inactive build: the refresh selects the surviving active build so
                // the inspector stays open on the port instead of closing with the selection.
                pendingNavigation = survivor;
            }
            portsTable.getSelectionModel().clearSelection();
            detailsCache.clear();
            invalidateSelectGroups();
            // A successful update check replaces this generic line with the named result once
            // the refresh that follows has the outdated map (#117).
            if (!updateCheckResultPending) {
                state.toasts().success("operation-result",
                        i18n.t("toast.operationSucceeded", label));
            }
        } else if (outcome == PrivilegeOutcome.CANCELED) {
            // Cancellation is not an error: keep the selection and the inspector cache and do
            // not refresh. The inspector reload restores the radio to the real active build.
            state.toasts().info("operation-result", i18n.t("toast.operationCanceled", label));
            reloadSelectedInspector();
            return;
        } else {
            state.toasts().error("operation-result", detail.isBlank()
                    ? i18n.t("toast.operationFailedNoDetail", label)
                    : i18n.t("toast.operationFailed", label, detail));
        }
        refresh();
    }

    /** Named result of the check that just refreshed the list; clears the pending flag once. */
    private void publishPendingUpdateCheckResult(Map<String, String> updates) {
        if (!updateCheckResultPending) {
            return;
        }
        updateCheckResultPending = false;
        UpdateCheckResultText.Result result = UpdateCheckResultText.message(i18n, updates);
        if (result.kind() == ToastKind.SUCCESS) {
            state.toasts().success("operation-result", result.text());
        } else {
            state.toasts().warning("operation-result", result.text());
        }
    }

    /** Outdated read failed: keep the generic completion line the check used to post. */
    private void fallbackPendingUpdateCheck() {
        if (!updateCheckResultPending) {
            return;
        }
        updateCheckResultPending = false;
        state.toasts().success("operation-result",
                i18n.t("toast.operationSucceeded", i18n.t("operation.action.updateCheck")));
    }

    /** Footer and tray action: reveal the same sheet with every line so far. */
    private void showOperationLog() {
        state.operation().show();
    }

    /** Sheet dismissal: the one-shot uninstall capture never outlives its run. */
    private void onOperationDismissed() {
        pendingUninstallRow = null;
    }

    /**
     * Name to keep selected after a successful uninstall: only an inactive build that still has an
     * active sibling qualifies. An active-build uninstall or a vanishing port keeps clearing.
     */
    private String activeSurvivor(PortRow removed) {
        if (removed == null || removed.active()) {
            return null;
        }
        for (PortRow row : state.ports()) {
            if (row.active() && row.name().equals(removed.name())) {
                return row.name();
            }
        }
        return null;
    }

    private PortRow selectedRow() {
        return portsTable.getSelectionModel().getSelectedItem();
    }

    /**
     * Opens another installed port. The target is stored before the filters are cleared: clearing
     * the requested scope starts an async {@code port installed requested} refresh whose table
     * replacement would otherwise lose it.
     */
    private void navigateTo(String name) {
        if (blank(name)) {
            return;
        }
        pendingNavigation = name;
        clearBlockingFilters();
        Platform.runLater(this::applyPendingNavigation);
    }

    /** Applies the pending target once no read is in flight; a missing target is a silent no-op. */
    private void applyPendingNavigation() {
        if (pendingNavigation == null || state.loading().get()) {
            return;
        }
        String target = pendingNavigation;
        // Cleared before the selection change so the inspector listener cannot cancel it.
        pendingNavigation = null;
        int index = navigationIndex(target);
        if (index < 0) {
            return;
        }
        portsTable.getSelectionModel().select(index);
        portsTable.scrollTo(index);
    }

    /** First active match wins; a port installed only as an inactive build still resolves. */
    private int navigationIndex(String name) {
        int inactive = -1;
        for (int i = 0; i < filtered.size(); i++) {
            PortRow row = filtered.get(i);
            if (!row.name().equals(name)) {
                continue;
            }
            if (row.active()) {
                return i;
            }
            if (inactive < 0) {
                inactive = i;
            }
        }
        return inactive;
    }

    /** Unsets only the filters that would hide the target; each setter refilters on its own. */
    private void clearBlockingFilters() {
        String filter = state.filter().get();
        if (filter != null && !filter.isBlank()) {
            state.filter().set("");
        }
        if (state.activeOnly().get()) {
            state.activeOnly().set(false);
        }
        if (state.requestedOnly().get()) {
            state.requestedOnly().set(false);
        }
    }

    private void onTablePressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        PickResult pick = event.getPickResult();
        Node node = pick == null ? null : pick.getIntersectedNode();
        if (hasAncestor(node, TableColumnHeader.class)
                || hasAncestor(node, ScrollBar.class)
                || hasStyleClassAncestor(node, "column-header-background")) {
            return;
        }
        // A deliberate table press wins over a link click still waiting for its refresh.
        pendingNavigation = null;
        if (!hasAncestor(node, TableRow.class)) {
            portsTable.getSelectionModel().clearSelection();
        }
    }

    private boolean hasAncestor(Node node, Class<?> type) {
        for (Node current = node; current != null && current != portsTable;
                current = current.getParent()) {
            if (type.isInstance(current)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasStyleClassAncestor(Node node, String styleClass) {
        for (Node current = node; current != null && current != portsTable;
                current = current.getParent()) {
            if (current.getStyleClass().contains(styleClass)) {
                return true;
            }
        }
        return false;
    }

    private void onInspectorSelectionChanged(PortRow row) {
        detailsDebounce.stop();
        pendingDetailsRow = null;
        inspectorRequest++;
        refreshInspectorHeader(row);
        rememberInspectorScroll(row == null ? null : row.name());
        if (row == null) {
            inspector.showEmpty();
            return;
        }
        inspector.showLoading(row);
        PortDetails cached = detailsCache.get(row.name());
        if (cached != null) {
            BuildFacts facts = buildFactsCache.get(row.name());
            BuildFacts resolved = facts == null ? BuildFacts.empty() : facts;
            inspector.show(row, cached, installedNames, visibleSelectGroups(),
                    prefetchedLatest(row), resolved.dates(), resolved.origins());
            restoreInspectorScroll(row.name());
            return;
        }
        pendingDetailsRow = row;
        detailsDebounce.playFromStart();
    }

    /** Pinned head: the port name, or the empty-selection placeholder. */
    private void refreshInspectorHeader(PortRow row) {
        if (inspectorName == null) {
            return;
        }
        boolean selected = row != null;
        inspectorName.setText(selected ? row.name() : i18n.t("inspector.noSelection"));
        inspectorNameTooltip.setText(selected ? row.name() : "");
    }

    /** Saves the outgoing port's offset and switches the scroll key; no lookup on the new port. */
    private void rememberInspectorScroll(String nextKey) {
        if (inspectorScrollKey != null && !inspectorScrollKey.equals(nextKey)) {
            storeInspectorScroll(inspectorScrollKey);
        }
        inspectorScrollKey = nextKey;
    }

    private void storeInspectorScroll(String portName) {
        inspectorScrollPositions.put(portName, inspectorScroll.getVvalue());
        while (inspectorScrollPositions.size() > MAX_INSPECTOR_SCROLL_POSITIONS) {
            inspectorScrollPositions.remove(inspectorScrollPositions.keySet().iterator().next());
        }
    }

    /**
     * Restores after layout ran; a stale selection or key wins over the saved offset. Ports with no
     * saved offset are left at the natural top instead of being reset after the user scrolled.
     */
    private void restoreInspectorScroll(String portName) {
        Double saved = inspectorScrollPositions.get(portName);
        if (saved == null) {
            return;
        }
        double target = saved;
        Platform.runLater(() -> {
            PortRow current = selectedRow();
            if (portName.equals(inspectorScrollKey) && current != null
                    && current.name().equals(portName)) {
                // The skin clamps vvalue during the next layout, so lay the rebuilt content out
                // before applying the saved offset; otherwise the restore is lost on a slow pulse.
                inspectorScroll.applyCss();
                inspectorScroll.layout();
                inspectorScroll.setVvalue(target);
            }
        });
    }

    @FXML
    private void onInspectorCollapse() {
        if (!inspectorOpen.get()) {
            return;
        }
        inspectorOpen.set(false);
        // Do not trap focus inside a hidden aside.
        portsTable.requestFocus();
    }

    @FXML
    private void onInspectorOpen() {
        if (inspectorOpen.get()) {
            return;
        }
        inspectorOpen.set(true);
        PortRow selected = selectedRow();
        if (selected != null) {
            restoreInspectorScroll(selected.name());
        }
        // The rail button disappears with the rail; hand focus to a visible control, not nowhere.
        inspectorCollapseButton.requestFocus();
    }

    private void reloadSelectedInspector() {
        PortRow current = selectedRow();
        if (current == null) {
            return;
        }
        detailsDebounce.stop();
        pendingDetailsRow = null;
        inspector.showLoading(current);
        fetchDetails(current);
    }

    private List<SelectGroup> visibleSelectGroups() {
        return selectGroupsLoaded ? selectGroups : List.of();
    }

    /**
     * Latest version for the inspector's downloaded row: only an outdated row whose key is still
     * pre-fetched has one, so no optimistic or stale entry survives a failed check.
     */
    private String prefetchedLatest(PortRow row) {
        return row != null && row.outdated() && state.prefetchedKeys().contains(row.key())
                ? row.latestVersion()
                : null;
    }

    /**
     * Reads details and the select summary together so the first inspector show is not delayed
     * twice. A failed summary read only hides its section; it never fails the details.
     */
    private void fetchDetails(PortRow selected) {
        int request = ++inspectorRequest;
        CompletableFuture<SelectLoad> groupsFuture = loadSelectGroups();
        gateway.details(selected.name())
                .handle((details, error) -> new DetailsLoad(
                        error == null ? details : null,
                        error == null ? "" : rootMessage(error),
                        error == null && details != null ? buildFacts(details) : BuildFacts.empty()))
                .thenCombine(groupsFuture, Combined::new)
                .whenComplete((combined, error) -> Platform.runLater(() -> {
                    if (request != inspectorRequest) {
                        return;
                    }
                    PortRow current = selectedRow();
                    if (current == null || !current.name().equals(selected.name())) {
                        return;
                    }
                    if (combined == null || combined.details().value() == null) {
                        // Blank text makes the inspector render its localized own error, so a
                        // later retranslate never replays an English literal.
                        inspector.showError(current, combined == null
                                ? ""
                                : combined.details().error());
                        return;
                    }
                    PortDetails details = combined.details().value();
                    detailsCache.put(selected.name(), details);
                    BuildFacts facts = combined.details().facts();
                    buildFactsCache.put(selected.name(), facts);
                    inspector.show(current, details, installedNames,
                            combined.select().loaded()
                                    ? combined.select().groups()
                                    : List.of(),
                            prefetchedLatest(current), facts.dates(), facts.origins());
                    restoreInspectorScroll(current.name());
                }));
    }

    /**
     * Loads the global select snapshot once per refresh. Concurrent selections share the in-flight
     * future; failures are remembered until the next refresh so there is no retry storm.
     */
    private CompletableFuture<SelectLoad> loadSelectGroups() {
        if (selectGroupsLoaded || selectGroupsFailed) {
            return CompletableFuture.completedFuture(
                    new SelectLoad(selectGroups, selectGroupsLoaded));
        }
        CompletableFuture<SelectLoad> inFlight = selectGroupsFuture;
        if (inFlight != null) {
            return inFlight;
        }
        CompletableFuture<SelectLoad> future = gateway.selectGroups()
                .handle((groups, error) -> new SelectLoad(
                        error == null && groups != null ? groups : List.of(),
                        error == null));
        selectGroupsFuture = future;
        future.whenComplete((load, error) -> Platform.runLater(() -> {
            if (selectGroupsFuture != future) {
                return;
            }
            selectGroupsFuture = null;
            if (load == null || !load.loaded()) {
                selectGroupsFailed = true;
                return;
            }
            selectGroups = load.groups();
            selectGroupsLoaded = true;
        }));
        return future;
    }

    private void invalidateSelectGroups() {
        selectGroups = List.of();
        selectGroupsLoaded = false;
        selectGroupsFailed = false;
        selectGroupsFuture = null;
    }

    private final class InspectorActions implements PortInspector.Actions {

        @Override
        public void openUrl(String url) {
            urlOpener.open(url);
        }

        @Override
        public void applyVariants(String portName, List<String> added, List<String> removed) {
            if (state.migrationRequired().get() || state.loading().get() || operationBusy.get()
                    || blank(portName)) {
                return;
            }
            PortRow selected = selectedRow();
            String version = selected != null && selected.name().equals(portName)
                    ? selected.port().version()
                    : activeVersion(portName);
            confirmInstall(InstallRequest.install(portName, version,
                    VariantTokens.of(added, removed), added, i18n.messages()));
        }

        @Override
        public void install(String portName, String version, List<String> added,
                            List<String> removed, List<String> selection) {
            if (state.migrationRequired().get() || state.loading().get() || operationBusy.get()
                    || blank(portName) || blank(version)) {
                return;
            }
            confirmInstall(InstallRequest.upgrade(portName, version,
                    VariantTokens.of(added, removed), selection, i18n.messages()));
        }

        /**
         * One confirmation for both install shapes. The request already carries the checked
         * selection, the delta and argv built from it, so nothing is re-parsed or re-read after
         * the user confirms.
         */
        private void confirmInstall(InstallRequest request) {
            confirmInstall(request, null);
        }

        /**
         * Same dialog with an optional follow-up command (activate the chosen build) queued in the
         * same privileged run, so one progress window covers the whole sticky-bar Apply.
         */
        private void confirmInstall(InstallRequest request, List<String> followUp) {
            PortOperationDialog.showInstall(state.modals(), i18n, request, portExecutable(), () -> {
                if (state.migrationRequired().get() || state.loading().get() || operationBusy.get()) {
                    return;
                }
                List<List<String>> commands = followUp == null
                        ? List.of(request.argv())
                        : List.of(request.argv(), followUp);
                runPrivileged(request.titleRef(), commands);
            });
        }

        @Override
        public void applyChanges(String portName, String versionOrNull, List<String> added,
                                 List<String> removed, List<String> selection) {
            if (state.migrationRequired().get() || state.loading().get() || operationBusy.get()
                    || blank(portName)) {
                return;
            }
            boolean activate = !blank(versionOrNull);
            boolean variants = (added != null && !added.isEmpty())
                    || (removed != null && !removed.isEmpty());
            if (!variants) {
                if (activate) {
                    runPrivileged(MessageRef.of("operation.activate", portName, versionOrNull),
                            List.of(MacPortsCommands.activate(portName, versionOrNull)));
                }
                return;
            }
            PortRow selected = selectedRow();
            String version = activate
                    ? versionOrNull
                    : selected != null && selected.name().equals(portName)
                            ? selected.port().version()
                            : activeVersion(portName);
            InstallRequest request = InstallRequest.install(portName, version,
                    VariantTokens.of(added, removed), selection, i18n.messages());
            confirmInstall(request, activate
                    ? MacPortsCommands.activate(portName, versionOrNull)
                    : null);
        }

        @Override
        public void activateVersion(String portName, String version) {
            if (state.migrationRequired().get() || blank(portName) || blank(version)) {
                return;
            }
            runPrivileged(MessageRef.of("operation.activate", portName, version),
                    List.of(MacPortsCommands.activate(portName, version)));
        }

        @Override
        public void upgrade(String portName) {
            if (state.migrationRequired().get() || blank(portName)) {
                return;
            }
            runPrivileged(MessageRef.of("operation.upgrade", portName),
                    List.of(MacPortsCommands.upgrade(portName)));
        }

        @Override
        public void uninstallVersion(String portName, String version) {
            if (state.migrationRequired().get() || state.loading().get() || operationBusy.get()
                    || blank(portName) || blank(version)) {
                return;
            }
            UninstallRequest request = uninstallRequest(portName, version);
            confirmUninstall(request, () -> runUninstall(request));
        }

        @Override
        public void selectGroup(String group, String choice) {
            if (blank(group) || blank(choice)) {
                return;
            }
            runPrivileged(MessageRef.of("operation.select", group, choice),
                    List.of(MacPortsCommands.selectSet(group, choice)));
        }

        @Override
        public void openPort(String portName) {
            navigateTo(portName);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    /** Probed {@code port} executable as text; empty when the status is unavailable. */
    private String portExecutable() {
        MacPortsStatus status = state.macPortsStatus().get();
        return status instanceof MacPortsStatus.Available available
                && available.executable() != null
                ? available.executable().toString()
                : "";
    }

    /**
     * Everything one per-build uninstall needs, built once so dialog wording and argv cannot
     * drift. Free of JavaFX so the toolbar and inspector paths are unit tested without a display.
     */
    record UninstallRequest(String name, String version, List<String> argv) { }

    /** Request for a table row; null when nothing is selected. */
    static UninstallRequest uninstallRequest(PortRow row) {
        return row == null
                ? null
                : uninstallRequest(row.name(), row.port().version());
    }

    /** Request for one build; the inspector path shares it with the toolbar. */
    static UninstallRequest uninstallRequest(String name, String version) {
        return new UninstallRequest(name, version,
                MacPortsCommands.uninstallVersion(name, version));
    }

    /**
     * Per-build confirmation on the shared modal shell; the callback runs only after the accent
     * action, so Cancel, Escape and the backdrop never uninstall anything.
     */
    private void confirmUninstall(UninstallRequest request, Runnable onConfirmed) {
        if (request == null) {
            return;
        }
        PortOperationDialog.showUninstall(state.modals(), i18n, request.name(), request.version(),
                () -> {
                    if (state.migrationRequired().get() || state.loading().get()
                            || operationBusy.get()) {
                        return;
                    }
                    onConfirmed.run();
                });
    }

    private void runUninstall(UninstallRequest request) {
        // The selection can move while the run is in flight, so the build is captured by value.
        pendingUninstallRow = rowFor(request.name(), request.version());
        runPrivileged(MessageRef.of("operation.uninstallVersion", request.name(),
                request.version()), List.of(request.argv()));
    }

    /** Active installed version for one port from the last refresh; empty when it vanished. */
    private String activeVersion(String name) {
        for (PortRow row : state.ports()) {
            if (row.active() && row.name().equals(name)) {
                return row.port().version();
            }
        }
        return "";
    }

    /** Current row for one exact build, or null when the table no longer lists it. */
    private PortRow rowFor(String name, String version) {        for (PortRow row : state.ports()) {
            if (row.name().equals(name) && row.port().version().equals(version)) {
                return row;
            }
        }
        return null;
    }

    private void refilter() {
        filtered.setPredicate(this::visible);
        outdatedFiltered.setPredicate(this::visibleInUpdates);
        updateEmptyText();
    }

    /**
     * Two-state sort cycle (#111): the table owns the header arrow, the SortedLists own the order.
     * A third click (JavaFX clears {@code sortOrder}) returns to ascending instead of unsorted;
     * the default order is restored only through the View menu.
     */
    private void applySortOrder() {
        List<TableColumn<PortRow, ?>> order = portsTable.getSortOrder();
        if (order.isEmpty()) {
            if (restoringDefaultOrder) {
                clearSortComparators();
                return;
            }
            TableColumn<PortRow, ?> last = lastSortColumn;
            if (last != null && !sortCycleQueued) {
                sortCycleQueued = true;
                Platform.runLater(() -> {
                    if (portsTable.getSortOrder().isEmpty()) {
                        last.setSortType(TableColumn.SortType.ASCENDING);
                        portsTable.getSortOrder().setAll(last);
                    }
                    sortCycleQueued = false;
                });
            }
            return;
        }
        TableColumn<PortRow, ?> column = order.get(0);
        lastSortColumn = column;
        PortsSort.Column kind = sortColumn(column);
        if (kind == null) {
            return;
        }
        Comparator<PortRow> comparator = PortsSort.comparator(kind, requestedNames,
                column.getSortType() == TableColumn.SortType.DESCENDING);
        sorted.setComparator(comparator);
        outdatedSorted.setComparator(comparator);
    }

    /** View menu: clear the column sort and fall back to the PortsOrdering source order. */
    void restoreDefaultOrder() {
        restoringDefaultOrder = true;
        try {
            portsTable.getSortOrder().clear();
            lastSortColumn = null;
            clearSortComparators();
        } finally {
            restoringDefaultOrder = false;
        }
    }

    private void clearSortComparators() {
        if (sorted != null) {
            sorted.setComparator(null);
        }
        if (outdatedSorted != null) {
            outdatedSorted.setComparator(null);
        }
    }

    private PortsSort.Column sortColumn(TableColumn<PortRow, ?> column) {
        if (column == portColumn) {
            return PortsSort.Column.NAME;
        }
        if (column == versionColumn) {
            return PortsSort.Column.VERSION;
        }
        if (column == installedDateColumn) {
            return PortsSort.Column.INSTALLED;
        }
        return null;
    }

    private boolean visible(PortRow row) {
        if (state.activeOnly().get() && !row.active()) {
            return false;
        }
        String filter = state.filter().get();
        return filter == null || filter.isBlank()
                || row.name().toLowerCase(Locale.ROOT)
                .contains(filter.strip().toLowerCase(Locale.ROOT));
    }

    /** Updates rows are always outdated; only the name filter narrows them. */
    private boolean visibleInUpdates(PortRow row) {
        String filter = state.filter().get();
        return filter == null || filter.isBlank()
                || row.name().toLowerCase(Locale.ROOT)
                .contains(filter.strip().toLowerCase(Locale.ROOT));
    }

    private void updateEmptyText() {
        if (emptyStateTitle == null) {
            return;
        }
        showEmptyAction(false);
        if (state.macPortsStatus().get() instanceof MacPortsStatus.NotFound) {
            emptyStateIcon.setGraphic(Icons.of(Feather.WIFI_OFF));
            emptyStateTitle.setText(i18n.t("ports.empty.missingTitle"));
            emptyStateText.setText(i18n.t("ports.empty.missingText"));
            showEmptyText(true);
            return;
        }
        if (state.outdatedView().get()) {
            updateUpdatesEmptyText();
            return;
        }
        // An empty install is not a filter result, even while the default filters are on.
        boolean filtering = state.installedTotal().get() > 0 && hasActiveFilters();
        if (filtering) {
            emptyStateIcon.setGraphic(Icons.of(Feather.SEARCH));
            emptyStateTitle.setText(i18n.t("ports.empty.installedFilterTitle"));
            showEmptyText(false);
            showEmptyAction(true);
            return;
        }
        emptyStateIcon.setGraphic(Icons.of(Feather.BOX));
        emptyStateTitle.setText(i18n.t("ports.empty.installTitle"));
        emptyStateText.setText(i18n.t("ports.empty.installText"));
        showEmptyText(true);
    }

    /** Clear-filters action: resets every control that narrows the installed list. */
    @FXML
    private void onClearFilters() {
        state.filter().set("");
        state.requestedOnly().set(false);
        state.activeOnly().set(false);
    }

    private void showEmptyText(boolean shown) {
        emptyStateText.setVisible(shown);
        emptyStateText.setManaged(shown);
    }

    private void showEmptyAction(boolean shown) {
        if (emptyStateAction == null) {
            return;
        }
        emptyStateAction.setVisible(shown);
        emptyStateAction.setManaged(shown);
    }

    /** Updates view: a failed read never claims "up to date". */
    private void updateUpdatesEmptyText() {
        showEmptyText(true);
        if (state.updateCheckFailed().get()) {
            emptyStateIcon.setGraphic(Icons.of(Feather.ALERT_TRIANGLE));
            emptyStateTitle.setText(i18n.t("ports.empty.updatesFailedTitle"));
            emptyStateText.setText(i18n.t("ports.empty.updatesFailedText"));
            return;
        }
        if (!state.outdatedRows().isEmpty() && filterTextPresent()) {
            emptyStateIcon.setGraphic(Icons.of(Feather.SEARCH));
            emptyStateTitle.setText(i18n.t("ports.empty.filterTitle"));
            emptyStateText.setText(i18n.t("ports.empty.filterText"));
            return;
        }
        emptyStateIcon.setGraphic(Icons.of(Feather.CHECK_CIRCLE));
        emptyStateTitle.setText(i18n.t("ports.empty.upToDateTitle"));
        emptyStateText.setText(i18n.t("ports.empty.upToDateText"));
    }

    /** Detected MacPorts prefix from the resolved executable; null when MacPorts is unavailable. */
    private String prefix() {
        MacPortsStatus status = state.macPortsStatus().get();
        if (!(status instanceof MacPortsStatus.Available available)
                || available.executable() == null) {
            return null;
        }
        return PrefixLayout.fromExecutable(available.executable())
                .map(layout -> layout.prefix().toString())
                .orElse(null);
    }

    private boolean filterTextPresent() {
        String text = state.filter().get();
        return text != null && !text.isBlank();
    }

    /** True when any filter narrows the table; drives the empty-state wording and the subtitle. */
    private boolean hasActiveFilters() {
        return filterTextPresent()
                || state.activeOnly().get() || state.requestedOnly().get();
    }

    /** Subtitle wording; package-private and toolkit-free so it is testable without JavaFX. */
    static String subtitle(int visible, int total, boolean filtered) {
        return subtitle(visible, total, filtered, Messages.english());
    }

    static String subtitle(int visible, int total, boolean filtered, Messages messages) {
        if (total <= 0) {
            return messages.t("ports.subtitleAll.other", 0);
        }
        // English agrees with the total, so the count picks the key before the pattern renders.
        String count = total == 1 ? ".one" : ".other";
        return filtered
                ? messages.t("ports.subtitleFiltered" + count, visible, total)
                : messages.t("ports.subtitleAll" + count, total);
    }

    /** Installed-screen header summary; toolkit-free so it is testable without JavaFX. */
    static String headerSummary(int visiblePorts, int myApps, int total, String prefix,
                                boolean filtered) {
        return headerSummary(visiblePorts, myApps, total, prefix, filtered, Messages.english());
    }

    /**
     * Three independently pluralised segments joined by one localized pattern. A missing prefix
     * falls back to the neutral entries wording: the screen never invents {@code /opt/local}.
     */
    static String headerSummary(int visiblePorts, int myApps, int total, String prefix,
                                boolean filtered, Messages messages) {
        if (prefix == null || prefix.isBlank()) {
            return subtitle(visiblePorts, total, filtered, messages);
        }
        String ports = messages.t("ports.head.ports" + plural(visiblePorts), visiblePorts);
        String apps = myApps == AppState.UNKNOWN_TOTAL
                ? messages.t("ports.head.myApps.unknown")
                : messages.t("ports.head.myApps" + plural(myApps), myApps);
        String totalText = total == 1
                ? messages.t("ports.head.total.one", prefix)
                : messages.t("ports.head.total.other", total, prefix);
        return messages.t("ports.head.summary", ports, apps, totalText);
    }

    private static String plural(int count) {
        return count == 1 ? ".one" : ".other";
    }

    private static String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? cause.getClass().getSimpleName() : message;
    }

    private record Loaded(List<PortEntry> entries, List<PortEntry> allEntries,
                          List<PortEntry> requestedEntries, Map<String, String> updates,
                          String outdatedError, String requestedError,
                          Map<String, Instant> dates) {
    }

    private record DetailsLoad(PortDetails value, String error, BuildFacts facts) {
    }

    private record BuildFacts(Map<String, Instant> dates,
                              Map<String, InstallDateResolver.Origin> origins) {

        private static BuildFacts empty() {
            return new BuildFacts(Map.of(), Map.of());
        }
    }

    private record SelectLoad(List<SelectGroup> groups, boolean loaded) {
    }

    private record Combined(DetailsLoad details, SelectLoad select) {
    }

    /**
     * Single-line port cell (#124): deterministic 18 px tile, name with the trailing markers.
     * Descriptions belong to the inspector; late description answers do not repaint rows.
     */
    private final class PortCell extends TableCell<PortRow, PortRow> {

        private final Label avatar = new Label();
        private final Label name = new Label();
        private final Label update = marker("U", "row-marker-update");
        private final Label homebrew = marker("HB", "row-marker-homebrew");
        private final Label inactive = marker("N/A", "row-marker-inactive");
        private final HBox markers = new HBox(4, update, homebrew, inactive);
        private final Label ready = new Label();
        private final Tooltip nameTooltip = new Tooltip();
        private final Tooltip updateTooltip = new Tooltip();
        private final Tooltip homebrewTooltip = new Tooltip();
        private final Tooltip inactiveTooltip = new Tooltip();
        private final Tooltip readyTooltip = new Tooltip();
        private final HBox box = new HBox(9, avatar, name, markers, ready);

        private PortCell() {
            avatar.getStyleClass().addAll("port-avatar", "port-row-avatar");
            name.getStyleClass().add("port-row-name");
            name.setMinWidth(0);
            name.setMaxWidth(Double.MAX_VALUE);
            name.setTextOverrun(OverrunStyle.ELLIPSIS);
            name.setTooltip(nameTooltip);
            HBox.setHgrow(name, Priority.ALWAYS);
            markers.setAlignment(Pos.CENTER_RIGHT);
            markers.setMinWidth(Region.USE_PREF_SIZE);
            markers.setMaxWidth(Region.USE_PREF_SIZE);
            update.setTooltip(updateTooltip);
            homebrew.setTooltip(homebrewTooltip);
            inactive.setTooltip(inactiveTooltip);
            ready.getStyleClass().addAll("badge", "ready-badge");
            ready.setMinWidth(Region.USE_PREF_SIZE);
            ready.setMaxHeight(Region.USE_PREF_SIZE);
            ready.setTooltip(readyTooltip);
            box.setAlignment(Pos.CENTER_LEFT);
        }

        @Override
        protected void updateItem(PortRow row, boolean empty) {
            super.updateItem(row, empty);
            if (empty || row == null) {
                setGraphic(null);
                clearMarkerState();
                return;
            }
            String portName = row.name();
            avatar.setText(PortMonogram.monogram(portName));
            avatar.getStyleClass().removeIf(style -> style.startsWith("tint-"));
            avatar.getStyleClass().add("tint-" + PortMonogram.tintIndex(portName));
            name.setText(portName);
            nameTooltip.setText(portName);
            boolean narrow = breakpoint.get() == LayoutBreakpoint.NARROW;
            avatar.setVisible(!narrow);
            avatar.setManaged(!narrow);
            applyMarkers(row);
            applyReady(row, narrow);
            setGraphic(box);
        }

        /**
         * Trailing compact tags: update available, Homebrew conflict and inactive build. An active,
         * current build carries none, so a clean row stays quiet.
         */
        private void applyMarkers(PortRow row) {
            boolean outdated = row.outdated();
            boolean conflict = homebrewConflict(row.name(), homebrewBinaries);
            boolean inactiveBuild = !row.active();

            if (outdated) {
                String text = i18n.t("ports.dot.update", row.port().baseVersion(),
                        row.latestVersion());
                updateTooltip.setText(text);
                update.setAccessibleText(text);
            }
            if (conflict) {
                String text = i18n.t("ports.row.homebrewTooltip");
                homebrewTooltip.setText(text);
                homebrew.setAccessibleText(text);
            }
            if (inactiveBuild) {
                String text = i18n.t("ports.dot.inactive");
                inactiveTooltip.setText(text);
                inactive.setAccessibleText(text);
            }
            showMarker(update, outdated);
            showMarker(homebrew, conflict);
            showMarker(inactive, inactiveBuild);
        }

        private void applyReady(PortRow row, boolean narrow) {
            boolean visible = row.outdated() && state.prefetchedKeys().contains(row.key())
                    && !narrow;
            ready.setVisible(visible);
            ready.setManaged(visible);
            if (!visible) {
                ready.setText("");
                readyTooltip.setText("");
                ready.setAccessibleText(null);
                return;
            }
            ready.setText(i18n.t("ports.readyBadge"));
            readyTooltip.setText(i18n.t("ports.readyTooltip", row.latestVersion()));
            ready.setAccessibleText(i18n.t("ports.readyAccessible", row.name(),
                    row.latestVersion()));
            ready.setVisible(true);
            ready.setManaged(true);
        }

        /** Drops tooltips and visibility so a reused cell is clean; the marker letters stay. */
        private void clearMarkerState() {
            for (Label label : List.of(update, homebrew, inactive)) {
                label.setVisible(false);
                label.setManaged(false);
                label.setAccessibleText(label.getText());
            }
            updateTooltip.setText("");
            homebrewTooltip.setText("");
            inactiveTooltip.setText("");
            ready.setVisible(false);
            ready.setManaged(false);
            ready.setText("");
            readyTooltip.setText("");
            ready.setAccessibleText(null);
        }
    }

    private static Label marker(String text, String tone) {
        Label label = new Label(text);
        label.getStyleClass().addAll("row-marker", tone);
        label.setMinWidth(Region.USE_PREF_SIZE);
        label.setMaxWidth(Region.USE_PREF_SIZE);
        label.setMaxHeight(Region.USE_PREF_SIZE);
        label.setAccessibleText(text);
        return label;
    }

    private static void showMarker(Label label, boolean visible) {
        label.setVisible(visible);
        label.setManaged(visible);
    }

    /** Single-line mono version; the ready/old badge sits in the port cell. */
    private final class VersionCell extends TableCell<PortRow, String> {

        private final Label version = new Label();
        private final Tooltip versionTooltip = new Tooltip();

        private VersionCell() {
            version.getStyleClass().add("version-label");
            version.setMinWidth(0);
            version.setMaxWidth(Double.MAX_VALUE);
            version.setTextOverrun(OverrunStyle.ELLIPSIS);
            version.setTooltip(versionTooltip);
        }

        @Override
        protected void updateItem(String text, boolean empty) {
            super.updateItem(text, empty);
            if (empty || text == null) {
                setGraphic(null);
                version.setText("");
                versionTooltip.setText("");
                return;
            }
            version.setText(text);
            versionTooltip.setText(text);
            setGraphic(version);
        }
    }

    /** Localized installation date, right aligned, with a hover-revealed row action overlay. */
    private final class InstalledDateCell extends TableCell<PortRow, String> {

        private final Tooltip tooltip = new Tooltip();
        private final Tooltip actionsTooltip = new Tooltip();
        private final Label date = new Label();
        private final Button actions = new Button("•••");
        private final StackPane overlay = new StackPane(date, actions);
        private final BooleanProperty menuOpen = new SimpleBooleanProperty(false);
        private final InvalidationListener rowState = observable -> updateActions();
        private TableRow<PortRow> boundRow;

        private InstalledDateCell() {
            getStyleClass().add("installed-date");
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setTooltip(tooltip);
            setAlignment(Pos.CENTER_RIGHT);
            date.getStyleClass().add("installed-date-text");
            date.setTextOverrun(OverrunStyle.ELLIPSIS);
            date.maxWidthProperty().bind(widthProperty().subtract(20));
            date.setAlignment(Pos.CENTER_RIGHT);
            // The quick-action overlay keeps its own 22 px on every row, so the date never
            // shifts when hover or selection reveals the button.
            date.setPadding(new Insets(0, ACTIONS_RESERVE, 0, 0));
            actions.getStyleClass().add("row-actions");
            actions.setMinSize(20, 20);
            actions.setPrefSize(20, 20);
            actions.setMaxSize(20, 20);
            // Unmanaged only while empty: revealing it never re-lays out a populated row.
            actions.setManaged(false);
            actions.setVisible(false);
            actions.setFocusTraversable(false);
            actions.setOnAction(event -> openMenu());
            Tooltip.install(actions, actionsTooltip);
            overlay.setAlignment(Pos.CENTER_RIGHT);
            StackPane.setAlignment(actions, Pos.CENTER_RIGHT);
            menuOpen.addListener(rowState);
            tableRowProperty().addListener((obs, old, row) -> bindRow(row));
        }

        @Override
        protected void updateItem(String text, boolean empty) {
            super.updateItem(text, empty);
            PortRow row = getTableRow() == null ? null : getTableRow().getItem();
            if (empty || text == null || row == null) {
                date.setText("");
                setText(null);
                setAccessibleText(null);
                tooltip.setText("");
                actionsTooltip.setText("");
                actions.setManaged(false);
                setGraphic(null);
                updateActions();
                return;
            }
            String label = i18n.t("ports.rowActions", row.name());
            date.setText(text);
            setAccessibleText(text);
            String full = InstallDateText.tooltip(row.installedAt(), i18n.localeValue());
            tooltip.setText(full == null ? text : full);
            actions.setAccessibleText(label);
            actionsTooltip.setText(label);
            actions.setManaged(true);
            setGraphic(overlay);
            updateActions();
        }

        /** Rebinds the hover/selection/focus listeners when the virtual flow reuses the row. */
        private void bindRow(TableRow<PortRow> row) {
            if (boundRow != null) {
                boundRow.hoverProperty().removeListener(rowState);
                boundRow.selectedProperty().removeListener(rowState);
                boundRow.focusedProperty().removeListener(rowState);
            }
            boundRow = row;
            if (row != null) {
                row.hoverProperty().addListener(rowState);
                row.selectedProperty().addListener(rowState);
                row.focusedProperty().addListener(rowState);
            }
            updateActions();
        }

        private void updateActions() {
            boolean show = !isEmpty() && getItem() != null && boundRow != null
                    && boundRow.getIndex() == getIndex()
                    && (boundRow.isHover() || boundRow.isSelected() || boundRow.isFocused()
                    || menuOpen.get());
            actions.setVisible(show);
            actions.setMouseTransparent(!show);
        }

        /** Same menu as right-click, anchored to the button; Escape chain and focus restore stay. */
        private void openMenu() {
            PortRow row = boundRow == null ? null : boundRow.getItem();
            if (row == null || boundRow.getIndex() != getIndex()) {
                return;
            }
            portsTable.getSelectionModel().select(boundRow.getIndex());
            Bounds bounds = actions.localToScreen(actions.getBoundsInLocal());
            if (bounds == null) {
                return;
            }
            menuOpen.set(true);
            showRowContextMenu(row, bounds.getMinX(), bounds.getMaxY());
            if (rowContextMenu != null) {
                rowContextMenu.addEventHandler(WindowEvent.WINDOW_HIDDEN,
                        event -> menuOpen.set(false));
            } else {
                menuOpen.set(false);
            }
        }
    }

    /**
     * #89 keyboard contract: arrows/Home/End move the selection, Enter/Space open the inspector and
     * Shift+F10 or the context-menu key open the row menu. Modifier chords pass through untouched
     * so the shell shortcut layer (#86) keeps its own keys.
     */
    private void onTableKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == KeyCode.CONTEXT_MENU || (code == KeyCode.F10 && event.isShiftDown())) {
            showRowMenuForSelection();
            event.consume();
            return;
        }
        if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
            openInspectorForSelection();
            event.consume();
            return;
        }
        if (event.isShiftDown() || event.isControlDown() || event.isAltDown()
                || event.isMetaDown()) {
            return;
        }
        int target = ListKeyNavigation.target(
                portsTable.getSelectionModel().getSelectedIndex(),
                portsTable.getItems().size(), code);
        if (target < 0) {
            return;
        }
        portsTable.getSelectionModel().select(target);
        portsTable.scrollTo(target);
        event.consume();
    }

    /** Opens the shared inspector without moving focus off the table, so its focus ring stays. */
    private void openInspectorForSelection() {
        PortRow row = selectedRow();
        if (row == null) {
            return;
        }
        if (!inspectorOpen.get()) {
            inspectorOpen.set(true);
            restoreInspectorScroll(row.name());
        }
        portsTable.requestFocus();
    }

    /** Context-menu key path: anchor a fresh #46 menu to the selected row. */
    private void showRowMenuForSelection() {
        int index = portsTable.getSelectionModel().getSelectedIndex();
        PortRow row = selectedRow();
        if (row == null) {
            return;
        }
        TableRow<?> cell = rowCell(index);
        Bounds bounds = cell == null ? null : cell.localToScreen(cell.getBoundsInLocal());
        if (bounds == null) {
            return;
        }
        showRowContextMenu(row, bounds.getMinX() + 24, bounds.getMaxY());
    }

    /** First laid-out row for an index; the virtual flow keeps only visible rows. */
    private TableRow<?> rowCell(int index) {
        for (Node node : portsTable.lookupAll(".table-row-cell")) {
            if (node instanceof TableRow<?> row && !row.isEmpty() && row.getIndex() == index) {
                return row;
            }
        }
        return null;
    }

    /** One right-click: select the row first, then show a freshly built menu at the pointer. */
    private void onRowContextMenu(PortRowCell cell, ContextMenuEvent event) {
        PortRow row = cell.getItem();
        if (cell.isEmpty() || row == null) {
            return;
        }
        event.consume();
        portsTable.getSelectionModel().select(cell.getIndex());
        showRowContextMenu(row, event.getScreenX(), event.getScreenY());
    }

    /** Shared mouse/keyboard menu: replaces the live one, bounded items, focus restore. */
    private void showRowContextMenu(PortRow row, double screenX, double screenY) {
        // One menu at a time (#96): hide the previous popup before the new one exists.
        ContextMenu previous = rowContextMenu;
        rowContextMenu = null;
        if (previous != null && previous.isShowing()) {
            previous.hide();
        }
        ContextMenu menu = buildContextMenu(row);
        menu.setOnHidden(hidden -> {
            if (rowContextMenu == menu) {
                rowContextMenu = null;
            }
            // Never steal focus from a progress window opened by the chosen action.
            Window window = portsTable.getScene() == null ? null : portsTable.getScene().getWindow();
            if (window == null || window.isFocused()) {
                portsTable.requestFocus();
            }
        });
        menu.show(portsTable, screenX, screenY);
        applyOwnerStylesheets(menu);
        installCopyShortcut(menu, row);
        rowContextMenu = menu;
    }

    /** Escape chain seam (#86): closes the live menu; {@code true} when it was showing. */
    private boolean dismissContextMenu() {
        ContextMenu menu = rowContextMenu;
        if (menu != null && menu.isShowing()) {
            menu.hide();
            return true;
        }
        return false;
    }

    /**
     * Cmd+C copies the selected port name while the row menu is open (#86). The popup owns its own
     * scene, so the filter lives there; a text field never runs this path.
     */
    private void installCopyShortcut(ContextMenu menu, PortRow row) {
        Scene popup = menu.getScene();
        if (popup == null) {
            return;
        }
        popup.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (ShortcutMap.COPY_NAME.match(event)) {
                event.consume();
                copyToClipboard(row.name(), "ports.menu.copiedName");
                menu.hide();
            }
        });
    }

    /** Popups own a scene; share the app stylesheet so the chip and theme tokens resolve. */
    private void applyOwnerStylesheets(ContextMenu menu) {
        Scene popup = menu.getScene();
        Scene owner = portsTable.getScene();
        if (popup != null && owner != null) {
            popup.getStylesheets().setAll(owner.getStylesheets());
        }
    }

    /** Builds the prototype menu for one row; items are bounded and rebuilt on every open. */
    ContextMenu buildContextMenu(PortRow row) {
        ContextMenu menu = new ContextMenu();
        menu.getStyleClass().add("port-context-menu");
        List<PortContextMenuModel.Item> items = PortContextMenuModel.items(row,
                requestedNames.contains(row.name()), requestedKnown, mutationBlocked());
        for (PortContextMenuModel.Item item : items) {
            if (item.hidden()) {
                continue;
            }
            if (item.separatorBefore() && !menu.getItems().isEmpty()) {
                menu.getItems().add(new SeparatorMenuItem());
            }
            menu.getItems().add(contextMenuItem(item, row));
        }
        return menu;
    }

    /** A read or privileged run blocks every mutating menu action; copy and reveal stay open. */
    private boolean mutationBlocked() {
        return state.migrationRequired().get() || operationBusy.get() || state.loading().get();
    }

    private MenuItem contextMenuItem(PortContextMenuModel.Item item, PortRow row) {
        String label = item.labelArgs().isEmpty()
                ? i18n.t(item.labelKey())
                : i18n.t(item.labelKey(), item.labelArgs().toArray());
        if (item.action() == PortContextMenuModel.Action.COPY_NAME) {
            return copyNameItem(item, row, label);
        }
        MenuItem menuItem = new MenuItem(label);
        menuItem.setId(contextMenuItemId(item.action()));
        menuItem.setDisable(item.disabled());
        menuItem.setGraphic(Icons.of(contextMenuIcon(item.action())));
        menuItem.setOnAction(event -> performContextAction(item.action(), row));
        return menuItem;
    }

    private MenuItem copyNameItem(PortContextMenuModel.Item item, PortRow row, String label) {
        Label text = new Label(label);
        text.getStyleClass().add("context-menu-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label chip = ShortcutChip.of(i18n.t("ports.menu.shortcutCopy"));
        HBox content = new HBox(8, text, spacer, chip);
        content.getStyleClass().add("context-menu-row");
        content.setAlignment(Pos.CENTER_LEFT);
        content.setAccessibleText(label);
        CustomMenuItem menuItem = new CustomMenuItem(content, true);
        menuItem.setId(contextMenuItemId(item.action()));
        menuItem.setDisable(item.disabled());
        menuItem.setOnAction(event -> performContextAction(item.action(), row));
        return menuItem;
    }

    private static String contextMenuItemId(PortContextMenuModel.Action action) {
        return switch (action) {
            case UPGRADE -> "ctxUpgrade";
            case ACTIVATE -> "ctxActivate";
            case UNINSTALL -> "ctxUninstall";
            case MARK -> "ctxMark";
            case COPY_NAME -> "ctxCopyName";
            case COPY_BUILD -> "ctxCopyBuild";
            case REVEAL -> "ctxReveal";
        };
    }

    private static Feather contextMenuIcon(PortContextMenuModel.Action action) {
        return switch (action) {
            case UPGRADE -> Feather.REFRESH_CW;
            case ACTIVATE -> Feather.CHECK;
            case UNINSTALL -> Feather.TRASH_2;
            case MARK -> Feather.HEART;
            case COPY_NAME, COPY_BUILD -> Feather.COPY;
            case REVEAL -> Feather.FOLDER;
        };
    }

    private void performContextAction(PortContextMenuModel.Action action, PortRow row) {
        switch (action) {
            case UPGRADE -> upgradePort(row);
            case ACTIVATE -> activatePort(row);
            case UNINSTALL -> uninstallRow(row);
            case MARK -> markRequested(row);
            case COPY_NAME -> copyToClipboard(row.name(), "ports.menu.copiedName");
            case COPY_BUILD -> copyToClipboard(
                    SoftwareFolders.specifier(row.name(), row.port().version()),
                    "ports.menu.copiedBuild");
            case REVEAL -> revealSoftwareFolder(row);
        }
    }

    /** Toggles the MacPorts requested flag through the one privileged path; refresh follows. */
    private void markRequested(PortRow row) {
        if (mutationBlocked() || !requestedKnown) {
            return;
        }
        boolean requested = requestedNames.contains(row.name());
        MessageRef title = requested
                ? MessageRef.of("operation.unsetRequested", row.name())
                : MessageRef.of("operation.setRequested", row.name());
        List<String> argv = requested
                ? MacPortsCommands.unsetRequested(row.name())
                : MacPortsCommands.setRequested(row.name());
        runPrivileged(title, List.of(argv));
    }

    /**
     * Exports the requested scope with the active build's variants. The CLI read and the file
     * write stay off the FX thread; only the save dialog and the status line touch JavaFX.
     */
    private void onExportMyApps() {
        if (profileBusy) {
            return;
        }
        profileBusy = true;
        gateway.installed(true).whenComplete((entries, error) -> Platform.runLater(() -> {
            if (error != null || entries == null) {
                profileBusy = false;
                state.toasts().error("my-apps-export",
                        i18n.t("profile.export.readFailed", error == null ? "" : rootMessage(error)));
                return;
            }
            List<MyAppsProfile.Entry> profile = MyAppsProfile.fromInstalled(entries);
            FileChooser chooser = new FileChooser();
            chooser.setTitle(i18n.t("profile.export.title"));
            chooser.setInitialFileName(MyAppsProfile.DEFAULT_FILE_NAME);
            chooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter(i18n.t("profile.fileFilter"), "*.txt"));
            java.io.File file = chooser.showSaveDialog(owner());
            if (file == null) {
                profileBusy = false;
                return;
            }
            Path target = file.toPath();
            String text = MyAppsProfile.serialize(profile, LocalDate.now());
            Thread.startVirtualThread(() -> {
                try {
                    Files.writeString(target, text, StandardCharsets.UTF_8);
                    Platform.runLater(() -> {
                        profileBusy = false;
                        state.toasts().success("my-apps-export", i18n.t("profile.export.done",
                                profile.size(), target.getFileName()));
                    });
                } catch (IOException | RuntimeException failure) {
                    Platform.runLater(() -> {
                        profileBusy = false;
                        state.toasts().error("my-apps-export",
                                i18n.t("profile.writeFailed"));
                    });
                }
            });
        }));
    }

    /**
     * Reads a list file off the FX thread, compares it with the full installed set and installs
     * only the entries the confirmation dialog returns. Nothing mutates before that confirmation.
     */
    private void onImportMyApps() {
        if (profileBusy || mutationBlocked()) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle(i18n.t("profile.import.title"));
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(i18n.t("profile.fileFilter"), "*.txt"));
        java.io.File file = chooser.showOpenDialog(owner());
        if (file == null) {
            return;
        }
        Path source = file.toPath();
        profileBusy = true;
        Thread.startVirtualThread(() -> {
            MyAppsProfile.Result result = MyAppsProfile.read(source);
            Platform.runLater(() -> {
                if (!result.loaded()) {
                    profileBusy = false;
                    showProfileError(result.problem());
                    return;
                }
                gateway.installed(false).whenComplete((installed, error) -> Platform.runLater(() -> {
                    if (error != null || installed == null) {
                        profileBusy = false;
                        showCompareFailure(error == null ? "" : rootMessage(error));
                        return;
                    }
                    List<String> names = installed.stream().map(PortEntry::name).toList();
                    MyAppsProfile.Plan plan = MyAppsProfile.plan(result.entries(), names);
                    profileBusy = false;
                    confirmImport(plan);
                }));
            });
        });
    }

    /** Confirmation gate: one checkbox per installable entry, one privileged command each. */
    private void confirmImport(MyAppsProfile.Plan plan) {
        MyAppsImportDialog.show(state.modals(), i18n, plan, entries -> {
            if (entries.isEmpty()) {
                state.toasts().warning("my-apps-import", i18n.t("profile.import.noneSelected"));
                return;
            }
            List<List<String>> commands = new ArrayList<>(entries.size());
            for (MyAppsProfile.Entry entry : entries) {
                commands.add(MacPortsCommands.installWithVariants(
                        entry.name(), entry.variants(), List.of()));
            }
            runPrivileged(MessageRef.of("operation.importMyApps", entries.size()), commands);
        });
    }

    private void showProfileError(MyAppsProfile.Problem problem) {
        ProfileErrorDialog.show(state.modals(), i18n, problem);
    }

    private void showCompareFailure(String rootCause) {
        ProfileErrorDialog.showCompareFailure(state.modals(), i18n, rootCause);
    }

    private void copyToClipboard(String text, String noticeKey) {
        try {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
            state.toasts().success("copy:" + noticeKey + ':' + text, i18n.t(noticeKey));
        } catch (RuntimeException | LinkageError unavailable) {
            state.toasts().error("copy-failed", i18n.t("ports.menu.copyFailed"));
        }
    }

    /** Read-only reveal: the folder stat and {@code open} run off the FX thread, no mutation. */
    private void revealSoftwareFolder(PortRow row) {
        String name = row.name();
        Optional<Path> folder = SoftwareFolders.folderFor(name);
        if (folder.isEmpty()) {
            state.toasts().warning("reveal-folder", i18n.t("ports.menu.revealFailed", name));
            return;
        }
        Path path = folder.get();
        Thread.startVirtualThread(() -> {
            if (!reveal(path)) {
                Platform.runLater(() -> state.toasts().warning("reveal-folder",
                        i18n.t("ports.menu.revealFailed", name)));
            }
        });
    }

    private static boolean reveal(Path folder) {
        try {
            if (!Files.isDirectory(folder)) {
                return false;
            }
            new ProcessBuilder("/usr/bin/open", folder.toString()).start();
            return true;
        } catch (IOException | RuntimeException unavailable) {
            return false;
        }
    }

    /** True when the press landed on the row-actions overlay; the row toggle must not eat it. */
    private static boolean isRowActionTarget(Object target) {
        Node node = target instanceof Node candidate ? candidate : null;
        while (node != null) {
            if (node.getStyleClass().contains("row-actions")) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    /** Dims rows whose version is inactive; a second press on the selected row toggles it off. */
    private final class PortRowCell extends TableRow<PortRow> {

        private PortRowCell() {
            addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (event.getButton() == MouseButton.PRIMARY && !isEmpty() && isSelected()
                        && !isRowActionTarget(event.getTarget())) {
                    portsTable.getSelectionModel().clearSelection();
                    event.consume();
                }
            });
            setOnContextMenuRequested(event -> onRowContextMenu(this, event));
        }

        @Override
        protected void updateItem(PortRow item, boolean empty) {
            super.updateItem(item, empty);
            getStyleClass().remove("inactive-row");
            if (!empty && item != null && !item.active()) {
                getStyleClass().add("inactive-row");
            }
            setAccessibleText(empty || item == null ? null : rowSpeech(item));
        }

        /** One sentence per row so VoiceOver reads name, version and state together (#131). */
        private String rowSpeech(PortRow row) {
            if (row.outdated()) {
                return i18n.t("ports.rowAccessibleUpdate", row.name(), row.port().baseVersion(),
                        row.latestVersion());
            }
            return i18n.t(row.active()
                    ? "ports.rowAccessibleActive"
                    : "ports.rowAccessibleInactive", row.name(), row.port().baseVersion());
        }
    }
}
