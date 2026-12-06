package com.drfits.ports.portsgui.ui.guard;

import com.drfits.ports.portsgui.backend.EnvironmentSnapshotPort;
import com.drfits.ports.portsgui.backend.PortIndexPort;
import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.backend.RunningProcess;
import com.drfits.ports.portsgui.config.GuardRun;
import com.drfits.ports.portsgui.config.SettingsService;
import com.drfits.ports.portsgui.core.DiagnosticSummary;
import com.drfits.ports.portsgui.core.DiagnosticSummaryParser;
import com.drfits.ports.portsgui.core.EnvironmentProbe;
import com.drfits.ports.portsgui.core.EnvironmentRows;
import com.drfits.ports.portsgui.core.GuardAge;
import com.drfits.ports.portsgui.core.GuardWarnings;
import com.drfits.ports.portsgui.core.HealthPanel;
import com.drfits.ports.portsgui.core.HomebrewConflicts;
import com.drfits.ports.portsgui.core.InstallEnvironment;
import com.drfits.ports.portsgui.core.LineRing;
import com.drfits.ports.portsgui.core.MacPortsCommands;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.MessageRef;
import com.drfits.ports.portsgui.core.MigrationCard;
import com.drfits.ports.portsgui.core.PrivilegeOutcome;
import com.drfits.ports.portsgui.ui.AppActions;
import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.Icons;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import com.drfits.ports.portsgui.ui.guard.HomebrewConflictModel.Row;
import com.drfits.ports.portsgui.ui.operation.OperationCommandText;
import com.drfits.ports.portsgui.ui.operation.OperationRun;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Guard screen (#126): one failing-check summary over four flat sections, a bounded three-column
 * Homebrew conflict table and a diagnose output that stays collapsed until asked for. Probes are
 * read-only and async; the migration flag stays in memory. Nothing here runs {@code port sync},
 * {@code port selfupdate} or {@code sudo}, and all node access stays on the FX thread.
 */
public final class GuardController implements AutoCloseable {

    private static final Logger log = Logger.getLogger(GuardController.class.getName());
    private static final List<String> STATE_TONES =
            List.of("guard-state-ok", "guard-state-warn", "guard-state-neutral");
    private static final int DIAGNOSTIC_OUTPUT_CAPACITY = HealthPanel.MAX_DISPLAY_LINES;
    private static final int DIAGNOSTIC_DETAIL_MAX = 240;
    private static final double FACT_BREAKPOINT = 900;
    private static final double BINARY_COLUMN_WIDTH = 132;
    /** #121 repair card: 480 card − 2×24 padding, and the fact value wrap width. */
    private static final double REPAIR_CONTENT_WIDTH = 432;
    private static final double REPAIR_FACT_VALUE_WIDTH = 326;

    private final AppState state;
    private final SettingsService settings;
    private final I18n i18n;
    private final PortsGateway gateway;
    private final PortIndexPort indexPort;
    private final AppActions actions;
    private final EnvironmentSnapshotPort environmentSnapshots;
    private final InstallEnvironment environment = InstallEnvironment.capture();
    private final InvalidationListener localeListener = observable -> applyLocale();
    private final InvalidationListener migrationListener = observable -> {
        recomputeWarnings();
        renderSummary();
        renderCompatibility();
    };
    private final InvalidationListener statusListener = observable -> renderCompatibility();
    private final InvalidationListener updateListener = observable -> refresh();
    private final Tooltip guardRefreshTooltip = new Tooltip();

    private GuardWarnings warnings = new GuardWarnings(false, 0, false, 0);
    private HomebrewConflictModel homebrewModel = HomebrewConflictModel.of(null);
    private ShellPathTraceModel traceModel = ShellPathTraceModel.none();
    private EnvironmentProbe.Snapshot environmentSnapshot;
    private Instant lastCheckedAt;
    private Instant lastIndexStamp;
    private Instant lastAttemptAt;
    private boolean firstProbeDone;
    private boolean environmentFailed;
    private boolean homebrewFailed;
    private boolean homebrewLoaded;
    private boolean traceExpanded;
    private boolean refreshing;
    private boolean refreshQueued;
    private boolean outputExpanded;
    private int factColumns;
    private final Deque<String> diagnosticOutput = new ArrayDeque<>(DIAGNOSTIC_OUTPUT_CAPACITY);
    private final AtomicBoolean outputFlushQueued = new AtomicBoolean();
    private final LineRing repairTail = new LineRing();
    private volatile RunningProcess diagnosticProcess;
    private volatile RunningProcess repairProcess;
    private HealthPanel healthPanel;
    private Label outputChevron;
    private boolean diagnosticRunning;
    private boolean repairRunning;
    private boolean repairConfirmOpen;
    private boolean closed;

    @FXML
    private ScrollPane guardScreen;
    @FXML
    private VBox guardPage;
    @FXML
    private HBox guardToolbar;
    @FXML
    private Button guardRefreshButton;
    @FXML
    private HBox guardSummary;
    @FXML
    private Label guardSummaryIcon;
    @FXML
    private Label guardSummaryText;
    @FXML
    private Label guardSummaryChecked;
    @FXML
    private VBox environmentSection;
    @FXML
    private Label environmentTitle;
    @FXML
    private Label environmentPending;
    @FXML
    private GridPane environmentFacts;
    @FXML
    private Label environmentMacOsLabel;
    @FXML
    private Label environmentMacOsValue;
    @FXML
    private Label environmentMacPortsLabel;
    @FXML
    private Label environmentMacPortsValue;
    @FXML
    private Label environmentXcodeLabel;
    @FXML
    private Label environmentXcodeValue;
    @FXML
    private Label environmentPortIndexLabel;
    @FXML
    private Label environmentPortIndexValue;
    @FXML
    private Label environmentTclLabel;
    @FXML
    private Label environmentTclValue;
    @FXML
    private Label environmentShellLabel;
    @FXML
    private Label environmentShellValue;
    @FXML
    private VBox compatibilitySection;
    @FXML
    private Label compatibilityTitle;
    @FXML
    private Label compatibilityState;
    @FXML
    private Label compatibilityExplanation;
    @FXML
    private GridPane compatibilityFacts;
    @FXML
    private Label compatibilityHostOsLabel;
    @FXML
    private Label compatibilityHostOsValue;
    @FXML
    private Label compatibilitySdkTargetLabel;
    @FXML
    private Label compatibilitySdkTargetValue;
    @FXML
    private Label compatibilityBasePrefixLabel;
    @FXML
    private Label compatibilityBasePrefixValue;
    @FXML
    private Label compatibilityNote;
    @FXML
    private VBox homebrewSection;
    @FXML
    private Label homebrewTitle;
    @FXML
    private Label homebrewState;
    @FXML
    private Label homebrewLoading;
    @FXML
    private VBox homebrewConflicts;
    @FXML
    private TableView<Row> homebrewTable;
    @FXML
    private TableColumn<Row, Row> homebrewBinaryColumn;
    @FXML
    private TableColumn<Row, Row> homebrewWinningColumn;
    @FXML
    private TableColumn<Row, Row> homebrewShadowedColumn;
    @FXML
    private VBox homebrewTrace;
    @FXML
    private Button homebrewTraceToggle;
    @FXML
    private VBox homebrewTraceBody;
    @FXML
    private VBox homebrewTraceLines;
    @FXML
    private Label homebrewTraceChecked;
    @FXML
    private Label homebrewTracePathOrder;
    @FXML
    private Label homebrewTraceExplain;
    @FXML
    private Label homebrewTraceSnippet;
    @FXML
    private Label homebrewTraceNote;
    @FXML
    private Label homebrewNote;
    @FXML
    private HBox homebrewCalm;
    @FXML
    private Label homebrewCalmIcon;
    @FXML
    private Label homebrewCalmTitle;
    @FXML
    private Label homebrewCalmBody;
    @FXML
    private VBox healthSection;
    @FXML
    private Label healthTitle;
    @FXML
    private Label healthState;
    @FXML
    private HBox healthActions;
    @FXML
    private Button healthDiagnoseButton;
    @FXML
    private Button healthRepairButton;
    @FXML
    private Button healthCopyButton;
    @FXML
    private Label healthSafety;
    @FXML
    private HBox healthRunning;
    @FXML
    private ProgressIndicator healthSpinner;
    @FXML
    private Label healthRunningLabel;
    @FXML
    private Label healthFailedLead;
    @FXML
    private Label healthFailedNote;
    @FXML
    private TextFlow healthAffected;
    @FXML
    private Label healthResultLine;
    @FXML
    private VBox healthOutput;
    @FXML
    private Button healthOutputToggle;
    @FXML
    private Label healthOutputTitle;
    @FXML
    private Label healthOutputLines;
    @FXML
    private VBox healthOutputBody;
    @FXML
    private TextArea healthOutputText;

    public GuardController(AppState state, SettingsService settings, I18n i18n, PortsGateway gateway,
                           PortIndexPort indexPort, AppActions actions,
                           EnvironmentSnapshotPort environmentSnapshots) {
        this.state = state;
        this.settings = settings;
        this.i18n = i18n;
        this.gateway = gateway;
        this.indexPort = indexPort;
        this.actions = actions;
        this.environmentSnapshots = environmentSnapshots;
    }

    @FXML
    private void initialize() {
        FontIcon refresh = Icons.of(Feather.REFRESH_CW);
        refresh.setIconSize(15);
        guardRefreshButton.setGraphic(refresh);
        guardRefreshButton.setTooltip(guardRefreshTooltip);
        setIcon(healthDiagnoseButton, Feather.TERMINAL, 13);
        setIcon(healthRepairButton, Feather.SHIELD, 13);
        setIcon(healthCopyButton, Feather.COPY, 13);
        buildOutputHeader();
        setupHomebrewTable();
        healthOutputText.setEditable(false);
        healthOutputText.setWrapText(false);
        guardScreen.viewportBoundsProperty().addListener((observable, oldBounds, bounds) -> {
            if (bounds != null && bounds.getWidth() > 0) {
                applyFactColumns(bounds.getWidth() - 32);
            }
        });
        i18n.locale().addListener(localeListener);
        state.migrationRequired().addListener(migrationListener);
        state.macPortsStatus().addListener(statusListener);
        state.refreshedAt().addListener(updateListener);
        actions.bindGuardRefresh(this::refresh);
        actions.bindGuardChecks(this::onRunDiagnose, this::onRepair, this::onCopyDiagnostics);
        applyLocale();
        refresh();
    }

    private static void setIcon(Button button, Feather icon, int size) {
        FontIcon graphic = Icons.of(icon);
        graphic.setIconSize(size);
        button.setGraphic(graphic);
    }

    /** One header for the output disclosure; the line count sits at the trailing edge. */
    private void buildOutputHeader() {
        outputChevron = new Label();
        FontIcon chevron = Icons.of(Feather.CHEVRON_RIGHT);
        chevron.setIconSize(10);
        outputChevron.setGraphic(chevron);
        healthOutputTitle = new Label();
        healthOutputTitle.setId("healthOutputTitle");
        healthOutputTitle.getStyleClass().add("guard-output-title");
        healthOutputLines = new Label();
        healthOutputLines.setId("healthOutputLines");
        healthOutputLines.getStyleClass().add("guard-output-lines");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(outputChevron, healthOutputTitle, spacer, healthOutputLines);
        header.setSpacing(7);
        header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        header.prefWidthProperty().bind(healthOutputToggle.widthProperty().subtract(20));
        healthOutputToggle.setGraphic(header);
    }

    /**
     * Re-runs the read-only environment and Homebrew probes. Overlapping calls collapse into one
     * trailing refresh; the button is disabled for the duration. Never runs diagnose or a mutating
     * command, and only the completion of this refresh moves {@code Last checked}.
     */
    public void refresh() {
        if (closed) {
            return;
        }
        if (refreshing) {
            refreshQueued = true;
            return;
        }
        refreshing = true;
        guardRefreshButton.setDisable(true);
        CompletableFuture<EnvironmentProbe.Snapshot> environmentFuture = environmentSnapshots.capture()
                .handle((snapshot, failure) -> {
                    if (failure != null) {
                        log.log(Level.FINE, "Guard environment probe failed", failure);
                        return null;
                    }
                    return snapshot;
                });
        CompletableFuture<Optional<Instant>> indexFuture = indexPort.newest()
                .handle((value, failure) -> failure == null && value != null
                        ? value
                        : Optional.<Instant>empty());
        CompletableFuture<HomebrewConflicts> homebrewFuture = gateway.homebrewDetails()
                .handle((value, failure) -> {
                    if (failure != null) {
                        log.log(Level.FINE, "Guard Homebrew probe failed", failure);
                        return null;
                    }
                    return value;
                });
        environmentFuture
                .thenCombine(indexFuture, PartialSnapshot::new)
                .thenCombine(homebrewFuture, (partial, conflicts) ->
                        new GuardSnapshot(partial.environment(), partial.indexStamp(), conflicts))
                .whenComplete((snapshot, failure) -> {
                    if (failure != null) {
                        log.log(Level.FINE, "Guard refresh failed", failure);
                    }
                    Platform.runLater(() -> finishRefresh(snapshot));
                });
    }

    @FXML
    private void onRefreshProbes() {
        refresh();
    }

    private void finishRefresh(GuardSnapshot snapshot) {
        refreshing = false;
        if (closed) {
            return;
        }
        guardRefreshButton.setDisable(false);
        applySnapshot(snapshot == null
                ? new GuardSnapshot(null, Optional.empty(), null)
                : snapshot);
        if (refreshQueued) {
            refreshQueued = false;
            refresh();
        }
    }

    /** FX thread only: one pass replaces every section from a single probe result. */
    private void applySnapshot(GuardSnapshot snapshot) {
        environmentSnapshot = snapshot.environment();
        environmentFailed = snapshot.environment() == null;
        homebrewFailed = snapshot.conflicts() == null;
        homebrewModel = HomebrewConflictModel.of(snapshot.conflicts());
        traceModel = ShellPathTraceModel.of(snapshot.conflicts(), userHome());
        lastIndexStamp = snapshot.indexStamp().orElse(null);
        homebrewLoaded = true;
        firstProbeDone = true;
        lastCheckedAt = Instant.now();
        recomputeWarnings();
        renderSummary();
        renderEnvironment();
        renderCompatibility();
        renderHomebrew();
        renderHealth();
    }

    private void recomputeWarnings() {
        GuardRun run = settings.lastGuardRun().orElse(null);
        int brokenLinks = run == null ? 0 : run.brokenLinks();
        warnings = GuardWarnings.of(state.migrationRequired().get(),
                homebrewModel.shadowedCount(), lastIndexStamp, Instant.now(), brokenLinks);
        state.guardWarningCount().set(warnings.total());
    }

    /** FX thread only: the one line that answers "is anything wrong?". */
    private void renderSummary() {
        if (!firstProbeDone) {
            guardSummaryText.setText("");
            guardSummaryChecked.setText("");
            show(guardSummaryChecked, false);
            return;
        }
        int total = warnings.total();
        String text = switch (total) {
            case 0 -> i18n.t("guard.summary.none");
            case 1 -> i18n.t("guard.summary.attention.one", total);
            default -> i18n.t("guard.summary.attention.other", total);
        };
        guardSummaryText.setText(text);
        guardSummaryText.setAccessibleText(text);
        FontIcon icon = Icons.of(total == 0 ? Feather.CHECK_CIRCLE : Feather.ALERT_TRIANGLE);
        icon.setIconSize(12);
        guardSummaryIcon.setGraphic(icon);
        tone(guardSummaryIcon, total == 0 ? "guard-state-ok" : "guard-state-warn");

        boolean checked = lastCheckedAt != null;
        show(guardSummaryChecked, checked);
        if (checked) {
            String age = ageText(lastCheckedAt);
            String line = i18n.t("guard.summary.checked", age);
            guardSummaryChecked.setText(line);
            guardSummaryChecked.setAccessibleText(line);
        }
    }

    /** FX thread only: six fixed facts, explicit unknown on a failed probe, pending before the first. */
    private void renderEnvironment() {
        boolean complete = environmentSnapshot != null || environmentFailed;
        show(environmentPending, !complete);
        show(environmentFacts, complete);
        if (!complete) {
            return;
        }
        List<EnvironmentRows.Row> rows = environmentSnapshot == null
                ? List.of()
                : EnvironmentRows.of(environmentSnapshot, i18n.messages(), Instant.now());
        List<Label> labels = List.of(environmentMacOsLabel, environmentMacPortsLabel,
                environmentXcodeLabel, environmentPortIndexLabel, environmentTclLabel,
                environmentShellLabel);
        List<Label> values = List.of(environmentMacOsValue, environmentMacPortsValue,
                environmentXcodeValue, environmentPortIndexValue, environmentTclValue,
                environmentShellValue);
        boolean[] mono = {false, true, true, false, true, true};
        for (int row = 0; row < labels.size(); row++) {
            labels.get(row).setText(i18n.t(environmentLabelKey(row)));
            String value = rows.isEmpty()
                    ? i18n.t("guard.env.unknown")
                    : rows.get(row).value();
            Label cell = values.get(row);
            cell.setText(value);
            tone(cell, null);
            cell.getStyleClass().remove("guard-fact-mono");
            if (!rows.isEmpty() && rows.get(row).mono()) {
                cell.getStyleClass().add("guard-fact-mono");
            } else if (rows.isEmpty() && mono[row]) {
                cell.getStyleClass().add("guard-fact-mono");
            }
        }
    }

    private static String environmentLabelKey(int row) {
        return switch (row) {
            case 0 -> EnvironmentRows.LABEL_MAC_OS;
            case 1 -> EnvironmentRows.LABEL_MAC_PORTS;
            case 2 -> EnvironmentRows.LABEL_XCODE;
            case 3 -> EnvironmentRows.LABEL_PORT_INDEX;
            case 4 -> EnvironmentRows.LABEL_TCL;
            default -> EnvironmentRows.LABEL_SHELL;
        };
    }

    /** FX thread only: one symbol + text verdict, one sentence and exactly three facts. */
    private void renderCompatibility() {
        MigrationCard card = MigrationCard.of(state.macPortsStatus().get(), environment,
                state.migrationRequired().get());
        String version = fallback(card.macPortsVersion());
        String host = fallback(card.hostOs());
        String arch = fallback(card.arch());
        String unknown = i18n.t("guard.env.unknown");
        String dash = i18n.t("guard.migration.value.prefixUnknown");
        String hostValue = host.isEmpty() ? unknown : host;
        String archValue = arch.isEmpty() ? unknown : arch;

        switch (card.state()) {
            case OK -> setState(compatibilityState, Feather.CHECK_CIRCLE, "guard-state-ok",
                    i18n.t("guard.compat.state.inSync"));
            case REQUIRED -> setState(compatibilityState, Feather.ALERT_TRIANGLE, "guard-state-warn",
                    i18n.t("guard.compat.state.required"));
            case UNKNOWN -> setState(compatibilityState, Feather.HELP_CIRCLE,
                    "guard-state-neutral", i18n.t("guard.compat.state.unknown"));
        }
        String explanation = i18n.t(card.explanationKey(),
                version.isEmpty() ? unknown : version, hostValue, archValue);
        compatibilityExplanation.setText(explanation);
        compatibilityExplanation.setAccessibleText(explanation);

        compatibilityHostOsLabel.setText(i18n.t("guard.migration.row.hostOs"));
        compatibilityHostOsValue.setText(host.isEmpty()
                ? dash
                : i18n.t("guard.migration.value.hostOs", host));
        compatibilitySdkTargetLabel.setText(i18n.t("guard.migration.row.sdkTarget"));
        compatibilitySdkTargetValue.setText(host.isEmpty() || arch.isEmpty()
                ? dash
                : i18n.t("guard.migration.value.sdkTarget", host, arch));
        compatibilityBasePrefixLabel.setText(i18n.t("guard.migration.row.basePrefix"));
        compatibilityBasePrefixValue.setText(card.prefix().isEmpty() ? dash : card.prefix());
        compatibilityNote.setText(i18n.t("guard.migration.note"));
    }

    /** FX thread only: loading, failed, calm or the bounded three-column conflict table. */
    private void renderHomebrew() {
        if (!homebrewLoaded) {
            show(homebrewLoading, true);
            show(homebrewState, false);
            hideHomebrewBodies();
            homebrewTable.getItems().clear();
            renderTrace();
            return;
        }
        show(homebrewLoading, false);
        if (homebrewFailed) {
            setState(homebrewState, Feather.HELP_CIRCLE, "guard-state-neutral",
                    i18n.t("guard.homebrew.state.unknown"));
            renderCalm(Feather.HELP_CIRCLE,
                    i18n.t("guard.homebrew.calm.unknownTitle"),
                    i18n.t("guard.homebrew.calm.unknownBody"));
            return;
        }
        HomebrewConflictModel.State modelState = homebrewModel.state();
        if (modelState == HomebrewConflictModel.State.NO_HOMEBREW) {
            setState(homebrewState, Feather.HOME, "guard-state-neutral",
                    i18n.t("guard.homebrew.state.noHomebrew"));
            renderCalm(Feather.HOME, i18n.t("guard.homebrew.noHomebrew"),
                    i18n.t("guard.homebrew.noHomebrewBody"));
            return;
        }
        if (modelState == HomebrewConflictModel.State.EMPTY) {
            setState(homebrewState, Feather.CHECK_CIRCLE, "guard-state-ok",
                    i18n.t("guard.homebrew.state.none"));
            renderCalm(Feather.CHECK_CIRCLE, i18n.t("guard.homebrew.calm.noneTitle"),
                    i18n.t("guard.homebrew.state.noneBody"));
            return;
        }

        long shadowed = homebrewModel.shadowedCount();
        if (shadowed > 0) {
            String text = i18n.t(shadowed == 1
                    ? "guard.homebrew.state.shadowed.one"
                    : "guard.homebrew.state.shadowed.other", shadowed);
            setState(homebrewState, Feather.ALERT_TRIANGLE, "guard-state-warn", text);
        } else {
            setState(homebrewState, Feather.CHECK_CIRCLE, "guard-state-ok",
                    i18n.t("guard.homebrew.state.macPortsWins"));
        }
        show(homebrewCalm, false);
        show(homebrewConflicts, true);
        show(homebrewTable, true);
        show(homebrewNote, true);
        homebrewTable.getItems().setAll(FXCollections.observableArrayList(homebrewModel.rows()));
        double height = 42 + homebrewModel.rows().size() * 29.0 + 2;
        homebrewTable.setMinHeight(height);
        homebrewTable.setPrefHeight(height);
        homebrewTable.setMaxHeight(height);
        homebrewTable.refresh();
        renderTrace();
    }

    private void hideHomebrewBodies() {
        show(homebrewConflicts, false);
        show(homebrewTable, false);
        show(homebrewCalm, false);
        show(homebrewNote, false);
        show(homebrewTrace, false);
    }

    private void renderCalm(Feather icon, String title, String body) {
        show(homebrewConflicts, false);
        show(homebrewTable, false);
        show(homebrewCalm, true);
        show(homebrewNote, false);
        show(homebrewTrace, false);
        FontIcon graphic = Icons.of(icon);
        graphic.setIconSize(16);
        homebrewCalmIcon.setGraphic(graphic);
        homebrewCalmTitle.setText(title);
        homebrewCalmBody.setText(body);
        homebrewCalmBody.setAccessibleText(title + " " + body);
        show(homebrewTraceBody, false);
    }

    /**
     * FX thread only: one disclosure for the PATH trace. It reshapes the report the conflict
     * snapshot already carries and touches no file.
     */
    private void renderTrace() {
        boolean showTrace = homebrewLoaded
                && !homebrewFailed
                && homebrewModel.state() == HomebrewConflictModel.State.CONFLICTS
                && traceModel.isAvailable();
        show(homebrewTrace, showTrace);
        if (!showTrace) {
            show(homebrewTraceBody, false);
            return;
        }
        String shell = traceModel.shell().isBlank()
                ? i18n.t("guard.trace.shellFallback")
                : traceModel.shell();
        String toggle = i18n.t("guard.trace.toggle", shell);
        homebrewTraceToggle.setText(toggle);
        homebrewTraceToggle.setAccessibleText(toggle);

        homebrewTraceLines.getChildren().setAll(traceNodes());
        homebrewTraceChecked.setText(traceModel.checkedFiles().isEmpty()
                ? i18n.t("guard.trace.checkedNone")
                : i18n.t("guard.trace.checked",
                        String.join(", ", traceModel.checkedFiles())
                                + (traceModel.isCheckedTruncated() ? " …" : "")));
        homebrewTracePathOrder.setText(pathOrderText());
        homebrewTraceExplain.setText(i18n.t("guard.trace.explain"));
        homebrewTraceSnippet.setText(
                i18n.t("guard.trace.snippetComment") + "\n" + traceModel.snippet());
        homebrewTraceNote.setText(i18n.t("guard.trace.note"));
        applyTraceExpanded();
    }

    private List<Label> traceNodes() {
        List<Label> nodes = new ArrayList<>(ShellPathTraceModel.MAX_ENTRIES + 1);
        if (!traceModel.hasMatch()) {
            nodes.add(traceLine(i18n.t("guard.trace.noMatch"), false));
            return nodes;
        }
        ShellPathTraceModel.Entry winner = traceModel.winner().orElse(null);
        if (winner != null) {
            String text = winner.hasLine()
                    ? i18n.t("guard.trace.winner", winner.file(), winner.line(),
                            winner.directory())
                    : i18n.t("guard.trace.winnerNoLine", winner.file(), winner.directory());
            nodes.add(traceLine(text, true));
        }
        for (ShellPathTraceModel.Entry entry : traceModel.related()) {
            String text = entry.hasLine()
                    ? i18n.t("guard.trace.related", entry.file(), entry.line(),
                            entry.directory())
                    : i18n.t("guard.trace.relatedNoLine", entry.file(), entry.directory());
            nodes.add(traceLine(text, false));
        }
        return nodes;
    }

    private Label traceLine(String text, boolean winner) {
        Label line = new Label(text);
        line.getStyleClass().add("path-trace-line");
        if (!winner) {
            line.getStyleClass().add("path-trace-muted");
        }
        line.setWrapText(true);
        return line;
    }

    private String pathOrderText() {
        if (traceModel.runtimePath().isEmpty()) {
            return i18n.t("guard.trace.pathOrderEmpty");
        }
        String joined = String.join(" → ", traceModel.runtimePath())
                + (traceModel.isRuntimeTruncated() ? " → …" : "");
        return i18n.t("guard.trace.pathOrder", joined);
    }

    @FXML
    private void onToggleTrace() {
        if (!homebrewTrace.isVisible()) {
            return;
        }
        traceExpanded = !traceExpanded;
        applyTraceExpanded();
    }

    private void applyTraceExpanded() {
        boolean open = traceExpanded && homebrewTrace.isVisible();
        show(homebrewTraceBody, open);
        FontIcon chevron = Icons.of(open ? Feather.CHEVRON_DOWN : Feather.CHEVRON_RIGHT);
        chevron.setIconSize(10);
        homebrewTraceToggle.setGraphic(chevron);
    }

    private static java.nio.file.Path userHome() {
        return java.nio.file.Path.of(System.getProperty("user.home", ""));
    }

    /**
     * FX thread only: one state machine over the live panel, the last attempt and the stored run.
     * A failure never interpolates the backend exception; the stored verdict stays labelled.
     */
    private void renderHealth() {
        GuardRun stored = settings.lastGuardRun().orElse(null);
        boolean liveResult = healthPanel != null && healthPanel.phase() == HealthPanel.Phase.RESULT;
        boolean failed = healthPanel != null && healthPanel.phase() == HealthPanel.Phase.FAILED;

        show(healthRunning, diagnosticRunning);
        show(healthFailedLead, failed);
        show(healthFailedNote, failed);
        show(healthSafety, false);
        boolean repairVisible = false;

        if (diagnosticRunning) {
            setState(healthState, Feather.CLOCK, "guard-state-warn",
                    i18n.t("guard.health.state.running"));
            if (stored != null) {
                renderStoredResultLine(stored, false);
                repairVisible = stored.brokenLinks() > 0;
            } else {
                hideHealthResult();
            }
            show(healthSafety, true);
            setHealthButtons(true);
        } else if (failed) {
            setState(healthState, Feather.ALERT_TRIANGLE, "guard-state-warn",
                    i18n.t("guard.health.state.failed"));
            if (stored != null) {
                String age = ageText(stored.timestamp());
                healthFailedLead.setText(i18n.t("guard.health.failedLead", age));
                renderStoredResult(stored, true);
                repairVisible = stored.brokenLinks() > 0;
            } else {
                healthFailedLead.setText(i18n.t("guard.health.failedLeadNone"));
                hideHealthResult();
            }
            healthFailedNote.setText(i18n.t("guard.health.failedNote",
                    i18n.t("guard.health.run")));
            show(healthSafety, true);
            setHealthButtons(false);
        } else if (liveResult) {
            repairVisible = renderLiveResult(healthPanel.summary());
            show(healthSafety, repairVisible);
            setHealthButtons(false);
        } else if (stored != null) {
            renderStoredResult(stored, false);
            repairVisible = stored.brokenLinks() > 0;
            show(healthSafety, repairVisible);
            setHealthButtons(false);
        } else {
            setState(healthState, Feather.HELP_CIRCLE, "guard-state-neutral",
                    i18n.t("guard.health.state.never"));
            hideHealthResult();
            show(healthResultLine, true);
            healthResultLine.setText(i18n.t("guard.health.never"));
            show(healthSafety, false);
            setHealthButtons(false);
        }
        show(healthRepairButton, repairVisible);
        renderOutput();
    }

    private void setHealthButtons(boolean running) {
        boolean busy = running || repairRunning;
        healthDiagnoseButton.setDisable(busy);
        healthRepairButton.setDisable(busy);
        healthCopyButton.setDisable(running);
    }

    /** Stored run or the still-visible previous result; {@code lastGood} labels failure output. */
    private void renderStoredResult(GuardRun run, boolean lastGood) {
        if (!lastGood) {
            String age = ageText(run.timestamp());
            int broken = run.brokenLinks();
            if (broken > 0) {
                setState(healthState, Feather.ALERT_TRIANGLE, "guard-state-warn",
                        i18n.t(broken == 1
                                ? "guard.health.state.broken.one"
                                : "guard.health.state.broken.other", broken));
            } else if (run.healthy()) {
                setState(healthState, Feather.CHECK_CIRCLE, "guard-state-ok",
                        i18n.t("guard.health.state.healthy", age));
            } else {
                setState(healthState, Feather.ALERT_TRIANGLE, "guard-state-warn",
                        i18n.t("guard.health.state.warnings"));
            }
        }
        renderStoredResultLine(run, lastGood);
    }

    /** Result line and affected ports only; running keeps its prior verdict wording. */
    private void renderStoredResultLine(GuardRun run, boolean lastGood) {
        String age = ageText(run.timestamp());
        int broken = run.brokenLinks();
        show(healthResultLine, true);
        if (lastGood) {
            String line = i18n.t("guard.health.lastGood", age);
            if (broken > 0) {
                line = line + " · " + i18n.t(broken == 1
                        ? "guard.health.state.broken.one"
                        : "guard.health.state.broken.other", broken);
            }
            healthResultLine.setText(line);
        } else if (broken > 0) {
            healthResultLine.setText(i18n.t(broken == 1
                    ? "guard.health.result.broken.one"
                    : "guard.health.result.broken.other", age, broken));
        } else if (run.healthy()) {
            healthResultLine.setText(i18n.t("guard.health.result.healthy", age));
        } else {
            healthResultLine.setText(i18n.t("guard.health.result.warnings", age));
        }
        renderAffected(run.affectedPorts(), false);
    }

    /** Live verdict; returns whether Repair should be visible. Never persists anything here. */
    private boolean renderLiveResult(DiagnosticSummary summary) {
        String age = ageText(lastAttemptAt == null ? Instant.now() : lastAttemptAt);
        int broken = summary.brokenLinks();
        switch (summary.status()) {
            case HEALTHY -> setState(healthState, Feather.CHECK_CIRCLE, "guard-state-ok",
                    i18n.t("guard.health.state.healthy", age));
            case BROKEN -> setState(healthState, Feather.ALERT_TRIANGLE, "guard-state-warn",
                    i18n.t(broken == 1
                            ? "guard.health.state.broken.one"
                            : "guard.health.state.broken.other", broken));
            case WARNINGS -> setState(healthState, Feather.ALERT_TRIANGLE, "guard-state-warn",
                    i18n.t("guard.health.state.warnings"));
            default -> setState(healthState, Feather.HELP_CIRCLE, "guard-state-neutral",
                    i18n.t("guard.health.state.unknown"));
        }
        show(healthResultLine, true);
        switch (summary.status()) {
            case HEALTHY -> healthResultLine.setText(i18n.t("guard.health.result.healthy", age));
            case BROKEN -> healthResultLine.setText(i18n.t(broken == 1
                    ? "guard.health.result.broken.one"
                    : "guard.health.result.broken.other", age, broken));
            case WARNINGS -> healthResultLine.setText(i18n.t("guard.health.result.warnings", age));
            default -> healthResultLine.setText(i18n.t("guard.health.result.unknown", age,
                    i18n.t(summary.messageKey())));
        }
        renderAffected(summary.affectedPorts(), summary.truncated());
        return broken > 0;
    }

    private void hideHealthResult() {
        show(healthResultLine, false);
        healthResultLine.setText("");
        healthAffected.getChildren().clear();
        show(healthAffected, false);
    }

    /** Affected ports as UI prefix plus mono names, capped at {@link GuardRun#MAX_PORTS}. */
    private void renderAffected(List<String> ports, boolean truncated) {
        if (ports == null || ports.isEmpty()) {
            healthAffected.getChildren().clear();
            show(healthAffected, false);
            return;
        }
        int limit = Math.min(ports.size(), GuardRun.MAX_PORTS);
        List<String> names = ports.subList(0, limit);
        String joined = String.join(", ", names)
                + (truncated || ports.size() > limit ? " …" : "");
        List<Node> nodes = new ArrayList<>(names.size() * 2 + 1);
        Text prefix = new Text(i18n.t("guard.health.affected", ""));
        nodes.add(prefix);
        for (int index = 0; index < names.size(); index++) {
            if (index > 0) {
                nodes.add(new Text(", "));
            }
            Text name = new Text(names.get(index));
            name.getStyleClass().add("guard-mono");
            nodes.add(name);
        }
        if (truncated || ports.size() > limit) {
            nodes.add(new Text(" …"));
        }
        healthAffected.getChildren().setAll(nodes);
        healthAffected.setAccessibleText(i18n.t("guard.health.affected", joined));
        show(healthAffected, true);
    }

    /** FX thread only: one disclosure, collapsed by default and forced open while running. */
    private void renderOutput() {
        int lines = diagnosticLineCount();
        boolean visible = lines > 0 || diagnosticRunning;
        show(healthOutput, visible);
        if (!visible) {
            show(healthOutputBody, false);
            return;
        }
        boolean failed = healthPanel != null && healthPanel.phase() == HealthPanel.Phase.FAILED;
        healthOutputTitle.setText(i18n.t(failed
                ? "guard.output.lastAttempt"
                : "guard.output.title"));
        healthOutputLines.setText(diagnosticRunning
                ? i18n.t("guard.output.collecting")
                : i18n.t("guard.output.lines", lines));
        boolean open = diagnosticRunning || outputExpanded;
        show(healthOutputBody, open);
        FontIcon chevron = Icons.of(open ? Feather.CHEVRON_DOWN : Feather.CHEVRON_RIGHT);
        chevron.setIconSize(10);
        outputChevron.setGraphic(chevron);
        healthOutputToggle.setAccessibleText(healthOutputTitle.getText()
                + " " + healthOutputLines.getText());
        healthOutputText.setAccessibleText(healthOutputTitle.getText());
    }

    @FXML
    private void onToggleOutput() {
        if (!healthOutput.isVisible()) {
            return;
        }
        outputExpanded = !outputExpanded;
        renderOutput();
    }

    private void runDiagnostic() {
        if (diagnosticRunning || repairRunning || closed) {
            return;
        }
        diagnosticRunning = true;
        setHealthButtons(true);
        clearDiagnosticOutput();
        healthPanel = HealthPanel.started();
        renderHealth();
        gateway.startDiagnose(this::acceptDiagnosticLine)
                .whenComplete((process, failure) -> {
                    if (failure != null) {
                        Platform.runLater(() -> finishDiagnosticFailure(failure));
                        return;
                    }
                    if (process == null) {
                        Platform.runLater(() -> finishDiagnosticFailure(null));
                        return;
                    }
                    diagnosticProcess = process;
                    process.completion().whenComplete((result, error) ->
                            Platform.runLater(() -> finishDiagnostic(result, error)));
                });
    }

    /** Background thread only: bounded retention plus one coalesced FX flush request. */
    private void acceptDiagnosticLine(String line) {
        if (line == null || closed) {
            return;
        }
        synchronized (diagnosticOutput) {
            while (diagnosticOutput.size() >= DIAGNOSTIC_OUTPUT_CAPACITY) {
                diagnosticOutput.removeFirst();
            }
            diagnosticOutput.addLast(line);
        }
        if (outputFlushQueued.compareAndSet(false, true)) {
            Platform.runLater(this::flushDiagnosticOutput);
        }
    }

    private void flushDiagnosticOutput() {
        outputFlushQueued.set(false);
        if (closed) {
            return;
        }
        String text = diagnosticText();
        if (!text.equals(healthOutputText.getText())) {
            healthOutputText.setText(text);
            healthOutputText.positionCaret(text.length());
        }
        if (healthOutput.isVisible()) {
            healthOutputLines.setText(diagnosticRunning
                    ? i18n.t("guard.output.collecting")
                    : i18n.t("guard.output.lines", diagnosticLineCount()));
        }
    }

    private String diagnosticText() {
        synchronized (diagnosticOutput) {
            return String.join("\n", diagnosticOutput);
        }
    }

    private int diagnosticLineCount() {
        synchronized (diagnosticOutput) {
            return diagnosticOutput.size();
        }
    }

    private void clearDiagnosticOutput() {
        synchronized (diagnosticOutput) {
            diagnosticOutput.clear();
        }
        outputFlushQueued.set(false);
        healthOutputText.clear();
    }

    /** FX thread only: completion, parse, persist only genuine verdicts; never moves Last checked. */
    private void finishDiagnostic(com.drfits.ports.portsgui.backend.RunResult result,
                                  Throwable error) {
        if (closed) {
            return;
        }
        if (error != null) {
            finishDiagnosticFailure(error);
            return;
        }
        if (result == null || result.cancelled() || result.timedOut()) {
            finishDiagnosticFailure(null);
            return;
        }
        DiagnosticSummary summary = DiagnosticSummaryParser.parse(outputSnapshot());
        if (result.exitCode() != 0 && summary.healthy()) {
            // A non-zero exit can leave partial success lines behind; never persist them as health.
            finishDiagnosticFailure(null);
            return;
        }
        lastAttemptAt = Instant.now();
        healthPanel = HealthPanel.of(summary);
        if (summary.status() == DiagnosticSummary.Status.HEALTHY
                || summary.status() == DiagnosticSummary.Status.WARNINGS
                || summary.status() == DiagnosticSummary.Status.BROKEN) {
            settings.setLastGuardRun(new GuardRun(lastAttemptAt, summary.healthy(),
                    summary.brokenLinks(), summary.affectedPorts()));
        }
        endDiagnosticRun();
        recomputeWarnings();
        renderSummary();
        renderHealth();
        flushDiagnosticOutput();
    }

    /**
     * A start failure, cancellation or timeout is a stored-result failure, never a persisted
     * verdict and never an interpolated backend message.
     */
    private void finishDiagnosticFailure(Throwable failure) {
        if (closed) {
            return;
        }
        if (failure != null) {
            log.log(Level.FINE, "Guard diagnose failed", failure);
        }
        lastAttemptAt = Instant.now();
        healthPanel = HealthPanel.failed();
        endDiagnosticRun();
        renderHealth();
        flushDiagnosticOutput();
    }

    private void endDiagnosticRun() {
        diagnosticRunning = false;
        diagnosticProcess = null;
    }

    private List<String> outputSnapshot() {
        synchronized (diagnosticOutput) {
            return List.copyOf(diagnosticOutput);
        }
    }

    @FXML
    private void onRunDiagnose() {
        runDiagnostic();
    }

    /** Copies the bounded output plus the current verdict; works from the live or stored run. */
    @FXML
    private void onCopyDiagnostics() {
        String text = diagnosticReport();
        if (text.isBlank()) {
            state.toasts().info("copy-health", i18n.t("guard.health.copyEmpty"));
            return;
        }
        try {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
            state.toasts().success("copy-health", i18n.t("guard.health.copyDone"));
        } catch (RuntimeException | LinkageError unavailable) {
            state.toasts().error("copy-failed", i18n.t("ports.menu.copyFailed"));
        }
    }

    private String diagnosticReport() {
        String output = diagnosticText().strip();
        if (output.isEmpty() && settings.lastGuardRun().isEmpty()) {
            return "";
        }
        StringJoiner report = new StringJoiner("\n");
        if (healthPanel != null) {
            report.add(i18n.t(healthPanel.titleKey()));
        } else {
            report.add(i18n.t("guard.section.health"));
        }
        if (!output.isEmpty()) {
            report.add(output);
        }
        String result = healthResultLine.getText();
        if (result != null && !result.isBlank()) {
            report.add(result);
        }
        List<String> ports;
        if (healthPanel != null && healthPanel.phase() == HealthPanel.Phase.RESULT) {
            ports = healthPanel.affectedPorts();
        } else {
            GuardRun run = settings.lastGuardRun().orElse(null);
            ports = run == null ? List.of() : run.affectedPorts();
        }
        if (!ports.isEmpty()) {
            report.add(i18n.t("guard.health.affected", String.join(", ", ports)));
        }
        return report.toString().strip();
    }

    /**
     * Repair (#100/#121): the section's only mutating action. The confirmation explains that
     * {@code port rev-upgrade} may rebuild ports; the run follows the existing progress window,
     * elevated unless the install prefix is writable by this user.
     */
    @FXML
    private void onRepair() {
        if (closed || repairRunning || diagnosticRunning || repairConfirmOpen) {
            return;
        }
        repairConfirmOpen = true;
        ModalShell shell = repairConfirmation();
        shell.onClose(() -> repairConfirmOpen = false);
        if (!state.modals().show(shell)) {
            repairConfirmOpen = false;
        }
    }

    /**
     * Repair confirmation (#100/#121): question title, one lead, three facts on the 92 px column,
     * a quiet read-only note and the shipped split footer. No command row: the run may be
     * unprivileged, so the exact argv depends on the prefix probe.
     */
    private ModalShell repairConfirmation() {
        DiagnosticSummary summary = healthPanel != null
                && healthPanel.phase() == HealthPanel.Phase.RESULT
                        ? healthPanel.summary()
                        : null;
        GuardRun stored = summary == null ? settings.lastGuardRun().orElse(null) : null;
        int brokenLinks = summary != null
                ? summary.brokenLinks()
                : stored == null ? 0 : stored.brokenLinks();
        int ports = summary != null
                ? summary.affectedPorts().size()
                : stored == null ? 0 : stored.affectedPorts().size();

        Label lead = new Label(i18n.t("dialog.repair.lead"));
        lead.setId("guardRepairLead");
        lead.getStyleClass().add("sync-consent-what");
        lead.setWrapText(true);
        lead.setMaxWidth(REPAIR_CONTENT_WIDTH);

        GridPane facts = repairFacts(brokenLinks, ports);
        VBox.setMargin(facts, new Insets(11, 0, 0, 0));

        Label note = new Label(i18n.t("dialog.repair.note"));
        note.setId("guardRepairNote");
        note.getStyleClass().add("repair-note");
        note.setWrapText(true);
        note.setMaxWidth(REPAIR_CONTENT_WIDTH);
        VBox.setMargin(note, new Insets(11, 0, 0, 0));

        VBox body = new VBox(lead, facts, note);
        body.setId("guardRepairContent");

        ModalShell shell = new ModalShell("guardRepairModal", i18n.t("dialog.repair.title"));
        shell.card().getStyleClass().add("repair-card");
        shell.content(body);
        shell.actions(List.of(
                ModalShell.Action.secondary("guardRepairCancel", i18n.t("dialog.cancel"),
                        shell::dismiss, false),
                new ModalShell.Action("guardRepairConfirm", i18n.t("dialog.repair.action"),
                        () -> {
                            shell.dismiss();
                            startRepairAfterPrefixCheck();
                        }, true, true)));
        shell.initialFocus(shell.lookup("#guardRepairCancel"));
        return shell;
    }

    /** Singular only when one link in one port; every other scope uses the plural pattern. */
    static String foundKey(int brokenLinks, int ports) {
        return brokenLinks == 1 && ports == 1
                ? "dialog.repair.fact.found.one"
                : "dialog.repair.fact.found.other";
    }

    /** Found, Access and Time (#121); the scope suffix stays in the subtle tone. */
    private GridPane repairFacts(int brokenLinks, int ports) {
        GridPane facts = new GridPane();
        facts.setId("guardRepairFacts");
        facts.getStyleClass().add("sync-facts");
        ColumnConstraints labels = new ColumnConstraints(92);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        facts.getColumnConstraints().addAll(labels, values);

        addRepairFact(facts, 0,
                repairFactLabel("guardRepairFactFound", i18n.t("dialog.repair.fact.foundLabel")),
                repairFoundValue(brokenLinks, ports));
        addRepairFact(facts, 1,
                repairFactLabel("guardRepairFactAccess", i18n.t("sync.consent.fact.access")),
                repairFactValue("guardRepairFactAccessValue",
                        i18n.t("dialog.repair.fact.access")));
        addRepairFact(facts, 2,
                repairFactLabel("guardRepairFactTime", i18n.t("sync.consent.fact.time")),
                repairFactValue("guardRepairFactTimeValue", i18n.t("dialog.repair.fact.time")));
        return facts;
    }

    /** Value plus a {@code · last diagnostic} suffix, so the provenance is visually quiet. */
    private TextFlow repairFoundValue(int brokenLinks, int ports) {
        Text scope = new Text(i18n.t(foundKey(brokenLinks, ports), brokenLinks, ports));
        Text suffix = new Text(" " + i18n.t("dialog.repair.fact.found.lastDiagnostic"));
        suffix.getStyleClass().add("repair-fact-suffix");

        TextFlow value = new TextFlow(scope, suffix);
        value.setId("guardRepairFactFoundValue");
        value.getStyleClass().add("repair-fact-found");
        value.setAccessibleText(scope.getText() + suffix.getText());
        value.setPrefWidth(REPAIR_FACT_VALUE_WIDTH);
        value.setMaxWidth(Double.MAX_VALUE);
        value.setMinWidth(0);
        value.setMinHeight(Region.USE_PREF_SIZE);
        return value;
    }

    private static Label repairFactLabel(String id, String text) {
        Label label = new Label(text);
        label.setId(id);
        label.getStyleClass().add("sync-fact-label");
        label.setWrapText(true);
        label.setMinWidth(0);
        return label;
    }

    private static Label repairFactValue(String id, String text) {
        Label value = new Label(text);
        value.setId(id);
        value.getStyleClass().add("sync-fact-value");
        value.setWrapText(true);
        value.setPrefWidth(REPAIR_FACT_VALUE_WIDTH);
        value.setMaxWidth(Double.MAX_VALUE);
        value.setMinWidth(0);
        value.setMinHeight(Region.USE_PREF_SIZE);
        return value;
    }

    private static void addRepairFact(GridPane facts, int row, Label label, Node value) {
        GridPane.setConstraints(label, 0, row);
        GridPane.setConstraints(value, 1, row);
        GridPane.setHgrow(value, Priority.ALWAYS);
        facts.getChildren().addAll(label, value);
    }

    /** FX thread only: the prefix probe runs off-thread, then the repair starts or is dropped. */
    private void startRepairAfterPrefixCheck() {
        if (closed || repairRunning) {
            return;
        }
        gateway.installPrefixWritable().whenComplete((writable, error) ->
                Platform.runLater(() -> {
                    if (closed || repairRunning) {
                        return;
                    }
                    startRepair(error == null && Boolean.TRUE.equals(writable));
                }));
    }

    private void startRepair(boolean unprivileged) {
        MessageRef action = MessageRef.of("guard.action.repair");
        // The gateway sink owns the tail capture; the sheet's observer must not feed it again.
        OperationRun run = new OperationRun(action, MessageRef.of("guard.health.repair"),
                OperationCommandText.executable(state.macPortsStatus().get()),
                List.of(MacPortsCommands.revUpgrade()), line -> { },
                code -> { }, null, null);
        if (!state.operations().open(run)) {
            return;
        }
        repairRunning = true;
        healthRepairButton.setDisable(true);
        state.operation().start(action);
        repairTail.clear();
        java.util.function.Consumer<String> sink = line -> {
            repairTail.add(line);
            state.operations().append(line);
        };
        CompletableFuture<RunningProcess> started = unprivileged
                ? gateway.startUnprivileged(MacPortsCommands.revUpgrade(), sink)
                : gateway.startPrivileged(List.of(MacPortsCommands.revUpgrade()), sink);
        started.whenComplete((process, startError) -> {
            if (startError != null) {
                Platform.runLater(() -> finishRepair(null, startError));
                return;
            }
            if (process == null) {
                Platform.runLater(() -> finishRepair(null, null));
                return;
            }
            repairProcess = process;
            process.completion().whenComplete((result, error) ->
                    Platform.runLater(() -> finishRepair(result, error)));
        });
    }

    private void finishRepair(com.drfits.ports.portsgui.backend.RunResult result, Throwable error) {
        repairRunning = false;
        repairProcess = null;
        if (closed) {
            return;
        }
        int code = result == null ? -1 : result.exitCode();
        PrivilegeOutcome outcome = error != null || result == null
                ? PrivilegeOutcome.FAILED
                : result.cancelled()
                        ? PrivilegeOutcome.CANCELED
                        : PrivilegeOutcome.classify(code, String.join("\n", repairTail.last(60)));
        String detail = error != null
                ? rootMessage(error)
                : outcome == PrivilegeOutcome.FAILED
                        ? String.join("\n", repairTail.last(20))
                        : "";
        String label = i18n.t("guard.health.repair");
        if (outcome == PrivilegeOutcome.SUCCEEDED) {
            state.operation().succeed();
            state.toasts().success("guard-repair", i18n.t("toast.operationSucceeded", label));
        } else if (outcome == PrivilegeOutcome.CANCELED) {
            state.operation().cancel();
            state.toasts().info("guard-repair", i18n.t("toast.operationCanceled", label));
        } else {
            state.operation().fail(code, detail);
            state.toasts().error("guard-repair", detail.isBlank()
                    ? i18n.t("toast.operationFailedNoDetail", label)
                    : i18n.t("toast.operationFailed", label, detail));
        }
        state.operations().complete(outcome, code,
                outcome == PrivilegeOutcome.FAILED ? detail : "");
        if (outcome == PrivilegeOutcome.SUCCEEDED) {
            // The repair itself is not a health verdict: refresh the read-only diagnose state.
            runDiagnostic();
            return;
        }
        recomputeWarnings();
        renderHealth();
    }

    private static String rootMessage(Throwable failure) {
        if (failure == null) {
            return "";
        }
        Throwable root = failure;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        String text = message == null || message.isBlank()
                ? root.getClass().getSimpleName()
                : message.strip();
        return text.length() <= DIAGNOSTIC_DETAIL_MAX
                ? text
                : text.substring(0, DIAGNOSTIC_DETAIL_MAX - 1) + "…";
    }

    private void applyLocale() {
        guardRefreshTooltip.setText(i18n.t("guard.refresh"));
        guardRefreshButton.setAccessibleText(i18n.t("guard.refresh"));
        guardScreen.setAccessibleText(i18n.t("guard.title"));

        environmentTitle.setText(i18n.t("guard.section.environment"));
        environmentPending.setText(i18n.t("guard.env.loading"));
        compatibilityTitle.setText(i18n.t("guard.section.compatibility"));
        homebrewTitle.setText(i18n.t("guard.section.homebrew"));
        healthTitle.setText(i18n.t("guard.section.health"));

        homebrewLoading.setText(i18n.t("guard.homebrew.loading"));
        homebrewNote.setText(i18n.t("guard.homebrew.note"));
        homebrewBinaryColumn.setText(i18n.t("guard.homebrew.column.binary"));
        homebrewWinningColumn.setText(i18n.t("guard.homebrew.column.winning"));
        homebrewShadowedColumn.setText(i18n.t("guard.homebrew.column.shadowed"));

        healthDiagnoseButton.setText(i18n.t("guard.health.run"));
        healthRepairButton.setText(i18n.t("guard.health.repair"));
        healthCopyButton.setText(i18n.t("guard.health.copyReport"));
        healthSafety.setText(i18n.t("guard.health.safety"));
        healthRunningLabel.setText(i18n.t("guard.health.runningLine"));

        renderSummary();
        renderEnvironment();
        renderCompatibility();
        renderHomebrew();
        renderHealth();
    }

    private String ageText(Instant stamp) {
        return GuardAge.of(stamp, Instant.now())
                .map(age -> age.renderPlain(i18n.messages()))
                .orElse("");
    }

    /** Section-owned verdict: symbol, text and tone together; colour is never the only signal. */
    private void setState(Label label, Feather icon, String toneClass, String text) {
        show(label, true);
        label.setText(text);
        label.setAccessibleText(text);
        FontIcon graphic = Icons.of(icon);
        graphic.setIconSize(13);
        label.setGraphic(graphic);
        tone(label, toneClass);
    }

    private static void tone(Label label, String toneClass) {
        label.getStyleClass().removeAll(STATE_TONES);
        if (toneClass != null) {
            label.getStyleClass().add(toneClass);
        }
    }

    private void setupHomebrewTable() {
        homebrewTable.setPlaceholder(null);
        homebrewTable.setItems(FXCollections.observableArrayList());
        homebrewBinaryColumn.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(cell.getValue()));
        homebrewWinningColumn.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(cell.getValue()));
        homebrewShadowedColumn.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(cell.getValue()));
        homebrewBinaryColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Row row, boolean empty) {
                super.updateItem(row, empty);
                setText(null);
                setGraphic(null);
                if (empty || row == null) {
                    return;
                }
                Label name = new Label(row.binary());
                name.getStyleClass().add("guard-table-binary");
                setGraphic(name);
            }
        });
        homebrewWinningColumn.setCellFactory(column -> pathCell(Row::winningPath));
        homebrewShadowedColumn.setCellFactory(column -> pathCell(Row::shadowedPath));
    }

    /** Full path with middle ellipsis and the full path in the tooltip; never a directory chip. */
    private static TableCell<Row, Row> pathCell(Function<Row, String> path) {
        return new TableCell<>() {
            @Override
            protected void updateItem(Row row, boolean empty) {
                super.updateItem(row, empty);
                setText(null);
                setGraphic(null);
                if (empty || row == null) {
                    return;
                }
                String fullPath = path.apply(row);
                Label label = new Label(fullPath);
                label.getStyleClass().add("homebrew-path");
                label.setMaxWidth(Double.MAX_VALUE);
                label.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
                if (!fullPath.isBlank()) {
                    label.setTooltip(new Tooltip(fullPath));
                }
                setGraphic(label);
            }
        };
    }

    /** Three columns at/above 900 px of page content, two below; no CSS media query. */
    private void applyFactColumns(double contentWidth) {
        int columns = contentWidth >= FACT_BREAKPOINT ? 3 : 2;
        if (columns == factColumns) {
            return;
        }
        factColumns = columns;
        reflowFacts(environmentFacts, columns);
        reflowFacts(compatibilityFacts, columns);
    }

    private void reflowFacts(GridPane grid, int columns) {
        List<ColumnConstraints> constraints = new ArrayList<>(columns);
        for (int index = 0; index < columns; index++) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(100.0 / columns);
            column.setFillWidth(true);
            column.setHgrow(Priority.ALWAYS);
            constraints.add(column);
        }
        grid.getColumnConstraints().setAll(constraints);
        List<Node> facts = grid.getChildren().stream()
                .filter(node -> node.getStyleClass().contains("guard-fact"))
                .toList();
        for (int index = 0; index < facts.size(); index++) {
            Node fact = facts.get(index);
            GridPane.setColumnIndex(fact, index % columns);
            GridPane.setRowIndex(fact, index / columns);
            GridPane.setFillWidth(fact, true);
            GridPane.setHgrow(fact, Priority.ALWAYS);
            if (fact instanceof Region region) {
                region.setMaxWidth(Double.MAX_VALUE);
            }
        }
    }

    private static String fallback(String value) {
        return value == null ? "" : value;
    }

    private static void show(Region node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    @Override
    public void close() {
        closed = true;
        RunningProcess running = diagnosticProcess;
        if (running != null) {
            running.cancel();
        }
        RunningProcess repairing = repairProcess;
        if (repairing != null) {
            repairing.cancel();
        }
        i18n.locale().removeListener(localeListener);
        state.migrationRequired().removeListener(migrationListener);
        state.macPortsStatus().removeListener(statusListener);
        state.refreshedAt().removeListener(updateListener);
        actions.bindGuardRefresh(null);
    }

    private record PartialSnapshot(EnvironmentProbe.Snapshot environment, Optional<Instant> indexStamp) {
    }

    private record GuardSnapshot(EnvironmentProbe.Snapshot environment, Optional<Instant> indexStamp,
                                 HomebrewConflicts conflicts) {
    }
}
