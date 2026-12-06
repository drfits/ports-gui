package com.drfits.ports.portsgui.ui.search;

import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.core.CategoryBrowse;
import com.drfits.ports.portsgui.core.CuratedCatalog;
import com.drfits.ports.portsgui.core.CuratedSections;
import com.drfits.ports.portsgui.core.FailureTail;
import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.InstallRequest;
import com.drfits.ports.portsgui.core.LineRing;
import com.drfits.ports.portsgui.core.LruCache;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.MessageRef;
import com.drfits.ports.portsgui.core.OperationExit;
import com.drfits.ports.portsgui.core.PortMonogram;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.core.PortSearchParser;
import com.drfits.ports.portsgui.core.PortSearchRanker;
import com.drfits.ports.portsgui.core.PrivilegeOutcome;
import com.drfits.ports.portsgui.core.SearchCategories;
import com.drfits.ports.portsgui.core.SearchMetaText;
import com.drfits.ports.portsgui.core.VariantTokens;
import com.drfits.ports.portsgui.ui.AppActions;
import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.Icons;
import com.drfits.ports.portsgui.ui.ListKeyNavigation;
import com.drfits.ports.portsgui.ui.badges.Badge;
import com.drfits.ports.portsgui.ui.components.SearchField;
import com.drfits.ports.portsgui.ui.operation.OperationRun;
import com.drfits.ports.portsgui.ui.operation.OperationTitles;
import com.drfits.ports.portsgui.ui.WindowLifecycle;
import com.drfits.ports.portsgui.ui.ports.InstallPreviewPane;
import com.drfits.ports.portsgui.ui.ports.PortOperationDialog;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Search screen: one toolbar query field, a one-line meta row over the bundled catalog, the live
 * results table and the adaptive install preview. The controller keeps one raw result set for the
 * current query, applies the library and category filters locally, and drops stale responses.
 */
