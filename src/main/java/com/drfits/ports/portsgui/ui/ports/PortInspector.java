package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.BuildCost;
import com.drfits.ports.portsgui.core.BuildCostAnalyzer;
import com.drfits.ports.portsgui.core.HomebrewConflicts;
import com.drfits.ports.portsgui.core.HomebrewNote;
import com.drfits.ports.portsgui.core.InstallDateResolver;
import com.drfits.ports.portsgui.core.InstallDateText;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortInfo;
import com.drfits.ports.portsgui.core.PortVariant;
import com.drfits.ports.portsgui.core.PortVariantsParser;
import com.drfits.ports.portsgui.core.SelectGroup;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.Icons;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Detail pane for the selected installed port. The skeleton is built once; the sections are
 * rebuilt on every selection so no node or list grows without a bound.
 */
public final class PortInspector extends VBox {

    /** Callbacks into the controller; the inspector never touches the gateway directly. */
    public interface Actions {

        void openUrl(String url);

        void applyVariants(String portName, List<String> added, List<String> removed);

        void activateVersion(String portName, String version);

        /**
         * Applies the pending sticky-bar change in one privileged run. {@code versionOrNull} is
         * non-null only when the selected build differs from the active one. {@code selection} is
         * the full checked set, so the confirmation can show the resulting install line.
         */
        default void applyChanges(String portName, String versionOrNull, List<String> added,
                                  List<String> removed, List<String> selection) {
        }

        void uninstallVersion(String portName, String version);

        void upgrade(String portName);

        /** Installs the resolved newer build with the full checked variant selection. */
        default void install(String portName, String version, List<String> added,
                             List<String> removed, List<String> selection) {
        }

        void selectGroup(String group, String choice);

        /** Opens another installed port in the table and the inspector; no-op by default. */
        default void openPort(String portName) {
        }
    }

    private static final int MAX_ROWS = 100;
    /** Read-only reference page for the selected port; no CLI call, no browser component. */
    private static final String DOCS_BASE = "https://ports.macports.org/port/";
    private static final String DASH = "\u2014";

    /** Pending inspector change shown by the sticky action bar. */
    public enum Change {
        NONE,
        VERSION,
        VARIANTS,
        BOTH;

        public boolean versionChanged() {
            return this == VERSION || this == BOTH;
        }

        public boolean variantChanged() {
            return this == VARIANTS || this == BOTH;
        }
    }

    private final Actions actions;
    private final ObservableBooleanValue busy;
    private final ObservableBooleanValue migrationLocked;
    private final I18n i18n;

    private final Label versionLabel = plain(new Label());
    private final Label statusBadge = plain(new Label());
    private final Label installedOnCaption = plain(new Label());
    private final Label installedOnValue = plain(new Label());
    private final Tooltip installedOnTooltip = new Tooltip();
    private final HBox installedOnRow = new HBox(8, installedOnCaption, installedOnValue);
    private final VBox overviewBox = new VBox(4);
    private final VBox overviewList = new VBox(4);
    private final Label overviewTitle = plain(new Label());
    private final Label maintainersCaption = plain(new Label());
    private final Label maintainersValue = plain(new Label());
    private final Label licenseCaption = plain(new Label());
    private final Label licenseValue = plain(new Label());
    private final Label buildCaption = plain(new Label());
    private final Label buildValue = plain(new Label());
    private final Hyperlink homepageLink = plain(new Hyperlink());
    private final Label descriptionLabel = plain(new Label());
    /** Stable summary container; its content is rebuilt in place on every selection. */
    private final VBox summaryBox = new VBox(6);
    private final FlowPane linkRow = new FlowPane();
    private final Hyperlink docsLink = plain(new Hyperlink());
    private final Tooltip homepageTooltip = new Tooltip();
    private final Tooltip docsTooltip = new Tooltip();
    private final HBox homebrewNoteRow = new HBox(8);
    private final Label homebrewNoteTitle = plain(new Label());
    private final Label homebrewNoteDetail = plain(new Label());
    private final VBox body = new VBox(10);

    private final VBox buildBanner = new VBox(2);
    private final Label buildBadge = plain(new Label());
    private final Label buildExplanation = plain(new Label());
    private final VBox installedVersionsBox = new VBox(6);
    private final Button installButton = plain(new Button());
    /** Single tooltip instance: reinstalling one per selection leaks listeners on the button. */
    private final Tooltip installTooltip = new Tooltip();
    private final VBox selectBox = new VBox(6);
    private final VBox variantsBox = new VBox(6);
    /** Live checked count; one label instance, its text is refreshed instead of rebuilt. */
    private final Label variantsCount = plain(new Label());
    /** Persisted build and the radio selection; the delta drives the sticky apply bar. */
    private String activeBuildVersion = "";
    private String selectedBuildVersion = "";
    private final ReadOnlyObjectWrapper<Change> change = new ReadOnlyObjectWrapper<>(Change.NONE);
    /** Stable container and panes: recreating them would discard the user's collapse state. */
    private final VBox dependenciesBox = new VBox(8);
    private final HBox dependenciesHead = new HBox(6);
    private final Label dependenciesTitle = plain(new Label());
    private final Label dependenciesCount = plain(new Label());
    private final FlowPane dependenciesChips = new FlowPane();
    private final HBox dependentsHead = new HBox(6);
    private final Label dependentsTitle = plain(new Label());
    private final Label dependentsCount = plain(new Label());
    private final VBox dependentsContent = new VBox(4);