public final class SearchController implements AutoCloseable, InstallPreviewPane.Actions,
        WindowLifecycle {

    private static final Logger LOG = Logger.getLogger(SearchController.class.getName());

    /** Quiet period before a query reaches MacPorts; the index scan is slow. */
    static final Duration DEBOUNCE = Duration.millis(300);
    /** Fewer characters than this never touch the CLI. */
    static final int MIN_QUERY = 2;
    /** Below this viewport width the curated grid reflows to a single column. */
    static final double TWO_COLUMN_MIN_WIDTH = 720;
    /** At or above this window width the preview sits beside the list; below it replaces the list. */
    static final double PREVIEW_INLINE_MIN_WIDTH = 1000;
    private static final int DETAIL_CACHE_SIZE = 50;
    /** Live browse answers cached by workflow group: bounded, never the raw CLI output. */
    private static final int BROWSE_CACHE_SIZE = 4;
    /** Marks the literal {@code port} run inside the localized error sentence. */
    private static final String MONO_SENTINEL = "\u0001";
    /** Inline preview pane width; the curated grid leaves exactly this strip on the right. */
    private static final double PREVIEW_WIDTH = 320;
    private static final double PREVIEW_GAP = 16;
    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    /** Pulses spent chasing the card after the strip reflows the grid from two columns to one. */
    private static final int SCROLL_PASSES = 6;
    /** Minimum breathing room between the revealed card and the viewport edges, in px. */
    private static final double SCROLL_MARGIN = 12;

    private final PortsGateway gateway;
    private final UrlOpener urlOpener;
    private final I18n i18n;
    private final AppState state;
    private final CuratedCatalog catalog;
    private final AppActions actions;
    private final ObservableList<PortSearchHit> results = FXCollections.observableArrayList();
    private final PauseTransition debounce = new PauseTransition(DEBOUNCE);
    private final LruCache<String, InstallPreview> previewCache =
            new LruCache<>(DETAIL_CACHE_SIZE);
    private final LruCache<String, CategoryBrowse> browseCache =
            new LruCache<>(BROWSE_CACHE_SIZE);
    private final InvalidationListener localeListener = observable -> retranslate();
    private final ListChangeListener<PortRow> installedListener =
            change -> updateInstalledNames();
    private final List<Region> curatedGroups = new ArrayList<>(CuratedSections.MAX_SECTIONS);
    private final InvalidationListener viewportListener = observable -> reflowCuratedGroups();
    private final ChangeListener<Number> sceneWidthListener =
            (observable, old, width) -> applyBreakpoint(width.doubleValue());

    @FXML
    private VBox searchRoot;
    @FXML
    private Label metaLead;
    @FXML
    private Label metaDetail;
    @FXML
    private Label catalogTitle;
    @FXML
    private Label catalogNote;
    @FXML
    private Label catalogEmpty;
    @FXML
    private SearchField searchEditor;
    @FXML
    private CheckBox hideLibraryCheck;
    @FXML
    private MenuButton categoryFilter;
    @FXML
    private TableView<PortSearchHit> resultsTable;
    @FXML
    private TableColumn<PortSearchHit, String> nameColumn;
    @FXML
    private TableColumn<PortSearchHit, String> categoryColumn;
    @FXML
    private Label resultsPlaceholder;
    @FXML
    private HBox resultsLayout;
    @FXML
    private VBox detailPanel;
    @FXML
    private ScrollPane curatedScroll;
    @FXML
    private GridPane curatedGrid;
    @FXML
    private StackPane bodyStack;
    @FXML
    private VBox statePanel;
    @FXML
    private Label stateIcon;
    @FXML
    private Label stateTitle;
    @FXML
    private TextFlow stateText;
    @FXML
    private Button stateAction;

    private TextField queryField;
    private long searchSeq;
    private long detailSeq;
    private long browseSeq;
    private String selectedName = "";
    private String pendingScrollName = "";
    private int scrollPasses;
    private Stage stage = Stage.CURATED;
    private String lastTerm = "";
    private List<PortSearchHit> allHits = List.of();
    private List<PortSearchHit> curatedHits = List.of();
    private List<PortSearchHit> visibleHits = List.of();
    private int curatedColumns;
    private List<String> currentCategories = List.of();
    private Set<String> installedNames = Set.of();
    private CategoryOption selectedOption;
    private CategoryBrowse browseResult = CategoryBrowse.empty();
    private int browseInstalled;
    private int browseTotal;
    private boolean rebuildingCategories;
    private boolean restoringSelection;
    private boolean previewOpen;
    private boolean inlinePreview;
    private boolean layoutReady;
    private InstallPreview currentPreview;
    private InstallPreviewPane previewPane;
    private Scene boundScene;
    private boolean windowSuspended;

    private enum Stage {
        CURATED, BUSY, BROWSE_BUSY, RESULTS, BROWSE, EMPTY, EMPTY_CATEGORY, BROWSE_EMPTY, ERROR
    }

    /** One mutually exclusive choice in the category pop-up: a workflow group or a raw category. */
    private record CategoryOption(String label, CuratedCatalog.Category group, String category) {

        boolean isGroup() {
            return group != null;
        }

        boolean isAll() {
            return group == null && category == null;
        }
    }

    public SearchController(PortsGateway gateway, UrlOpener urlOpener, I18n i18n,
                            AppState state, CuratedCatalog catalog, AppActions actions) {
        this.gateway = gateway;
        this.urlOpener = urlOpener;
        this.i18n = i18n;
        this.state = state;
        this.catalog = catalog;
        this.actions = actions;
    }

    @FXML
    private void initialize() {
        // With the catalog preview open the results layout is just a right-hand strip; letting it
        // pick through its transparent area keeps every card clickable behind it.
        resultsLayout.setPickOnBounds(false);
        resultsTable.setItems(results);
        // Same 34 px row as the Installed table (#141): the row keeps a fixed height instead of
        // growing by its border, so both lists share one rhythm.
        resultsTable.setFixedCellSize(34);
        nameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().name()));
        categoryColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                String.join(", ", cell.getValue().categories())));
        nameColumn.setCellFactory(column -> resultNameCell());
        categoryColumn.setCellFactory(column -> resultCategoryCell());
        searchEditor.setInputId("queryField");
        queryField = searchEditor.textField();
        debounce.setOnFinished(event -> runSearch(queryField.getText()));
        queryField.textProperty().addListener((obs, old, value) -> onQueryChanged(value));
        resultsTable.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, value) -> onSelected(value));
        resultsTable.addEventFilter(KeyEvent.KEY_PRESSED, this::onResultsKeyPressed);
        hideLibraryCheck.setSelected(true);
        hideLibraryCheck.selectedProperty().addListener(
                (obs, old, value) -> onLibraryFilterChanged());
        stateAction.setOnAction(event -> onStateAction());
        previewPane = new InstallPreviewPane(this, state.operation().running(), i18n);
        previewPane.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(previewPane, Priority.ALWAYS);
        detailPanel.getChildren().setAll(previewPane);
        detailPanel.setVisible(false);
        detailPanel.setManaged(false);
        i18n.locale().addListener(localeListener);
        state.ports().addListener(installedListener);
        curatedScroll.viewportBoundsProperty().addListener(viewportListener);
        searchRoot.sceneProperty().addListener((obs, oldScene, scene) -> attachScene(scene));
        actions.bindSearchFocus(this::focusQuery);
        updateInstalledNames();
        retranslate();
    }

    /**
     * One width listener per cached view: the preview threshold measures the window, because the
     * shell's sidebar consumes 190 px above 720 px. Search never reuses {@code LayoutBreakpoint}.
     */
    private void attachScene(Scene scene) {
        if (boundScene != null) {
            boundScene.widthProperty().removeListener(sceneWidthListener);
        }
        boundScene = scene;
        if (scene != null) {
            scene.widthProperty().addListener(sceneWidthListener);
            applyBreakpoint(scene.getWidth());
        }
    }

    /** Pure threshold used by the layout test: at 1000 px the preview is inline. */
    static boolean inlinePreview(double sceneWidth) {
        return sceneWidth >= PREVIEW_INLINE_MIN_WIDTH;
    }

    private void applyBreakpoint(double sceneWidth) {
        if (sceneWidth <= 0) {
            return;
        }
        boolean next = inlinePreview(sceneWidth);
        boolean changed = next != inlinePreview || !layoutReady;
        inlinePreview = next;
        layoutReady = true;
        if (changed) {
            updatePreviewLayout();
        }
    }

    /** Result row: monogram, name, installed/subport badge; single line, no description. */
    private TableCell<PortSearchHit, String> resultNameCell() {
        return new TableCell<>() {
            private final Label avatar = new Label();
            private final Label name = new Label();
            private final Label installed = Badge.of(i18n.t("search.installed"), Badge.Tone.SUCCESS);
            private final Label subport =
                    Badge.of(i18n.t("search.subportBadge"), Badge.Tone.NEUTRAL);
            private final HBox box = new HBox(8, avatar, name, installed, subport);

            {
                avatar.getStyleClass().addAll("port-avatar", "result-avatar");
                name.getStyleClass().add("result-name");
                installed.getStyleClass().add("installed-badge");
                subport.getStyleClass().add("subport-badge");
                box.setAlignment(Pos.CENTER_LEFT);
                name.setMinWidth(0);
                setGraphic(box);
            }

            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                PortSearchHit hit = getTableRow() == null ? null : getTableRow().getItem();
                if (empty || value == null || hit == null) {
                    setGraphic(null);
                    return;
                }
                avatar.setText(PortMonogram.monogram(hit.name()));
                avatar.getStyleClass().removeIf(style -> style.startsWith("tint-"));
                avatar.getStyleClass().add("tint-" + PortMonogram.tintIndex(hit.name()));
                name.setText(hit.name());
                installed.setText(i18n.t("search.installed"));
                subport.setText(i18n.t("search.subportBadge"));
                boolean isInstalled = installedNames.contains(hit.name());
                installed.setVisible(isInstalled);
                installed.setManaged(isInstalled);
                boolean isSubport = hit.librarySubport();
                subport.setVisible(isSubport);
                subport.setManaged(isSubport);
                setGraphic(box);
            }
        };
    }

    /** Category column: plain text, no chevron. */
    private TableCell<PortSearchHit, String> resultCategoryCell() {
        return new TableCell<>() {
            private final Label category = new Label();

            {
                category.getStyleClass().add("result-cat");
                setGraphic(category);
            }

            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) {
                    setGraphic(null);
                    return;
                }
                category.setText(value);
                setGraphic(category);
            }
        };
    }

    private void onQueryChanged(String value) {
        String term = value == null ? "" : value.strip();
        debounce.stop();
        if (term.length() < MIN_QUERY) {
            searchSeq++;
            browseSeq++;
            allHits = List.of();
            lastTerm = "";
            setBusy(false);
            if (selectedOption != null && selectedOption.category() != null) {
                selectedOption = null;
                categoryFilter.setText(i18n.t("search.allCategories"));
            }
            rebuildCurated();
            if (selectedOption != null && selectedOption.isGroup()) {
                browse(selectedOption.group());
                return;
            }
            stage = Stage.CURATED;
            applyFilters();
            return;
        }
        debounce.playFromStart();
    }

    private void runSearch(String value) {
        String term = value == null ? "" : value.strip();
        if (term.length() < MIN_QUERY) {
            return;
        }
        browseSeq++;
        lastTerm = term;
        long seq = ++searchSeq;
        setBusy(true);
        stage = Stage.BUSY;
        updateMode();
        updatePlaceholder();
        refreshMeta();
        gateway.search(term).whenComplete((hits, error) -> Platform.runLater(() -> {
            if (seq != searchSeq) {
                return;
            }
            setBusy(false);
            if (error != null) {
                logFailure("search", term, error);
                allHits = List.of();
                results.clear();
                selectNone();
                stage = Stage.ERROR;
                updateMode();
                updatePlaceholder();
                refreshMeta();
                return;
            }
            allHits = hits == null ? List.of() : List.copyOf(hits);
            stage = Stage.RESULTS;
            applyFilters();
        }));
    }

    /** Recomputes the visible rows from the stored raw set; never touches the gateway. */
    private void applyFilters() {
        if (stage == Stage.BUSY || stage == Stage.BROWSE_BUSY
                || stage == Stage.BROWSE || stage == Stage.BROWSE_EMPTY
                || stage == Stage.ERROR) {
            return;
        }
        boolean curated = lastTerm.isEmpty();
        List<PortSearchHit> base = curated ? curatedHits : allHits;
        List<PortSearchHit> matching =
                PortSearchRanker.filterLibrary(base, hideLibraryCheck.isSelected());
        List<PortSearchHit> ranked = curated
                ? matching
                : PortSearchRanker.rank(matching, lastTerm, PortSearchParser.MAX_RESULTS);
        currentCategories = curated ? List.of() : PortSearchRanker.categories(ranked);
        rebuildCategoryItems();
        List<PortSearchHit> visible = inSelectedScope(ranked);
        results.setAll(visible);
        visibleHits = List.copyOf(visible);
        if (curated) {
            stage = Stage.CURATED;
        } else {
            stage = visible.isEmpty()
                    ? (selectedOption == null ? Stage.EMPTY : Stage.EMPTY_CATEGORY)
                    : Stage.RESULTS;
        }
        if (curated) {
            rebuildCuratedGrid();
        }
        pruneSelection();
        restoreSelection();
        updatePlaceholder();
        refreshMeta();
        updateMode();
        resultsTable.refresh();
    }

    private void onCategoryChanged(CategoryOption option) {
        if (rebuildingCategories) {
            return;
        }
        browseSeq++;
        setBusy(false);
        selectedOption = option == null || option.isAll() ? null : option;
        categoryFilter.setText(selectedOption == null
                ? i18n.t("search.allCategories") : selectedOption.label());
        if (lastTerm.isEmpty()) {
            if (selectedOption != null && selectedOption.isGroup()) {
                browse(selectedOption.group());
            } else {
                stage = Stage.CURATED;
                applyFilters();
            }
            return;
        }
        if (stage == Stage.ERROR) {
            stage = Stage.RESULTS;
        }
        applyFilters();
    }

    /**
     * One live browse per workflow group: cache first, otherwise a sequence-guarded gateway call.
     * Raw output is never cached, only the parsed bounded result.
     */
    private void browse(CuratedCatalog.Category group) {
        if (group == null) {
            return;
        }
        selectNone();
        long seq = ++browseSeq;
        CategoryBrowse cached = browseCache.get(group.id());
        if (cached != null) {
            applyBrowse(cached);
            return;
        }
        stage = Stage.BROWSE_BUSY;
        setBusy(true);
        results.clear();
        visibleHits = List.of();
        browseResult = CategoryBrowse.empty();
        updatePlaceholder();
        refreshMeta();
        updateMode();
        resultsTable.refresh();
        gateway.categoryBrowse(SearchCategories.portCategories(group))
                .whenComplete((result, error) -> Platform.runLater(() -> {
                    if (seq != browseSeq) {
                        return;
                    }
                    setBusy(false);
                    if (error != null) {
                        logFailure("browse", group.id(), error);
                        stage = Stage.ERROR;
                        results.clear();
                        visibleHits = List.of();
                        updatePlaceholder();
                        refreshMeta();
                        updateMode();
                        return;
                    }
                    CategoryBrowse value = result == null ? CategoryBrowse.empty() : result;
                    browseCache.put(group.id(), value);
                    applyBrowse(value);
                }));
    }

    /** Renders one parsed browse: capped rows, exact total and installed intersection. */
    private void applyBrowse(CategoryBrowse value) {
        browseResult = value;
        browseTotal = value.total();
        browseInstalled = installedCount(value);
        List<PortSearchHit> visible =
                PortSearchRanker.filterLibrary(value.hits(), hideLibraryCheck.isSelected());
        results.setAll(visible);
        visibleHits = List.copyOf(visible);
        stage = visible.isEmpty() ? Stage.BROWSE_EMPTY : Stage.BROWSE;
        pruneSelection();
        restoreSelection();
        updatePlaceholder();
        refreshMeta();
        updateMode();
        resultsTable.refresh();
    }

    private boolean isBrowseStage() {
        return stage == Stage.BROWSE || stage == Stage.BROWSE_BUSY
                || stage == Stage.BROWSE_EMPTY;
    }

    /** Applies the active workflow group or raw category to rows in their current order. */
    private List<PortSearchHit> inSelectedScope(List<PortSearchHit> rows) {
        if (selectedOption == null) {
            return rows;
        }
        if (selectedOption.isGroup()) {
            return rows.stream()
                    .filter(hit -> SearchCategories.matches(selectedOption.group(), hit))
                    .toList();
        }
        return rows.stream()
                .filter(hit -> PortSearchRanker.inCategory(hit, selectedOption.category()))
                .toList();
    }

    private int installedCount(CategoryBrowse value) {
        if (value == null || value.names().isEmpty() || installedNames.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (String name : value.names()) {
            if (installedNames.contains(name)) {
                count++;
            }
        }
        return count;
    }

    /** Re-filters the active mode when the library-subport switch toggles; never refetches. */
    private void onLibraryFilterChanged() {
        if (stage == Stage.BROWSE || stage == Stage.BROWSE_EMPTY) {
            applyBrowse(browseResult);
            return;
        }
        applyFilters();
    }

    /** Clears the table selection and inspector when the previewed port left the visible set. */
    private void pruneSelection() {
        if (selectedName.isBlank()) {
            return;
        }
        boolean visible = visibleHits.stream().anyMatch(hit -> selectedName.equals(hit.name()));
        if (!visible) {
            selectNone();
        }
    }

    /** Re-selects the row that held the preview across filters, category changes and locales. */
    private void restoreSelection() {
        if (selectedName.isBlank()) {
            return;
        }
        for (int index = 0; index < results.size(); index++) {
            if (selectedName.equals(results.get(index).name())) {
                restoringSelection = true;
                try {
                    resultsTable.getSelectionModel().select(index);
                    resultsTable.scrollTo(index);
                } finally {
                    restoringSelection = false;
                }
                return;
            }
        }
    }

    /** Rebuilds the category pop-up: All, four workflow groups and raw categories on a query. */
    private void rebuildCategoryItems() {
        List<CategoryOption> options = new ArrayList<>(12);
        options.add(new CategoryOption(i18n.t("search.allCategories"), null, null));
        for (CuratedCatalog.Category category : CuratedCatalog.Category.values()) {
            options.add(new CategoryOption(i18n.t(category.messageKey()), category, null));
        }
        if (!lastTerm.isEmpty()) {
            for (String category : currentCategories) {
                boolean known = options.stream()
                        .anyMatch(option -> category.equals(option.category()));
                if (!known) {
                    options.add(new CategoryOption(category, null, category));
                }
            }
        }
        int index = 0;
        if (selectedOption != null) {
            int found = indexOfOption(options, selectedOption);
            if (found >= 0) {
                index = found;
            } else if (selectedOption.category() != null) {
                // Keep an over-narrow selection so the category-empty state stays reachable.
                options.add(selectedOption);
                index = options.size() - 1;
            }
        }
        rebuildingCategories = true;
        ToggleGroup toggle = new ToggleGroup();
        List<MenuItem> items = new ArrayList<>(options.size());
        for (int i = 0; i < options.size(); i++) {
            CategoryOption option = options.get(i);
            RadioMenuItem item = new RadioMenuItem(option.label());
            item.setToggleGroup(toggle);
            item.setSelected(i == index);
            item.setOnAction(event -> onCategoryChanged(option));
            items.add(item);
        }
        categoryFilter.getItems().setAll(items);
        categoryFilter.setText(options.get(index).label());
        categoryFilter.setAccessibleText(i18n.t("search.categoryLabel")
                + ": " + options.get(index).label());
        selectedOption = options.get(index).isAll() ? null : options.get(index);
        rebuildingCategories = false;
    }

    private static int indexOfOption(List<CategoryOption> options, CategoryOption wanted) {
        for (int i = 0; i < options.size(); i++) {
            CategoryOption option = options.get(i);
            if (option.group() == wanted.group()
                    && java.util.Objects.equals(option.category(), wanted.category())) {
                return i;
            }
        }
        return -1;
    }

    private void rebuildCurated() {
        List<PortSearchHit> rows = new ArrayList<>(catalog.entries().size());
        for (CuratedCatalog.Entry entry : catalog.entries()) {
            rows.add(new PortSearchHit(entry.name(), "",
                    List.of(i18n.t(entry.category().messageKey())), entry.description()));
        }
        curatedHits = List.copyOf(rows);
    }

    /** Swaps the catalog, results and shared state surfaces; the preview wins in compact. */
    private void updateMode() {
        if (curatedScroll == null || resultsTable == null) {
            return;
        }
        boolean curated = stage == Stage.CURATED;
        boolean resultsBody = stage == Stage.BUSY || stage == Stage.BROWSE_BUSY
                || stage == Stage.RESULTS || stage == Stage.BROWSE;
        boolean state = stage == Stage.EMPTY || stage == Stage.EMPTY_CATEGORY
                || stage == Stage.BROWSE_EMPTY || stage == Stage.ERROR;
        // Wide catalog preview is master-detail: the grid stays visible and the pane takes the
        // right strip. Only the compact preview swaps the whole body for the pane.
        boolean catalogPreview = previewOpen && curated;
        boolean compactPreview = catalogPreview && !inlinePreview;
        curatedScroll.setVisible(curated && !compactPreview);
        curatedScroll.setManaged(curated && !compactPreview);
        resultsLayout.setVisible(resultsBody || catalogPreview);
        resultsLayout.setManaged(resultsBody || catalogPreview);
        statePanel.setVisible(state);
        statePanel.setManaged(state);
        if (state) {
            applyStatePanel();
        }
        resultsTable.setOpacity(stage == Stage.BUSY ? 0.5 : 1);
        updatePreviewLayout();
    }

    private void updatePreviewLayout() {
        if (detailPanel == null || resultsTable == null) {
            return;
        }
        updateCuratedStrip();
        detailPanel.setVisible(previewOpen);
        detailPanel.setManaged(previewOpen);
        detailPanel.getStyleClass().remove("preview-compact");
        if (previewPane != null) {
            previewPane.setCompact(!inlinePreview);
        }
        if (!previewOpen) {
            resultsTable.setVisible(true);
            resultsTable.setManaged(true);
            resultsLayout.setAlignment(Pos.CENTER_LEFT);
            return;
        }
        if (inlinePreview) {
            detailPanel.setMinWidth(PREVIEW_WIDTH);
            detailPanel.setPrefWidth(PREVIEW_WIDTH);
            detailPanel.setMaxWidth(PREVIEW_WIDTH);
            HBox.setHgrow(detailPanel, Priority.NEVER);
            resultsTable.setVisible(stage != Stage.CURATED);
            resultsTable.setManaged(stage != Stage.CURATED);
            resultsLayout.setAlignment(stage == Stage.CURATED
                    ? Pos.TOP_RIGHT : Pos.CENTER_LEFT);
        } else {
            detailPanel.getStyleClass().add("preview-compact");
            detailPanel.setMinWidth(0);
            detailPanel.setPrefWidth(Region.USE_COMPUTED_SIZE);
            detailPanel.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(detailPanel, Priority.ALWAYS);
            resultsTable.setVisible(false);
            resultsTable.setManaged(false);
            resultsLayout.setAlignment(Pos.CENTER_LEFT);
        }
        resultsLayout.requestLayout();
    }

    /** Reserves the preview strip on the right of the curated grid without hiding the cards. */
    private void updateCuratedStrip() {
        if (curatedScroll == null || bodyStack == null) {
            return;
        }
        curatedScroll.maxWidthProperty().unbind();
        StackPane.setAlignment(curatedScroll, Pos.CENTER_LEFT);
        boolean strip = previewOpen && stage == Stage.CURATED && inlinePreview;
        if (strip) {
            curatedScroll.maxWidthProperty().bind(
                    bodyStack.widthProperty().subtract(PREVIEW_WIDTH + PREVIEW_GAP));
        } else {
            curatedScroll.setMaxWidth(Double.MAX_VALUE);
        }
    }

    /** Shared empty/error surface: one icon, one title, one sentence, at most one action. */
    private void applyStatePanel() {
        switch (stage) {
            case EMPTY -> {
                setStateIcon(Feather.SEARCH);
                stateTitle.setText(i18n.t("search.noResultsTitle"));
                setStateBody(i18n.t("search.noResults"), false);
                stateAction.setText(i18n.t("search.includeLibrary"));
                setActionShown(true);
            }
            case EMPTY_CATEGORY, BROWSE_EMPTY -> {
                setStateIcon(Feather.SEARCH);
                stateTitle.setText(i18n.t("search.noCategoryTitle"));
                setStateBody(i18n.t("search.noCategory"), false);
                setActionShown(false);
            }
            case ERROR -> {
                setStateIcon(Feather.ALERT_TRIANGLE);
                stateTitle.setText(i18n.t("search.errorTitle"));
                setStateBody(i18n.t("search.errorBody",
                        MONO_SENTINEL + "port" + MONO_SENTINEL), true);
                stateAction.setText(i18n.t("search.tryAgain"));
                setActionShown(!lastTerm.isBlank()
                        || (selectedOption != null && selectedOption.isGroup()));
            }
            default -> {
                // No state surface for the catalog, results or busy stages.
            }
        }
    }

    private void setStateIcon(Ikon icon) {
        stateIcon.setGraphic(FontIcon.of(icon, 17));
    }

    /** Mixed run: the literal {@code port} stays mono inside the localized error sentence. */
    private void setStateBody(String message, boolean monoRun) {
        stateText.getChildren().clear();
        if (!monoRun) {
            Text run = new Text(message);
            run.getStyleClass().add("state-text-run");
            stateText.getChildren().add(run);
            return;
        }
        String[] parts = message.split(MONO_SENTINEL, -1);
        for (int index = 0; index < parts.length; index++) {
            if (parts[index].isEmpty()) {
                continue;
            }
            Text run = new Text(parts[index]);
            run.getStyleClass().add("state-text-run");
            if (index % 2 == 1) {
                run.getStyleClass().add("mono");
            }
            stateText.getChildren().add(run);
        }
    }

    private void setActionShown(boolean shown) {
        stateAction.setVisible(shown);
        stateAction.setManaged(shown);
    }

    private void onStateAction() {
        if (stage == Stage.ERROR) {
            if (!lastTerm.isBlank()) {
                runSearch(lastTerm);
            } else if (selectedOption != null && selectedOption.isGroup()) {
                browse(selectedOption.group());
            }
        } else if (stage == Stage.EMPTY) {
            hideLibraryCheck.setSelected(false);
        }
    }

    /** Rebuilds the grouped catalog from the already filtered rows; bounded by the catalog size. */
    private void rebuildCuratedGrid() {
        if (curatedGrid == null) {
            return;
        }
        Set<String> names = new LinkedHashSet<>();
        for (PortSearchHit hit : visibleHits) {
            if (names.size() >= CuratedCatalog.MAX_ENTRIES) {
                break;
            }
            names.add(hit.name());
        }
        List<CuratedSections.Section> sections =
                CuratedSections.of(catalog, names, hideLibraryCheck.isSelected());
        curatedGroups.clear();
        for (CuratedSections.Section section : sections) {
            curatedGroups.add(buildGroup(section));
        }
        curatedColumns = 0;
        reflowCuratedGroups();
        boolean empty = sections.isEmpty();
        boolean catalogPresent = !catalog.entries().isEmpty();
        catalogEmpty.setText(empty && catalogPresent ? i18n.t("search.noCategoryTitle") : "");
        catalogEmpty.setVisible(empty && catalogPresent);
        catalogEmpty.setManaged(catalogEmpty.isVisible());
    }

    private VBox buildGroup(CuratedSections.Section section) {
        VBox group = new VBox();
        group.getStyleClass().add("curated-group");
        group.setMaxWidth(Double.MAX_VALUE);

        HBox head = new HBox(8);
        head.getStyleClass().add("group-head");
        head.setAlignment(Pos.CENTER_LEFT);
        Label icon = new Label();
        icon.getStyleClass().add("group-icon");
        icon.setGraphic(FontIcon.of(iconFor(section), 12));
        Label title = new Label(i18n.t(section.titleKey()));
        title.getStyleClass().add("group-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label count = new Label(Integer.toString(section.count()));
        count.getStyleClass().add("group-count");
        head.getChildren().addAll(icon, title, spacer, count);

        VBox list = new VBox();
        list.getStyleClass().add("group-list");
        for (int i = 0; i < section.entries().size(); i++) {
            Button row = buildCatalogRow(section.entries().get(i));
            if (i == section.entries().size() - 1) {
                row.getStyleClass().add("last-row");
            }
            list.getChildren().add(row);
        }
        group.getChildren().addAll(head, list);
        return group;
    }

    private Button buildCatalogRow(CuratedCatalog.Entry entry) {
        Button row = new Button();
        row.setId("catalogRow-" + entry.name());
        row.getStyleClass().add("catalog-row");
        row.setMaxWidth(Double.MAX_VALUE);
        row.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        row.setMnemonicParsing(false);
        row.setAccessibleText(cardSpeech(entry));

        Label avatar = new Label(PortMonogram.monogram(entry.name()));
        avatar.getStyleClass().addAll("port-avatar",
                "tint-" + PortMonogram.tintIndex(entry.name()));
        Label name = new Label(entry.name());
        name.getStyleClass().add("catalog-name");
        Label description = new Label(entry.description());
        description.getStyleClass().add("catalog-desc");
        description.setTextOverrun(OverrunStyle.ELLIPSIS);
        description.setMaxWidth(Double.MAX_VALUE);
        HBox nameRow = new HBox(5, name);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        if (installedNames.contains(entry.name())) {
            Label badge = Badge.of(i18n.t("search.installed"), Badge.Tone.SUCCESS);
            badge.getStyleClass().add("catalog-badge");
            nameRow.getChildren().add(badge);
        }
        VBox main = new VBox(1, nameRow, description);
        main.getStyleClass().add("catalog-main");
        main.setMinWidth(0);
        HBox.setHgrow(main, Priority.ALWAYS);

        HBox box = new HBox(8, avatar, main);
        box.setAlignment(Pos.CENTER_LEFT);

        row.setGraphic(box);
        row.pseudoClassStateChanged(SELECTED, entry.name().equals(selectedName));
        row.setOnAction(event -> openPreview(entry.name()));
        row.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                openPreview(entry.name());
                event.consume();
            }
        });
        return row;
    }

    /** One spoken sentence per card: name, summary and the installed state (#131). */
    private String cardSpeech(CuratedCatalog.Entry entry) {
        String base = entry.name() + ". " + entry.description();
        return installedNames.contains(entry.name())
                ? base + ". " + i18n.t("search.installed")
                : base;
    }

    private static Ikon iconFor(CuratedSections.Section section) {
        if (section.library()) {
            return Feather.PACKAGE;
        }
        return switch (section.category()) {
            case DEVELOPER -> Feather.TERMINAL;
            case MEDIA -> Feather.GRID;
            case NETWORK -> Feather.GLOBE;
            case SYSTEM -> Feather.LAYERS;
        };
    }

    private void reflowCuratedGroups() {
        double width = curatedScroll == null || curatedScroll.getViewportBounds() == null
                ? 0 : curatedScroll.getViewportBounds().getWidth();
        layoutCuratedGroups(columnsForWidth(width));
    }

    /** Two columns on wide viewports, one below the threshold; pure so it is unit tested. */
    static int columnsForWidth(double viewportWidth) {
        return viewportWidth >= TWO_COLUMN_MIN_WIDTH ? 2 : 1;
    }

    /** Effective grid columns: never more columns than visible sections, so a lone card fills. */
    static int effectiveColumns(int availableColumns, int sections) {
        int available = Math.max(1, availableColumns);
        int visible = Math.max(1, sections);
        return Math.min(available, visible);
    }

    private void layoutCuratedGroups(int columns) {
        if (curatedGrid == null) {
            return;
        }
        int effective = effectiveColumns(columns, curatedGroups.size());
        if (effective == curatedColumns
                && curatedGrid.getChildren().size() == curatedGroups.size()
                && curatedGrid.getColumnConstraints().size() == effective) {
            return;
        }
        curatedColumns = effective;
        if (!pendingScrollName.isBlank()) {
            // Two pulses: the grid relayouts in the next one, the scroll position settles after.
            Platform.runLater(() -> Platform.runLater(this::scrollToSelectedCard));
        }
        curatedGrid.getChildren().setAll(curatedGroups);
        curatedGrid.getColumnConstraints().clear();
        double percent = 100.0 / effective;
        for (int column = 0; column < effective; column++) {
            ColumnConstraints constraints = new ColumnConstraints();
            constraints.setPercentWidth(percent);
            constraints.setFillWidth(true);
            constraints.setHgrow(Priority.ALWAYS);
            curatedGrid.getColumnConstraints().add(constraints);
        }
        int index = 0;
        for (Region group : curatedGroups) {
            GridPane.setColumnIndex(group, index % effective);
            GridPane.setRowIndex(group, index / effective);
            GridPane.setValignment(group, javafx.geometry.VPos.TOP);
            index++;
        }
    }

    private void updateInstalledNames() {
        Set<String> names = new HashSet<>();
        for (var row : state.ports()) {
            if (names.size() >= AppState.MAX_INSTALLED) {
                break;
            }
            names.add(row.name());
        }
        installedNames = Set.copyOf(names);
        if (resultsTable != null) {
            resultsTable.refresh();
        }
        if (isBrowseStage()) {
            browseInstalled = installedCount(browseResult);
            refreshMeta();
        }
        if (curatedGrid != null && stage == Stage.CURATED && !visibleHits.isEmpty()) {
            rebuildCuratedGrid();
        }
    }

    private void onSelected(PortSearchHit hit) {
        if (restoringSelection) {
            return;
        }
        if (hit == null || hit.name().isBlank()) {
            clearDetail();
            return;
        }
        selectedName = hit.name();
        loadPreview(selectedName);
    }

    /**
     * #89 keyboard contract for the results list: arrows/Home/End move the selection, Enter or
     * Space open the preview. Shift+F10 has no row menu here (#46 is Installed-only) and modifier
     * chords pass through to the shell shortcut layer (#86).
     */
    private void onResultsKeyPressed(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
            openFocusedResult();
            event.consume();
            return;
        }
        if (event.isShiftDown() || event.isControlDown() || event.isAltDown()
                || event.isMetaDown()) {
            return;
        }
        int target = ListKeyNavigation.target(
                resultsTable.getSelectionModel().getSelectedIndex(),
                resultsTable.getItems().size(), code);
        if (target < 0) {
            return;
        }
        resultsTable.getSelectionModel().select(target);
        resultsTable.scrollTo(target);
        event.consume();
    }

    /** Enter on the results list opens the selected preview, or the top match when none is selected. */
    private void openFocusedResult() {
        PortSearchHit hit = resultsTable.getSelectionModel().getSelectedItem();
        if (hit == null) {
            if (!results.isEmpty()) {
                resultsTable.getSelectionModel().select(0);
            }
            return;
        }
        loadPreview(hit.name());
    }

    /** Opens the shared install preview for a catalog row, keeping the hidden table in sync. */
    private void openPreview(String name) {
        if (name == null || name.isBlank() || state.operation().running().get()) {
            return;
        }
        if (resultsTable.getSelectionModel().getSelectedItem() != null) {
            resultsTable.getSelectionModel().clearSelection();
        }
        selectedName = name;
        updateCatalogSelection();
        revealSelectedCard(name);
        loadPreview(selectedName);
    }

    /**
     * The strip narrows the grid, so a card clicked low in the list can end up below the fold.
     * The scroll waits for {@link #layoutCuratedGroups} to reflow the grid, then centres the row;
     * a second pass fixes the position the skin restores while the content changes height.
     */
    private void revealSelectedCard(String name) {
        pendingScrollName = name == null ? "" : name;
        scrollPasses = 0;
    }

    private void scrollToSelectedCard() {
        Node content = curatedScroll == null ? null : curatedScroll.getContent();
        Bounds viewport = curatedScroll == null ? null : curatedScroll.getViewportBounds();
        Node row = curatedGrid == null || pendingScrollName.isBlank()
                ? null : curatedGrid.lookup("#catalogRow-" + pendingScrollName);
        boolean scrollable = previewOpen && inlinePreview && stage == Stage.CURATED
                && content != null && row != null && viewport != null
                && content.getLayoutBounds().getHeight() > viewport.getHeight()
                && row.getBoundsInLocal().getHeight() > 0;
        if (!scrollable) {
            pendingScrollName = "";
            return;
        }
        double contentHeight = content.getLayoutBounds().getHeight();
        double visible = viewport.getHeight();
        Bounds inContent = content.sceneToLocal(row.localToScene(row.getBoundsInLocal()));
        double target = (inContent.getMinY() + inContent.getMaxY()) / 2 - visible / 2;
        curatedScroll.setVvalue(Math.max(0, Math.min(1, target / (contentHeight - visible))));
        if (++scrollPasses >= SCROLL_PASSES) {
            pendingScrollName = "";
            return;
        }
        Platform.runLater(this::settleSelectedCard);
    }

    /** One pulse later the scroll skin has re-clamped the position; correct it if the row slipped. */
    private void settleSelectedCard() {
        Node content = curatedScroll == null ? null : curatedScroll.getContent();
        Bounds viewport = curatedScroll == null ? null : curatedScroll.getViewportBounds();
        Node row = curatedGrid == null || pendingScrollName.isBlank()
                ? null : curatedGrid.lookup("#catalogRow-" + pendingScrollName);
        if (content == null || row == null || viewport == null) {
            pendingScrollName = "";
            return;
        }
        Bounds inContent = content.sceneToLocal(row.localToScene(row.getBoundsInLocal()));
        double offset = curatedScroll.getVvalue()
                * Math.max(0, content.getLayoutBounds().getHeight() - viewport.getHeight());
        double top = inContent.getMinY() - offset;
        double bottom = inContent.getMaxY() - offset;
        if (top >= SCROLL_MARGIN && bottom <= viewport.getHeight() - SCROLL_MARGIN) {
            pendingScrollName = "";
            return;
        }
        scrollToSelectedCard();
    }

    /** Loads one preview from the bounded cache or the gateway; stale answers are dropped. */
    private void loadPreview(String name) {
        long seq = ++detailSeq;
        InstallPreview cached = previewCache.get(name);
        if (cached != null) {
            renderDetail(cached);
            return;
        }
        renderDetailLoading();
        gateway.preview(name).whenComplete((preview, error) -> Platform.runLater(() -> {
            if (seq != detailSeq) {
                return;
            }
            if (error != null) {
                logFailure("preview", name, error);
                renderDetailError();
                return;
            }
            InstallPreview resolved = preview == null ? InstallPreview.empty(name) : preview;
            previewCache.put(name, resolved);
            renderDetail(resolved);
        }));
    }

    /** Keeps the table selection out of the detail listener while it is being reset. */
    private void selectNone() {
        detailSeq++;
        resultsTable.getSelectionModel().clearSelection();
        selectedName = "";
        clearDetail();
    }

    private void clearDetail() {
        currentPreview = null;
        previewOpen = false;
        selectedName = "";
        pendingScrollName = "";
        updateCatalogSelection();
        if (previewPane != null) {
            previewPane.clear();
        }
        updateMode();
    }

    private void renderDetailLoading() {
        currentPreview = null;
        previewOpen = true;
        previewPane.showLoading(selectedName);
        updateMode();
    }

    /** Error copy lives in the pane; the raw process message goes to the JUL log only. */
    private void renderDetailError() {
        currentPreview = null;
        previewOpen = true;
        previewPane.showError(selectedName, "");
        updateMode();
    }

    private void renderDetail(InstallPreview preview) {
        currentPreview = preview;
        previewOpen = true;
        previewPane.show(preview, installedNames);
        updateMode();
    }

    private static void logFailure(String operation, String subject, Throwable error) {
        LOG.log(Level.WARNING, "Search {0} failed for \"{1}\": {2}",
                new Object[]{operation, subject, rootMessage(error)});
    }

    @Override
    public void openUrl(String url) {
        if (url != null && !url.isBlank()) {
            urlOpener.open(url);
        }
    }

    @Override
    public void install(String name, String version, List<String> added, List<String> removed,
                        List<String> selection) {
        if (name == null || name.isBlank() || state.operation().running().get()) {
            return;
        }
        InstallRequest request = InstallRequest.installPreview(name, version,
                VariantTokens.of(added, removed), selection, i18n.messages());
        PortOperationDialog.showInstall(state.modals(), i18n, request, portExecutable(), () -> {
            if (state.operation().running().get()) {
                return;
            }
            runPrivileged(MessageRef.of("operation.installNew", name),
                    List.of(request.argv()));
        });
    }

    /** Probed {@code port} executable as text; empty when the status is unavailable. */
    private String portExecutable() {
        MacPortsStatus status = state.macPortsStatus().get();
        return status instanceof MacPortsStatus.Available available
                && available.executable() != null
                ? available.executable().toString()
                : "";
    }

    @Override
    public void cancel() {
        selectNone();
    }

    /** Hides the pane, keeps the row selected so crossing the breakpoint can re-show it. */
    @Override
    public void dismissPreview() {
        previewOpen = false;
        pendingScrollName = "";
        if (stage == Stage.CURATED) {
            selectedName = "";
            updateCatalogSelection();
        }
        updateMode();
    }

    /** Mirrors {@code selectedName} onto the curated cards; never touches their visibility. */
    private void updateCatalogSelection() {
        if (curatedGrid == null) {
            return;
        }
        for (Node node : curatedGrid.lookupAll(".catalog-row")) {
            node.pseudoClassStateChanged(SELECTED,
                    node.getId() != null && ("catalogRow-" + selectedName).equals(node.getId()));
        }
    }

    @Override
    public void showInstalled(String portName) {
        if (portName == null || portName.isBlank()) {
            return;
        }
        actions.navigateInstalled();
        actions.selectInstalled(portName);
    }

    private void runPrivileged(MessageRef title, List<List<String>> commands) {
        if (state.operation().running().get()) {
            return;
        }
        OperationRun run = new OperationRun(OperationTitles.action(title), title,
                portExecutable(), commands, line -> { }, exitCode -> { }, null, null);
        if (!state.operations().open(run)) {
            return;
        }
        state.operation().start(run.action());

        LineRing tail = new LineRing();
        gateway.startPrivileged(commands, line -> {
            tail.add(line);
            state.operations().append(line);
        }).whenComplete((process, startError) -> {
            if (startError != null) {
                OperationExit exit = OperationExit.of(null, "", true);
                Platform.runLater(() -> finishOperation(title, exit, rootMessage(startError)));
                return;
            }
            process.completion().whenComplete((result, error) -> Platform.runLater(() -> {
                String output = String.join("\n", tail.last(40));
                Integer rawCode = error != null || result == null ? null : result.exitCode();
                OperationExit exit = OperationExit.of(rawCode, output, error != null);
                String detail = error != null
                        ? rootMessage(error)
                        : exit.failed()
                                ? FailureTail.from(tail.last(FailureTail.LOOKBACK))
                                : "";
                finishOperation(title, exit, detail);
            }));
        });
    }

    /** Publishes the result to the shared operation state and refreshes Installed on success. */
    private void finishOperation(MessageRef title, OperationExit exit, String detail) {
        if (exit.outcome() == PrivilegeOutcome.SUCCEEDED) {
            state.operation().succeed();
        } else if (exit.outcome() == PrivilegeOutcome.CANCELED) {
            state.operation().cancel();
        } else {
            state.operation().fail(exit.code(), detail);
        }
        state.operations().complete(exit.outcome(), exit.code(),
                exit.outcome() == PrivilegeOutcome.FAILED ? detail : "");
        if (exit.outcome() != PrivilegeOutcome.SUCCEEDED) {
            return;
        }
        previewCache.clear();
        actions.refreshInstalled();
        updateInstalledNames();
        if (!selectedName.isBlank()) {
            loadPreview(selectedName);
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null
                ? error.getCause() : error;
        String message = cause == null ? "" : cause.getMessage();
        return message == null || message.isBlank()
                ? (cause == null ? "" : cause.getClass().getSimpleName())
                : message;
    }

    private void setBusy(boolean busy) {
        searchEditor.setBusy(busy);
    }

    /** Only the transient busy text; empty/error states use the shared state panel. */
    private void updatePlaceholder() {
        boolean busy = stage == Stage.BUSY || stage == Stage.BROWSE_BUSY;
        resultsPlaceholder.setText(busy ? i18n.t("search.searching") : "");
    }

    /** Recomputes the one meta lead plus the optional hidden/truncation detail. */
    private void refreshMeta() {
        int hidden = currentHidden();
        boolean truncated = currentTruncated();
        int matched = results.size();
        switch (stage) {
            case CURATED -> setMeta("", i18n.t("search.bundledNote"));
            case BUSY -> setMeta(i18n.t("search.searchingFor", lastTerm), "");
            case BROWSE_BUSY -> setMeta(groupLabel(), "");
            case BROWSE -> setMeta(groupLabel(), browseDetail(hidden, truncated));
            case BROWSE_EMPTY -> setMeta(groupLabel(),
                    browseTotal > 0 ? browseDetail(hidden, false) : "");
            case EMPTY, EMPTY_CATEGORY -> setMeta(
                    resultsFor(matched), hidden > 0 ? detail(hidden, false) : "");
            case RESULTS -> setMeta(resultsFor(matched), detail(hidden, truncated));
            case ERROR -> setMeta("", "");
            default -> setMeta("", "");
        }
    }

    /** One match reads as a singular count, every other number as the plural pattern (#141). */
    private String resultsFor(int matched) {
        return i18n.t(matched == 1 ? "search.resultsFor.one" : "search.resultsFor",
                matched, lastTerm);
    }

    private String detail(int hidden, boolean truncated) {
        return SearchMetaText.detail(i18n.messages(), hidden,
                PortSearchParser.MAX_RESULTS, truncated);
    }

    /** Browse keeps its installed/total count, then the hidden and truncation segments. */
    private String browseDetail(int hidden, boolean truncated) {
        String counts = i18n.t("search.browseCounts", browseInstalled, browseTotal);
        String extras = detail(hidden, truncated);
        return extras.isEmpty() ? counts : counts + " · " + extras;
    }

    /** Hidden library-subport count for the active query plus category scope. */
    private int currentHidden() {
        if (!hideLibraryCheck.isSelected()) {
            return 0;
        }
        if (isBrowseStage()) {
            return PortSearchRanker.hiddenLibraryCount(browseResult.hits());
        }
        List<PortSearchHit> base = lastTerm.isEmpty() ? curatedHits : allHits;
        return PortSearchRanker.hiddenLibraryCount(inSelectedScope(base));
    }

    private boolean currentTruncated() {
        if (isBrowseStage()) {
            return browseResult.total() > browseResult.hits().size();
        }
        return !lastTerm.isEmpty() && results.size() >= PortSearchParser.MAX_RESULTS;
    }

    private String groupLabel() {
        return selectedOption == null ? "" : selectedOption.label();
    }

    /** Fills the two-part meta line; an empty part is hidden so no stray spacing remains. */
    private void setMeta(String lead, String detail) {
        metaLead.setText(lead == null ? "" : lead);
        metaLead.setVisible(!metaLead.getText().isEmpty());
        metaLead.setManaged(metaLead.isVisible());
        metaDetail.setText(detail == null ? "" : detail);
        metaDetail.setVisible(!metaDetail.getText().isEmpty());
        metaDetail.setManaged(metaDetail.isVisible());
    }

    /** Re-applies every owned string after a locale switch; never re-runs a query. */
    private void retranslate() {
        searchEditor.setClearText(i18n.t("search.clear"));
        searchEditor.setPromptText(i18n.t("search.prompt"));
        hideLibraryCheck.setText(i18n.t("search.hideLibrary"));
        nameColumn.setText(i18n.t("search.nameColumn"));
        categoryColumn.setText(i18n.t("search.categoryLabel"));
        catalogTitle.setText(i18n.t("search.popularTitle"));
        catalogNote.setText(i18n.t("search.popularNote"));
        if (lastTerm.isEmpty()) {
            rebuildCurated();
        }
        if (isBrowseStage()) {
            rebuildCategoryItems();
            refreshMeta();
            updateMode();
            resultsTable.refresh();
        } else if (stage == Stage.BUSY) {
            rebuildCategoryItems();
            refreshMeta();
            updateMode();
        } else if (stage == Stage.ERROR) {
            rebuildCategoryItems();
            refreshMeta();
            updateMode();
        } else {
            applyFilters();
        }
        updatePlaceholder();
        if (previewPane != null) {
            previewPane.retranslate();
        }
    }

    /**
     * Tray or Dock minimised: drop the result set, both bounded caches and the catalog cards, and
     * cancel anything still in flight. The query text and its filters stay, so the same search
     * comes back instead of an empty screen.
     */
    @Override
    public void windowHidden() {
        windowSuspended = true;
        debounce.stop();
        searchSeq++;
        browseSeq++;
        setBusy(false);
        allHits = List.of();
        visibleHits = List.of();
        curatedHits = List.of();
        results.clear();
        previewCache.clear();
        browseCache.clear();
        selectNone();
        if (curatedGrid != null) {
            curatedGroups.clear();
            curatedGrid.getChildren().clear();
        }
        stage = Stage.CURATED;
    }

    /** Rebuilds the visible state lazily: the same query, or the bundled catalog. */
    @Override
    public void windowShown() {
        if (!windowSuspended) {
            return;
        }
        windowSuspended = false;
        if (selectedOption != null && selectedOption.isGroup()) {
            browse(selectedOption.group());
            return;
        }
        if (lastTerm.length() >= MIN_QUERY) {
            runSearch(lastTerm);
            return;
        }
        rebuildCurated();
        applyFilters();
    }

    /** Focuses the query and selects its text, so typing replaces the previous query. */
    private void focusQuery() {
        searchEditor.focusAndSelect();
    }

    @Override
    public void close() {
        debounce.stop();
        i18n.locale().removeListener(localeListener);
        state.ports().removeListener(installedListener);
        curatedScroll.viewportBoundsProperty().removeListener(viewportListener);
        if (boundScene != null) {
            boundScene.widthProperty().removeListener(sceneWidthListener);
            boundScene = null;
        }
        previewCache.clear();
        browseCache.clear();
        browseSeq++;
    }
}