    private PortRow row;
    private PortDetails details = PortDetails.empty();
    private Set<String> installedNames = Set.of();
    private Set<String> baseline = Set.of();
    private Set<String> defaultVariants = Set.of();
    private List<SelectGroup> selectGroups = List.of();
    private ToggleGroup versionsToggle;
    private Mode mode = Mode.EMPTY;
    private String errorMessage = "";
    /** Latest version downloaded for the selected row, or null when it is not pre-fetched. */
    private String downloadedVersion;
    /** Archive mtimes keyed by build version, resolved by the controller off the FX thread. */
    private Map<String, Instant> buildDates = Map.of();
    /** Archive origin per build version, resolved alongside the dates off the FX thread. */
    private Map<String, InstallDateResolver.Origin> buildOrigins = Map.of();
    /** Session-wide Homebrew report, bounded and already off the FX thread when it arrives. */
    private HomebrewConflicts homebrew = HomebrewConflicts.empty();
    /** Derived read-only page for the current row; empty when no row is selected. */
    private String docsHref = "";
    private final Map<String, CheckBox> variantChecks = new LinkedHashMap<>();

    private enum Mode {
        EMPTY,
        LOADING,
        ERROR,
        CONTENT
    }

    public PortInspector(Actions actions, ObservableBooleanValue busy,
                         ObservableBooleanValue migrationLocked, I18n i18n) {
        this.actions = actions;
        this.busy = Objects.requireNonNull(busy, "busy");
        this.migrationLocked = Objects.requireNonNull(migrationLocked, "migrationLocked");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        setId("portInspector");
        getStyleClass().add("inspector-body");
        setSpacing(10);
        configureSummary();
        getChildren().addAll(summaryBox, body);
        configureOverviewSection();
        configureBuildBanner();
        configureInstalledVersionsSection();
        configureSelectSection();
        configureVariantsSection();
        configureDependenciesSection();
        showEmpty();
    }

    /** No port selected: the shell header owns the title, the body shows the empty state. */
    public void showEmpty() {
        this.row = null;
        mode = Mode.EMPTY;
        clearInfo();
        body.getChildren().setAll(emptyState());
    }

    private Region emptyState() {
        Label title = plain(new Label(i18n.t("inspector.selectPort")));
        title.setId("inspectorEmptyTitle");
        title.getStyleClass().add("empty-inspector-title");
        Label text = plain(new Label(i18n.t("inspector.selectPortText")));
        text.setId("inspectorEmptyText");
        text.setWrapText(true);
        text.setMaxWidth(Double.MAX_VALUE);
        text.getStyleClass().add("empty-inspector-text");

        StackPane orb = new StackPane(Icons.of(Feather.BOX));
        orb.getStyleClass().add("empty-inspector-orb");

        VBox empty = new VBox(6, orb, title, text);
        empty.setId("inspectorEmpty");
        empty.setAlignment(Pos.CENTER);
        empty.getStyleClass().add("empty-inspector");
        return empty;
    }

    public void showLoading(PortRow row) {
        this.row = row;
        mode = Mode.LOADING;
        updateHeader(row);
        clearInfo();
        body.getChildren().setAll(muted(i18n.t("inspector.loading")));
    }

    public void showError(PortRow row, String message) {
        this.row = row;
        errorMessage = message == null ? "" : message;
        mode = Mode.ERROR;
        updateHeader(row);
        clearInfo();
        Label error = plain(new Label(errorMessage.isBlank()
                ? i18n.t("inspector.error")
                : errorMessage));
        error.setId("inspectorError");
        error.setWrapText(true);
        error.setMaxWidth(Double.MAX_VALUE);
        error.getStyleClass().add("inspector-error");
        body.getChildren().setAll(error);
    }

    public void show(PortRow row, PortDetails details, Set<String> installedNames,
                     List<SelectGroup> selectGroups, String downloadedVersionOrNull) {
        show(row, details, installedNames, selectGroups, downloadedVersionOrNull, Map.of(),
                Map.of());
    }

    /** Same as the five-argument form, with archive mtimes per installed build version. */
    public void show(PortRow row, PortDetails details, Set<String> installedNames,
                     List<SelectGroup> selectGroups, String downloadedVersionOrNull,
                     Map<String, Instant> buildDates) {
        show(row, details, installedNames, selectGroups, downloadedVersionOrNull, buildDates,
                Map.of());
    }

    /** Full form, with archive mtimes and archive origins per installed build version. */
    public void show(PortRow row, PortDetails details, Set<String> installedNames,
                     List<SelectGroup> selectGroups, String downloadedVersionOrNull,
                     Map<String, Instant> buildDates,
                     Map<String, InstallDateResolver.Origin> buildOrigins) {
        Objects.requireNonNull(row, "row");
        this.row = row;
        mode = Mode.CONTENT;
        errorMessage = "";
        this.selectGroups = selectGroups == null ? List.of() : List.copyOf(selectGroups);
        this.buildDates = buildDates == null ? Map.of() : Map.copyOf(buildDates);
        this.buildOrigins = buildOrigins == null ? Map.of() : Map.copyOf(buildOrigins);
        updateHeader(row);
        this.details = details == null ? PortDetails.empty() : details;
        this.installedNames = installedNames == null ? Set.of() : Set.copyOf(installedNames);
        this.downloadedVersion = blank(downloadedVersionOrNull) ? null : downloadedVersionOrNull;
        applyInfo();
        List<PortEntry> versions = this.details.installedVersions();
        buildOverview(this.details.info(), activeVersion(versions));
        buildInstalledVersions(row.name(), versions, this.downloadedVersion);
        List<SelectGroup> matchingGroups = SelectGroup.matching(this.selectGroups, row.name());
        buildSelectGroups(row.name(), matchingGroups);
        buildVariants(row, this.details);
        buildDependencies(this.details);
        recomputeCost();
        updateChange();
        List<Node> sections = new ArrayList<>(6);
        sections.add(summaryBox);
        sections.add(overviewBox);
        sections.add(buildBanner);
        sections.add(installedVersionsBox);
        if (!matchingGroups.isEmpty()) {
            sections.add(selectBox);
        }
        sections.add(variantsBox);
        sections.add(dependenciesBox);
        body.getChildren().setAll(sections);
    }

    /** Rebuilds every app-owned string from cached data; no gateway call, no new selection. */
    public void retranslate() {
        installButton.setText(i18n.t("inspector.install"));
        if (row == null) {
            showEmpty();
            return;
        }
        switch (mode) {
            case LOADING -> showLoading(row);
            case ERROR -> showError(row, errorMessage);
            case CONTENT -> show(row, details, installedNames, selectGroups, downloadedVersion,
                    buildDates, buildOrigins);
            case EMPTY -> showEmpty();
        }
    }

    private void configureSummary() {
        summaryBox.setId("inspectorSummary");
        summaryBox.getStyleClass().add("inspector-summary");

        versionLabel.setId("inspectorVersion");
        versionLabel.getStyleClass().addAll("mono", "inspector-version");
        versionLabel.setMinWidth(0);
        versionLabel.setMaxWidth(Double.MAX_VALUE);
        versionLabel.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);

        statusBadge.setId("inspectorStatusBadge");
        statusBadge.getStyleClass().add("inspector-state");
        HBox statusRow = new HBox(10, statusBadge);
        statusRow.setAlignment(Pos.CENTER_LEFT);
        statusRow.setMinWidth(0);
        statusRow.getStyleClass().add("inspector-status-row");

        descriptionLabel.setId("inspectorDescription");
        descriptionLabel.setWrapText(true);
        descriptionLabel.setMinWidth(0);
        descriptionLabel.setMaxWidth(Double.MAX_VALUE);
        descriptionLabel.getStyleClass().add("port-description");

        homepageLink.setId("inspectorHomepage");
        homepageLink.getStyleClass().add("inspector-link");
        homepageLink.setMinWidth(0);
        homepageLink.setMaxWidth(Double.MAX_VALUE);
        homepageLink.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        homepageLink.setGraphic(Icons.of(Feather.EXTERNAL_LINK));
        homepageLink.setOnAction(event -> openLink(homepageLink.getText()));
        homepageTooltip.textProperty().addListener(
                (obs, old, value) -> homepageLink.setAccessibleText(value));
        homepageLink.setTooltip(homepageTooltip);

        docsLink.setId("inspectorDocs");
        docsLink.getStyleClass().add("inspector-link");
        docsLink.setGraphic(Icons.of(Feather.BOOK_OPEN));
        docsLink.setMinWidth(Region.USE_PREF_SIZE);
        docsLink.setOnAction(event -> openLink(docsHref));
        docsLink.setTooltip(docsTooltip);

        linkRow.setId("inspectorLinkRow");
        linkRow.getStyleClass().add("inspector-links");
        linkRow.setHgap(14);
        linkRow.setVgap(6);
        linkRow.prefWrapLengthProperty().bind(widthProperty().subtract(40));
        linkRow.setMaxWidth(Double.MAX_VALUE);
        linkRow.getChildren().setAll(homepageLink, docsLink);

        Label hbIcon = new Label();
        hbIcon.setGraphic(Icons.of(Feather.BOX));
        hbIcon.getStyleClass().add("homebrew-note-icon");
        homebrewNoteTitle.setId("inspectorHomebrewNoteTitle");
        homebrewNoteTitle.getStyleClass().add("homebrew-note-title");
        homebrewNoteDetail.setId("inspectorHomebrewNoteDetail");
        homebrewNoteDetail.getStyleClass().add("homebrew-note-detail");
        homebrewNoteDetail.setWrapText(true);
        homebrewNoteDetail.setMinWidth(0);
        homebrewNoteDetail.setMaxWidth(Double.MAX_VALUE);
        VBox noteText = new VBox(2, homebrewNoteTitle, homebrewNoteDetail);
        HBox.setHgrow(noteText, Priority.ALWAYS);
        homebrewNoteRow.setId("inspectorHomebrewNote");
        homebrewNoteRow.getStyleClass().add("homebrew-note");
        homebrewNoteRow.setAlignment(Pos.TOP_LEFT);
        homebrewNoteRow.getChildren().setAll(hbIcon, noteText);

        summaryBox.getChildren().setAll(versionLabel, statusRow, descriptionLabel, linkRow,
                homebrewNoteRow);
    }

    /** Re-renders the flat summary from cached row/details data; never calls the gateway. */
    private void renderSummary() {
        if (row == null) {
            summaryBox.setVisible(false);
            summaryBox.setManaged(false);
            return;
        }
        summaryBox.setVisible(true);
        summaryBox.setManaged(true);
        versionLabel.setText(row.port().version());
        statusBadge.setText(i18n.t(row.active() ? "ports.status.active" : "ports.status.inactive"));
        statusBadge.getStyleClass().removeAll("state-active", "state-outdated");
        statusBadge.getStyleClass().add(row.active() ? "state-active" : "state-inactive");

        Optional<HomebrewNote> note = HomebrewNote.forPort(row.name(), homebrew);
        homebrewNoteRow.setVisible(note.isPresent());
        homebrewNoteRow.setManaged(note.isPresent());
        if (note.isPresent()) {
            HomebrewNote value = note.get();
            homebrewNoteTitle.setText(i18n.t("inspector.hero.homebrewTitle"));
            homebrewNoteDetail.setText(i18n.t(value.homebrewPrecedes()
                    ? "inspector.hero.homebrewPrecedes"
                    : "inspector.hero.macPortsPrecedes", value.winningPath()));
        }

        boolean content = mode == Mode.CONTENT;
        PortInfo info = details.info();
        String description = content
                ? (info.displayDescription().isBlank()
                        ? i18n.t("inspector.noDescription")
                        : info.displayDescription())
                : "";
        descriptionLabel.setText(description);

        String homepage = content ? info.homepage() : "";
        boolean hasHomepage = isWebUrl(homepage);
        homepageLink.setText(hasHomepage ? homepage.strip() : "");
        homepageLink.setVisible(hasHomepage);
        homepageLink.setManaged(hasHomepage);
        homepageTooltip.setText(hasHomepage
                ? i18n.t("inspector.hero.homepageTooltip", homepage.strip())
                : "");
        homepageLink.setAccessibleText(homepageTooltip.getText());

        docsHref = content ? docsUrl(row.name()) : "";
        boolean hasDocs = !docsHref.isBlank();
        docsLink.setText(i18n.t("inspector.hero.docs"));
        docsLink.setVisible(hasDocs);
        docsLink.setManaged(hasDocs);
        docsTooltip.setText(hasDocs ? i18n.t("inspector.hero.docsTooltip", docsHref) : "");
        docsLink.setAccessibleText(docsTooltip.getText());

        linkRow.setVisible(hasHomepage || hasDocs);
        linkRow.setManaged(hasHomepage || hasDocs);
    }

    /** Read-only reference page on ports.macports.org; no gateway call, no embedded browser. */
    static String docsUrl(String portName) {
        if (portName == null || portName.isBlank()) {
            return "";
        }
        return DOCS_BASE + portName.strip() + "/";
    }

    private void openLink(String url) {
        if (isWebUrl(url)) {
            actions.openUrl(url.strip());
        }
    }

    /** Session Homebrew report; the hero adds the badge and note without another gateway call. */
    public void setHomebrewConflicts(HomebrewConflicts conflicts) {
        HomebrewConflicts next = conflicts == null ? HomebrewConflicts.empty() : conflicts;
        if (this.homebrew == next) {
            return;
        }
        this.homebrew = next;
        renderSummary();
    }

    private void configureOverviewSection() {
        overviewBox.setId("inspectorOverview");
        overviewBox.getStyleClass().add("inspector-overview");
        installedOnCaption.setId("inspectorInstalledOnLabel");
        installedOnCaption.getStyleClass().addAll("muted", "meta-caption");
        installedOnValue.setId("inspectorInstalledOn");
        installedOnValue.getStyleClass().addAll("mono", "installed-date", "meta-value");
        installedOnValue.setTooltip(installedOnTooltip);
        installedOnRow.setAlignment(Pos.CENTER_LEFT);
        installedOnRow.getStyleClass().add("meta-row");
        maintainersValue.setId("inspectorMaintainers");
        maintainersValue.getStyleClass().add("meta-value");
        maintainersValue.setWrapText(true);
        maintainersValue.setMaxWidth(Double.MAX_VALUE);
        licenseValue.setId("inspectorLicense");
        licenseValue.getStyleClass().add("meta-value");
        buildValue.setId("inspectorBuild");
        buildValue.getStyleClass().addAll("mono", "meta-value");
        overviewTitle.setId("inspectorOverviewTitle");
        overviewTitle.getStyleClass().add("inspector-section-title");
        overviewList.getStyleClass().add("meta-list");
        overviewList.getChildren().setAll(installedOnRow,
                metaRow(maintainersCaption, maintainersValue),
                metaRow(licenseCaption, licenseValue),
                metaRow(buildCaption, buildValue));
        overviewBox.getChildren().setAll(overviewTitle, overviewList);
    }

    /** Overview metadata for the selected installed port; values come from cached details only. */
    private void buildOverview(PortInfo info, String activeVersion) {
        overviewTitle.setText(i18n.t("inspector.overview"));
        maintainersCaption.setText(i18n.t("inspector.maintainers"));
        licenseCaption.setText(i18n.t("inspector.license"));
        buildCaption.setText(i18n.t("inspector.build"));
        maintainersValue.setText(info.maintainers().isEmpty()
                ? DASH
                : String.join(", ", info.maintainers()));
        licenseValue.setText(info.license().isBlank() ? DASH : info.license());
        buildValue.setText(buildLabel(activeVersion));
    }

    private HBox metaRow(Label caption, Label value) {
        caption.getStyleClass().add("meta-caption");
        value.setWrapText(true);
        value.setMinWidth(0);
        value.setMaxWidth(Double.MAX_VALUE);
        HBox row = new HBox(8, caption, value);
        row.setAlignment(Pos.BASELINE_LEFT);
        row.getStyleClass().add("meta-row");
        HBox.setHgrow(value, Priority.ALWAYS);
        return row;
    }

    /** Localized build origin from archive metadata; unknown when the resolver had no data. */
    private String buildLabel(String activeVersion) {
        InstallDateResolver.Origin origin = activeVersion.isEmpty()
                ? null
                : buildOrigins.get(activeVersion);
        if (origin == InstallDateResolver.Origin.ARCHIVE) {
            return i18n.t("inspector.binaryArchive");
        }
        if (origin == InstallDateResolver.Origin.SOURCE) {
            return i18n.t("inspector.sourceBuild");
        }
        return i18n.t("inspector.buildUnknown");
    }

    private void configureBuildBanner() {
        buildBanner.setId("inspectorBuildBanner");
        buildBadge.setId("inspectorBuildBadge");
        buildBadge.getStyleClass().add("build-badge");
        buildBadge.setWrapText(true);
        buildBadge.setMaxWidth(Double.MAX_VALUE);
        buildExplanation.setId("inspectorBuildExplanation");
        buildExplanation.setWrapText(true);
        buildExplanation.setMaxWidth(Double.MAX_VALUE);
        buildBanner.getChildren().addAll(buildBadge, buildExplanation);
    }

    private void configureInstalledVersionsSection() {
        installedVersionsBox.setId("inspectorInstalledVersions");
        installedVersionsBox.disableProperty().bind(lockedWhileBusy());
        installButton.setId("inspectorInstallButton");
        installButton.getStyleClass().add("accent");
        installButton.disableProperty().bind(lockedWhileBusy());
        Tooltip.install(installButton, installTooltip);
        installButton.setOnAction(event -> {
            if (row == null || busy.get()) {
                return;
            }
            actions.install(row.name(), downloadedVersion == null ? "" : downloadedVersion,
                    addedVariants(), removedVariants(), checkedVariantNames());
        });
    }

    private void configureSelectSection() {
        selectBox.setId("inspectorSelect");
        selectBox.disableProperty().bind(busy);
    }

    private void configureVariantsSection() {
        variantsBox.setId("inspectorVariants");
    }

    /** True while a command runs or the macOS migration guard blocks mutating actions. */
    private BooleanBinding lockedWhileBusy() {
        return Bindings.createBooleanBinding(
                () -> busy.get() || migrationLocked.get(), busy, migrationLocked);
    }

    private void configureDependenciesSection() {
        dependenciesBox.setId("inspectorDependencies");
        dependenciesTitle.setId("inspectorDependenciesTitle");
        dependenciesTitle.getStyleClass().add("inspector-section-title");
        dependenciesCount.setId("inspectorDependenciesCount");
        dependenciesCount.getStyleClass().add("section-count");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        dependenciesHead.setId("inspectorDependenciesHead");
        dependenciesHead.setAlignment(Pos.CENTER_LEFT);
        dependenciesHead.getStyleClass().add("section-head");
        dependenciesHead.getChildren().setAll(dependenciesTitle, spacer, dependenciesCount);
        dependenciesChips.setId("inspectorDependenciesContent");
        dependenciesChips.getStyleClass().add("dep-chips");
        dependenciesChips.setHgap(0);
        dependenciesChips.setVgap(2);
        dependenciesChips.prefWrapLengthProperty().bind(widthProperty().subtract(40));
        dependenciesChips.setMaxWidth(Double.MAX_VALUE);
        dependentsHead.setId("inspectorDependentsHead");
        dependentsHead.setAlignment(Pos.CENTER_LEFT);
        dependentsHead.getStyleClass().add("section-head");
        dependentsTitle.setId("inspectorDependentsTitle");
        dependentsTitle.getStyleClass().add("inspector-section-title");
        dependentsCount.setId("inspectorDependentsCount");
        dependentsCount.getStyleClass().add("section-count");
        Region dependentsSpacer = new Region();
        HBox.setHgrow(dependentsSpacer, Priority.ALWAYS);
        dependentsHead.getChildren().setAll(dependentsTitle, dependentsSpacer, dependentsCount);
        dependentsContent.setId("inspectorDependentsContent");
        dependentsContent.getStyleClass().add("dependents-list");
        dependenciesBox.getChildren().setAll(dependenciesHead, dependenciesChips, dependentsHead,
                dependentsContent);
    }

    private void updateHeader(PortRow selected) {
        this.row = selected;
        if (selected == null) {
            renderSummary();
            return;
        }
        installedOnCaption.setText(i18n.t("inspector.installedOn"));
        applyInstalledOn(selected.installedAt());
        renderSummary();
    }

    /** Localized medium date for {@code Installed on}; the full timestamp lives in the tooltip. */
    private void applyInstalledOn(Instant installedAt) {
        installedOnValue.setText(
                InstallDateText.date(installedAt, i18n.messages(), i18n.localeValue()));
        String full = InstallDateText.tooltip(installedAt, i18n.localeValue());
        installedOnTooltip.setText(full == null ? "" : full);
        installedOnValue.setTooltip(full == null ? null : installedOnTooltip);
    }

    private void clearInfo() {
        this.details = PortDetails.empty();
        this.installedNames = Set.of();
        this.baseline = Set.of();
        this.defaultVariants = Set.of();
        this.downloadedVersion = null;
        this.buildDates = Map.of();
        this.buildOrigins = Map.of();
        variantChecks.clear();
        installedVersionsBox.getChildren().clear();
        selectBox.getChildren().clear();
        dependenciesChips.getChildren().clear();
        dependenciesCount.setText("");
        dependentsContent.getChildren().clear();
        dependentsCount.setText("");
        versionsToggle = null;
        activeBuildVersion = "";
        selectedBuildVersion = "";
        change.set(Change.NONE);
        renderSummary();
    }

    private void applyInfo() {
        renderSummary();
    }

    /**
     * Builds the radio rows and only then attaches the group listener: a listener attached before
     * the {@code setSelected} calls would fire on every rebuild and run {@code port activate}.
     */
    private void buildInstalledVersions(String portName, List<PortEntry> versions,
                                        String downloaded) {
        installedVersionsBox.getChildren().clear();
        versionsToggle = null;
        activeBuildVersion = "";
        selectedBuildVersion = "";
        installedVersionsBox.getChildren().add(versionsHead(versions.size()));
        if (downloaded != null) {
            installedVersionsBox.getChildren().add(downloadedVersionRow(portName, downloaded));
        }
        if (versions.isEmpty()) {
            Label note = muted(i18n.t("inspector.noBuilds"));
            note.setId("inspectorNoBuilds");
            note.getStyleClass().add("section-note");
            installedVersionsBox.getChildren().add(note);
            return;
        }
        ToggleGroup toggle = new ToggleGroup();
        versionsToggle = toggle;
        int shown = 0;
        for (PortEntry entry : versions) {
            if (shown >= PortDetails.MAX_INSTALLED_VERSIONS) {
                break;
            }
            installedVersionsBox.getChildren().add(versionRow(portName, entry, toggle));
            shown++;
        }
        if (versions.size() > shown) {
            installedVersionsBox.getChildren()
                    .add(muted(i18n.t("inspector.more", versions.size() - shown)));
        }
        String active = activeVersion(versions);
        activeBuildVersion = active;
        selectedBuildVersion = active;
        toggle.selectedToggleProperty().addListener((obs, old, selected) -> {
            if (selected == null || !selected.isSelected() || busy.get()) {
                return;
            }
            if (!(selected.getUserData() instanceof String version) || version.isBlank()) {
                return;
            }
            // Staging only: the sticky Apply runs the single privileged mutation.
            selectedBuildVersion = version;
            updateChange();
        });
    }

    /** Section header with the localized build count, matching the prototype's right-aligned count. */
    private HBox versionsHead(int builds) {
        Label count = plain(new Label(i18n.t(builds == 1
                ? "inspector.buildsCount.one"
                : "inspector.buildsCount.other", builds)));
        count.setId("inspectorBuildsCount");
        count.getStyleClass().add("section-count");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox head = new HBox(6, sectionTitle(i18n.t("inspector.installedVersions")), spacer, count);
        head.setAlignment(Pos.CENTER_LEFT);
        head.setMaxWidth(Double.MAX_VALUE);
        head.getStyleClass().add("section-head");
        return head;
    }

    /**
     * Downloaded-but-not-installed version. It has no radio: activating it would be a no-op, so
     * the row offers the real {@code port upgrade} path instead.
     */
    private Region downloadedVersionRow(String portName, String version) {
        Label value = plain(new Label(version));
        value.setId("inspectorDownloadedVersion");
        value.setAccessibleText(i18n.t("inspector.downloadedVersion", version));
        // Shrinkable and wrapping: a long latest version must not push Install out of the pane.
        value.setWrapText(true);
        value.setMinWidth(0);
        value.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(value, Priority.ALWAYS);

        Label badge = plain(new Label(i18n.t("inspector.downloaded")));
        badge.setId("inspectorDownloadedBadge");
        badge.getStyleClass().add("inspector-state");
        badge.setMinWidth(Region.USE_PREF_SIZE);

        installButton.setText(i18n.t("inspector.install"));
        installTooltip.setText(i18n.t("inspector.installTooltip", portName, version));
        installButton.setAccessibleText(i18n.t("inspector.installTooltip", portName, version));
        installButton.setMinWidth(Region.USE_PREF_SIZE);

        HBox line = new HBox(6, value, badge, installButton);
        line.setId("downloadedVersionRow");
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().add("downloaded-version");
        return line;
    }

    private Region versionRow(String portName, PortEntry entry, ToggleGroup toggle) {
        RadioButton radio = plain(new RadioButton());
        radio.setId("versionRadio-" + slug(entry.version()));
        radio.getStyleClass().add("version-radio");
        radio.setToggleGroup(toggle);
        radio.setUserData(entry.version());
        radio.setSelected(entry.active());
        radio.setAccessibleText(i18n.t(entry.active()
                ? "inspector.activeBuild"
                : "inspector.activateBuild", entry.version()));

        Label version = plain(new Label(entry.version()));
        version.setId("versionLabel-" + slug(entry.version()));
        version.getStyleClass().addAll("mono", "version-build");
        version.setMinWidth(0);
        version.setMaxWidth(Double.MAX_VALUE);
        version.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);

        Label state = plain(new Label(i18n.t(entry.active()
                ? "ports.status.active"
                : "ports.status.inactive")));
        state.setId("versionBadge-" + slug(entry.version()));
        state.getStyleClass().add("build-state");
        if (entry.active()) {
            state.getStyleClass().add("build-state-active");
        }
        state.setMinWidth(Region.USE_PREF_SIZE);

        HBox line = new HBox(7, radio, version, state, buildDateLabel(entry));
        line.setId("versionRow-" + slug(entry.version()));
        line.setAlignment(Pos.CENTER_LEFT);
        line.getStyleClass().add("build-row");
        HBox.setHgrow(version, Priority.ALWAYS);
        if (!entry.active()) {
            Button uninstall = new Button();
            uninstall.setId("versionUninstall-" + slug(entry.version()));
            uninstall.setGraphic(Icons.of(Feather.TRASH_2));
            uninstall.getStyleClass().add("trash-button");
            Icons.accessible(uninstall, i18n.t("inspector.uninstallPort", portName,
                    entry.version()));
            uninstall.setOnAction(event -> actions.uninstallVersion(portName, entry.version()));
            line.getChildren().add(uninstall);
        }
        return line;
    }

    /** Per-build installation date; unknown renders the localized value with no tooltip. */
    private Label buildDateLabel(PortEntry entry) {
        Instant installedAt = buildDates.get(entry.version());
        Label date = plain(new Label(
                InstallDateText.date(installedAt, i18n.messages(), i18n.localeValue())));
        date.setId("versionDate-" + slug(entry.version()));
        date.getStyleClass().addAll("muted", "build-date");
        date.setMinWidth(Region.USE_PREF_SIZE);
        String full = InstallDateText.tooltip(installedAt, i18n.localeValue());
        if (full != null) {
            date.setTooltip(new Tooltip(full));
        }
        return date;
    }

    /**
     * One row per matching group. Items and the current value are set before the listener is
     * attached, so building never fires {@code port select --set}.
     */
    private void buildSelectGroups(String portName, List<SelectGroup> groups) {
        selectBox.getChildren().clear();
        for (SelectGroup group : groups) {
            Label label = plain(new Label(i18n.t("inspector.selectLabel", group.name())));
            label.setWrapText(true);
            label.setMaxWidth(Double.MAX_VALUE);

            ComboBox<String> choice = new ComboBox<>();
            choice.setId("selectChoice-" + slug(group.name()));
            choice.setAccessibleText(i18n.t("inspector.selectAccessible", group.name()));
            choice.setMaxWidth(Double.MAX_VALUE);
            choice.getItems().setAll(group.options());
            choice.setValue(group.selected());
            choice.valueProperty().addListener((obs, old, value) -> {
                if (value == null || value.isBlank() || busy.get()) {
                    return;
                }
                if (value.equals(group.selected())) {
                    return;
                }
                actions.selectGroup(group.name(), value);
            });

            VBox row = new VBox(4, label, choice);
            row.setId("selectRow-" + slug(group.name()));
            selectBox.getChildren().add(row);
        }
    }

    private static String activeVersion(List<PortEntry> versions) {
        for (PortEntry entry : versions) {
            if (entry.active()) {
                return entry.version();
            }
        }
        return "";
    }

    private void buildVariants(PortRow selected, PortDetails loaded) {
        variantChecks.clear();
        variantsBox.getChildren().clear();
        variantsCount.setId("inspectorVariantsCount");
        variantsCount.getStyleClass().setAll("section-count");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox head = new HBox(6, sectionTitle(i18n.t("inspector.variants")), spacer,
                variantsCount);
        head.setId("inspectorVariantsHead");
        head.setAlignment(Pos.CENTER_LEFT);
        head.setMaxWidth(Double.MAX_VALUE);
        head.getStyleClass().add("section-head");
        variantsBox.getChildren().add(head);

        Set<String> available = new LinkedHashSet<>();
        for (PortVariant variant : loaded.variants()) {
            available.add(variant.name());
        }
        Set<String> installed = PortVariantsParser
                .parseInstalledVariants(selected.port().variants());
        defaultVariants = defaultsOf(loaded.variants());
        Set<String> source = installed.isEmpty() ? defaultVariants : installed;
        baseline = intersect(source, available);

        if (loaded.variants().isEmpty()) {
            variantsBox.getChildren().add(muted(i18n.t("inspector.noConfigurableVariants")));
        } else {
            int shown = 0;
            for (PortVariant variant : loaded.variants()) {
                if (shown >= MAX_ROWS) {
                    break;
                }
                variantsBox.getChildren().add(variantItem(selected.name(), variant));
                shown++;
            }
            if (loaded.variants().size() > shown) {
                variantsBox.getChildren()
                        .add(muted(i18n.t("inspector.more", loaded.variants().size() - shown)));
            }
        }
        refreshVariantCount();
    }

    private Region variantItem(String portName, PortVariant variant) {
        CheckBox check = plain(new CheckBox());
        check.setId("variant-" + variant.name());
        check.setAccessibleText("+" + variant.name());
        check.setSelected(baseline.contains(variant.name()));
        check.selectedProperty().addListener((obs, old, value) -> {
            refreshVariantCount();
            recomputeCost();
            updateChange();
        });
        variantChecks.put(variant.name(), check);

        Label name = plain(new Label("+" + variant.name()));
        name.getStyleClass().add("variant-name");
        name.setMinWidth(0);
        name.setWrapText(true);
        name.setTooltip(new Tooltip("+" + variant.name()));
        HBox line = new HBox(6, check, name);
        line.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(name, Priority.ALWAYS);
        if (!variant.defaultVariant()) {
            Label sourceBadge = plain(new Label(i18n.t("inspector.sourceBuild")));
            sourceBadge.getStyleClass().addAll("source-badge", "source-build");
            sourceBadge.setMinWidth(Region.USE_PREF_SIZE);
            line.getChildren().add(sourceBadge);
        }

        VBox item = new VBox(2, line);
        i18n.hints().hint(portName, variant.name()).ifPresent(hint -> {
            Label hintLabel = plain(new Label(hint));
            hintLabel.setWrapText(true);
            hintLabel.setMaxWidth(Double.MAX_VALUE);
            hintLabel.getStyleClass().add("variant-hint");
            item.getChildren().add(hintLabel);
        });
        if (!variant.description().isBlank()) {
            Label description = plain(new Label(variant.description()));
            description.setWrapText(true);
            description.setMaxWidth(Double.MAX_VALUE);
            description.getStyleClass().add("variant-description");
            item.getChildren().add(description);
        }
        return item;
    }

    private void buildDependencies(PortDetails loaded) {
        List<String> all = loaded.dependencies().all();
        dependenciesTitle.setText(i18n.t("inspector.dependencies"));
        dependenciesCount.setText(Integer.toString(all.size()));
        dependenciesChips.getChildren().clear();
        if (all.isEmpty()) {
            Label note = muted(i18n.t("inspector.noDependencies"));
            note.setId("inspectorNoDependencies");
            note.getStyleClass().add("section-note");
            dependenciesChips.getChildren().add(note);
        } else {
            int shown = Math.min(all.size(), MAX_ROWS);
            for (int i = 0; i < shown; i++) {
                if (i > 0) {
                    dependenciesChips.getChildren().add(dependencySeparator());
                }
                dependenciesChips.getChildren().add(dependencyLink(all.get(i)));
            }
            if (all.size() > shown) {
                dependenciesChips.getChildren().add(dependencySeparator());
                Label more = muted(i18n.t("inspector.more", all.size() - shown));
                more.setId("inspectorDependenciesMore");
                more.getStyleClass().add("section-note");
                dependenciesChips.getChildren().add(more);
            }
        }

        List<String> dependents = loaded.dependents();
        dependentsTitle.setText(i18n.t("inspector.requiredBy"));
        dependentsCount.setText(Integer.toString(dependents.size()));
        dependentsContent.getChildren().clear();
        if (dependents.isEmpty()) {
            dependentsContent.getChildren()
                    .add(muted(i18n.t("inspector.noDependents")));
        } else {
            int shown = 0;
            for (String dependent : dependents) {
                if (shown >= MAX_ROWS) {
                    break;
                }
                dependentsContent.getChildren().add(dependentLine(dependent));
                shown++;
            }
            if (dependents.size() > shown) {
                Label more = muted(i18n.t("inspector.more", dependents.size() - shown));
                more.getStyleClass().add("section-note");
                dependentsContent.getChildren().add(more);
            }
        }
    }

    /** Flat link appearance comes from the installed-name index; no CLI call per dependency. */
    private Labeled dependencyLink(String name) {
        DependencyChipState.State state = DependencyChipState.of(name, installedNames);
        Labeled link;
        if (state == DependencyChipState.State.INSTALLED) {
            Hyperlink value = plain(new Hyperlink(name));
            value.setAccessibleText(i18n.t("inspector.openPort", name));
            value.setOnAction(event -> actions.openPort(name));
            value.getStyleClass().add("inspector-dependency-link");
            link = value;
        } else {
            Label value = plain(new Label(name));
            value.setAccessibleText(name + " – " + i18n.t("inspector.notInstalled"));
            value.setTooltip(new Tooltip(i18n.t("inspector.notInstalled")));
            value.getStyleClass().add("inspector-dependency-missing");
            link = value;
        }
        link.getStyleClass().add("dep-link");
        link.setMinWidth(0);
        link.setMaxWidth(Double.MAX_VALUE);
        if (link instanceof Label label) {
            label.setWrapText(true);
        }
        return link;
    }

    private static Label dependencySeparator() {
        Label separator = plain(new Label("\u00B7"));
        separator.getStyleClass().add("depsep");
        separator.setMinWidth(Region.USE_PREF_SIZE);
        return separator;
    }

    private Region dependentLine(String name) {
        HBox row = new HBox(6);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getChildren().add(dependentName(name));
        return row;
    }

    /** Installed names become navigable links; everything else stays plain text. */
    private Labeled dependentName(String name) {
        if (installedNames.contains(name)) {
            Hyperlink link = plain(new Hyperlink(name));
            link.getStyleClass().addAll("dep-link", "inspector-dependency-link");
            link.setMaxWidth(Double.MAX_VALUE);
            link.setWrapText(true);
            link.setAccessibleText(i18n.t("inspector.openPort", name));
            link.setOnAction(event -> actions.openPort(name));
            return link;
        }
        Label label = plain(new Label(name));
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        label.getStyleClass().add("inspector-dependent-name");
        return label;
    }

    private void recomputeCost() {
        if (row == null) {
            return;
        }
        Set<String> checked = checkedNames();
        BuildCost cost = BuildCostAnalyzer.analyze(
                details.dependencies(), installedNames, checked, defaultVariants);
        buildBadge.setText(cost.badgeLabel(i18n.messages()));
        buildExplanation.setText(cost.explanation(i18n.messages()));
        buildBanner.getStyleClass().setAll("build-banner",
                cost.heavy() ? "build-banner-heavy" : "build-banner-fast");
    }

    public ReadOnlyObjectProperty<Change> changeProperty() {
        return change.getReadOnlyProperty();
    }

    /** Restores radios and checkboxes to the persisted CLI state; never runs a command. */
    public void cancelPendingChanges() {
        if (row == null) {
            return;
        }
        if (versionsToggle != null && !activeBuildVersion.isEmpty()) {
            boolean restored = false;
            for (Toggle toggle : versionsToggle.getToggles()) {
                if (toggle.getUserData() instanceof String version
                        && version.equals(activeBuildVersion)) {
                    toggle.setSelected(true);
                    restored = true;
                    break;
                }
            }
            if (!restored) {
                // The active build can fall outside the rendered cap; no radio may stay staged.
                versionsToggle.selectToggle(null);
            }
        }
        selectedBuildVersion = activeBuildVersion;
        variantChecks.forEach((name, check) -> check.setSelected(baseline.contains(name)));
        recomputeCost();
        updateChange();
    }

    /** Sends the pending version and variant delta to the controller as one privileged change. */
    public void applyPendingChanges() {
        if (row == null || busy.get() || migrationLocked.get()) {
            return;
        }
        Change pending = change.get();
        if (pending == Change.NONE) {
            return;
        }
        actions.applyChanges(row.name(),
                pending.versionChanged() ? selectedBuildVersion : null,
                addedVariants(), removedVariants(), checkedVariantNames());
    }

    private void updateChange() {
        if (row == null || mode != Mode.CONTENT) {
            change.set(Change.NONE);
            return;
        }
        boolean versionDirty = !activeBuildVersion.isEmpty()
                && !selectedBuildVersion.isEmpty()
                && !selectedBuildVersion.equals(activeBuildVersion);
        boolean variantDirty = !checkedNames().equals(baseline);
        Change next = versionDirty
                ? (variantDirty ? Change.BOTH : Change.VERSION)
                : (variantDirty ? Change.VARIANTS : Change.NONE);
        change.set(next);
    }

    private List<String> addedVariants() {
        Set<String> checked = checkedNames();
        return List.copyOf(checked.stream().filter(name -> !baseline.contains(name)).toList());
    }

    private List<String> removedVariants() {
        Set<String> checked = checkedNames();
        return List.copyOf(baseline.stream().filter(name -> !checked.contains(name)).toList());
    }

    private Set<String> checkedNames() {
        Set<String> checked = new LinkedHashSet<>();
        variantChecks.forEach((name, check) -> {
            if (check.isSelected()) {
                checked.add(name);
            }
        });
        return checked;
    }

    /** Full checked set in display order, for the read-only confirmation summary. */
    private List<String> checkedVariantNames() {
        return List.copyOf(checkedNames());
    }

    /** Counts rendered checkboxes only, so a capped list never claims hidden rows are active. */
    private void refreshVariantCount() {
        variantsCount.setText(i18n.t("inspector.variantsCount",
                checkedNames().size(), variantChecks.size()));
    }

    private static Set<String> defaultsOf(List<PortVariant> variants) {
        Set<String> defaults = new LinkedHashSet<>();
        for (PortVariant variant : variants) {
            if (variant.defaultVariant()) {
                defaults.add(variant.name());
            }
        }
        return Set.copyOf(defaults);
    }

    /** Keeps only variants MacPorts still reports; unknown names never reach the CLI. */
    private static Set<String> intersect(Set<String> names, Set<String> available) {
        Set<String> known = new LinkedHashSet<>();
        for (String name : names) {
            if (available.contains(name)) {
                known.add(name);
            }
        }
        return Set.copyOf(known);
    }


    /** CSS-selector-safe suffix: every non-alphanumeric character becomes a dash. */
    private static String slug(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            out.append(Character.isLetterOrDigit(c) ? c : '-');
        }
        return out.toString();
    }

    /**
     * Text from the CLI can contain {@code _} (versions such as {@code 3.15.1_0}, port and variant
     * names). Mnemonic parsing must stay off or the underscore is consumed and never rendered.
     */
    private static <T extends Labeled> T plain(T labeled) {
        labeled.setMnemonicParsing(false);
        return labeled;
    }

    private static Label sectionTitle(String text) {
        Label title = plain(new Label(text));
        title.getStyleClass().add("inspector-section-title");
        // A section title never ellipsizes; the count beside it shrinks or the spacer gives way.
        title.setMinWidth(Region.USE_PREF_SIZE);
        return title;
    }

    private static Label muted(String text) {
        Label label = plain(new Label(text));
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        label.getStyleClass().add("muted");
        return label;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static boolean isWebUrl(String url) {
        if (url == null) {
            return false;
        }
        String value = url.strip().toLowerCase(java.util.Locale.ROOT);
        return value.startsWith("http://") || value.startsWith("https://");
    }
}
