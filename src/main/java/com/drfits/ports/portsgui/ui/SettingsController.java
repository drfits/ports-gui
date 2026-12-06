package com.drfits.ports.portsgui.ui;

import atlantafx.base.controls.ToggleSwitch;
import com.drfits.ports.portsgui.backend.CacheAdminPort;
import com.drfits.ports.portsgui.backend.MacPortsDiskUsage;
import com.drfits.ports.portsgui.backend.MacPortsSourcesReader;
import com.drfits.ports.portsgui.config.SettingsService;
import com.drfits.ports.portsgui.config.UpdateCheckMode;
import com.drfits.ports.portsgui.core.ByteSizes;
import com.drfits.ports.portsgui.core.IndexSyncText;
import com.drfits.ports.portsgui.core.MacPortsInstallation;
import com.drfits.ports.portsgui.core.MacPortsSources;
import com.drfits.ports.portsgui.core.PortExecutables;
import com.drfits.ports.portsgui.core.PrefixLayout;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import com.drfits.ports.portsgui.ui.components.ModalShell;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Logger;

/**
 * Settings as seven flat grouped sections (#127): Menu bar, Updates, Operation window,
 * Appearance &amp; language, MacPorts, Storage and My Apps. Every change is written on the spot;
 * the menu-bar switch installs or removes the tray immediately, and the flag is also read when the
 * window closes (#50), so disabling it makes the next close quit. The port path is validated off
 * the FX thread and applies on the next launch. The MacPorts group reads {@code sources.conf} and
 * the PortIndex stamp read-only; nothing here runs MacPorts beyond the explicit
 * {@code port -q version} validation. Storage reports the SQLite cache size and can clear it off
 * the FX thread; the catalogue then rebuilds on the next refresh. FX thread only.
 */
public final class SettingsController implements AutoCloseable {

    private static final Logger log = Logger.getLogger(SettingsController.class.getName());

    private final SettingsService settings;
    private final I18n i18n;
    private final AppState state;
    private final AppActions actions;
    private final MacPortsInstallation installation;
    private final Executor ioExecutor;
    private final PortExecutables.VersionProbe versionProbe;
    private final MacPortsSourcesReader sourcesReader;
    private final CacheAdminPort cacheAdmin;
    private final Runnable onCacheCleared;
    private final ToggleGroup updateModeGroup = new ToggleGroup();
    private final ChangeListener<Toggle> updateModeListener =
            (observable, old, selected) -> onUpdateModeChanged(old, selected);
    private final InvalidationListener requestedTotalListener =
            observable -> updateMyAppsState();

    /** What the MacPorts group is currently reporting; re-rendered on locale changes. */
    private enum PathStatus {
        DEFAULT,
        NONE,
        CHECKING,
        VALID,
        INVALID_PATH,
        MISSING,
        NOT_EXECUTABLE,
        NOT_A_PORT
    }

    private PathStatus pathStatus = PathStatus.DEFAULT;
    private String pathVersion = "";
    private long validationGeneration;
    private Optional<Path> displayExecutable = Optional.empty();
    private InstallationFacts lastFacts;
    private Tooltip indexTooltip;
    private Tooltip sourcesTooltip;
    private FontIcon statusGlyph;

    private final StringConverter<Locale> localeConverter = new StringConverter<>() {
        @Override
        public String toString(Locale locale) {
            return locale == null ? "" : i18n.nativeName(locale);
        }

        @Override
        public Locale fromString(String text) {
            for (Locale supported : i18n.supported()) {
                if (i18n.nativeName(supported).equals(text)) {
                    return supported;
                }
            }
            return null;
        }
    };

    private ToggleSwitch traySwitch;
    private ToggleSwitch closeToTraySwitch;
    private ToggleSwitch autoCloseSwitch;
    private RadioButton syncModeRow;
    private RadioButton selfupdateModeRow;
    private Label syncModeTag;
    private Label syncModeDescription;
    private Label selfupdateModeDescription;

    private boolean updating;
    private boolean cacheFailed;
    private Timeline cacheSizePoll;

    @FXML
    private ScrollPane settingsScreen;
    @FXML
    private Label sectionMenuBarTitle;
    @FXML
    private Label sectionUpdatesTitle;
    @FXML
    private Label sectionOperationTitle;
    @FXML
    private Label sectionAppearanceLanguageTitle;
    @FXML
    private Label sectionMacPortsTitle;
    @FXML
    private Label sectionStorageTitle;
    @FXML
    private Label sectionMyAppsTitle;
    @FXML
    private Label updatesLead;
    @FXML
    private Label macPortsLead;
    @FXML
    private Label traySwitchLabel;
    @FXML
    private Label traySwitchDescription;
    @FXML
    private HBox traySwitchSlot;
    @FXML
    private Label closeToTraySwitchLabel;
    @FXML
    private Label closeToTraySwitchDescription;
    @FXML
    private HBox closeToTraySwitchSlot;
    @FXML
    private VBox updateModeSlot;
    @FXML
    private Label autoCloseSwitchLabel;
    @FXML
    private Label autoCloseSwitchDescription;
    @FXML
    private HBox autoCloseSwitchSlot;
    @FXML
    private Label languageTitle;
    @FXML
    private ComboBox<Locale> languageChoice;
    @FXML
    private Label portPathLabel;
    @FXML
    private Label portPathSub;
    @FXML
    private TextField portPathField;
    @FXML
    private Button portPathChoose;
    @FXML
    private Button portPathReset;
    @FXML
    private Label portPathStatus;
    @FXML
    private Label portPrefixKey;
    @FXML
    private Label portPrefixValue;
    @FXML
    private Label portSourcesKey;
    @FXML
    private Label portSourcesValue;
    @FXML
    private Label portIndexKey;
    @FXML
    private Label portIndexValue;
    @FXML
    private Label portPathFoot;
    @FXML
    private Label myAppsLabel;
    @FXML
    private Label myAppsSub;
    @FXML
    private Button myAppsExportButton;
    @FXML
    private Button myAppsImportButton;
    @FXML
    private Label myAppsNote;
    @FXML
    private Label cacheTitle;
    @FXML
    private Label cacheDetail;
    @FXML
    private Label cacheLead;
    @FXML
    private Button cacheClearButton;
    @FXML
    private Label cacheSwitchLabel;
    @FXML
    private Label cacheSwitchDescription;
    @FXML
    private HBox cacheSwitchSlot;
    private ToggleSwitch cacheSwitch;

    public SettingsController(SettingsService settings, I18n i18n,
                              AppState state, AppActions actions, MacPortsInstallation installation,
                              Executor ioExecutor, PortExecutables.VersionProbe versionProbe,
                              MacPortsSourcesReader sourcesReader) {
        this(settings, i18n, state, actions, installation, ioExecutor, versionProbe,
                sourcesReader, null, null);
    }

    /** Full seam: {@code cacheAdmin} may be {@code null} when the host has no disk cache. */
    public SettingsController(SettingsService settings, I18n i18n,
                              AppState state, AppActions actions, MacPortsInstallation installation,
                              Executor ioExecutor, PortExecutables.VersionProbe versionProbe,
                              MacPortsSourcesReader sourcesReader, CacheAdminPort cacheAdmin) {
        this(settings, i18n, state, actions, installation, ioExecutor, versionProbe,
                sourcesReader, cacheAdmin, null);
    }

    /**
     * Full seam: {@code cacheAdmin} may be {@code null} when the host has no disk cache;
     * {@code onCacheCleared} asks the host to rebuild the catalogue after a successful clear.
     */
    public SettingsController(SettingsService settings, I18n i18n,
                              AppState state, AppActions actions, MacPortsInstallation installation,
                              Executor ioExecutor, PortExecutables.VersionProbe versionProbe,
                              MacPortsSourcesReader sourcesReader, CacheAdminPort cacheAdmin,
                              Runnable onCacheCleared) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.state = Objects.requireNonNull(state, "state");
        this.actions = Objects.requireNonNull(actions, "actions");
        this.installation = installation == null ? MacPortsInstallation.none() : installation;
        this.ioExecutor = Objects.requireNonNull(ioExecutor, "ioExecutor");
        this.versionProbe = Objects.requireNonNull(versionProbe, "versionProbe");
        this.sourcesReader = Objects.requireNonNull(sourcesReader, "sourcesReader");
        this.cacheAdmin = cacheAdmin;
        this.onCacheCleared = onCacheCleared;
    }

    @FXML
    private void initialize() {
        statusGlyph = new FontIcon();
        statusGlyph.setIconSize(12);
        statusGlyph.setMouseTransparent(true);
        portPathStatus.setGraphic(statusGlyph);
        portPathStatus.setContentDisplay(ContentDisplay.LEFT);

        languageChoice.getItems().setAll(i18n.supported());
        languageChoice.setConverter(localeConverter);

        traySwitch = createSwitch("traySwitch");
        closeToTraySwitch = createSwitch("closeToTraySwitch");
        autoCloseSwitch = createSwitch("autoCloseSwitch");
        cacheSwitch = createSwitch("cacheSwitch");
        traySwitchSlot.getChildren().setAll(traySwitch);
        closeToTraySwitchSlot.getChildren().setAll(closeToTraySwitch);
        // Hiding without a way back would strand the process, so the row needs the tray icon.
        closeToTraySwitch.disableProperty().bind(traySwitch.selectedProperty().not());
        autoCloseSwitchSlot.getChildren().setAll(autoCloseSwitch);
        cacheSwitchSlot.getChildren().setAll(cacheSwitch);
        cacheSwitch.setDisable(cacheAdmin == null);
        buildUpdateModeRows();

        refreshControls();

        displayExecutable = installation.effective();
        portPathField.setText(settings.portPath()
                .orElseGet(() -> displayExecutable.map(Path::toString).orElse("")));
        pathStatus = displayExecutable.isPresent() ? PathStatus.DEFAULT : PathStatus.NONE;
        portPathField.focusedProperty().addListener((observable, wasFocused, focused) -> {
            if (wasFocused && !focused) {
                commitPortPathIfChanged();
            }
        });
        renderPathStatus();
        refreshInstallationFacts();
        updateIndexRow();

        languageChoice.valueProperty().addListener((observable, old, value) -> {
            if (!updating && value != null) {
                settings.setLanguage(value);
                i18n.setLocale(value);
            }
        });
        traySwitch.selectedProperty().addListener((observable, old, value) -> {
            if (!updating) {
                settings.setTrayEnabled(value);
                actions.setTrayEnabled(value);
                log.fine(value
                        ? "Menu bar tray installed from Settings"
                        : "Menu bar tray removed from Settings");
            }
        });
        closeToTraySwitch.selectedProperty().addListener((observable, old, value) -> {
            if (!updating) {
                settings.setCloseToTray(value);
            }
        });
        autoCloseSwitch.selectedProperty().addListener((observable, old, value) -> {
            if (!updating) {
                settings.setAutoCloseProgress(value);
            }
        });
        cacheSwitch.selectedProperty().addListener((observable, old, value) -> {
            if (!updating) {
                settings.setPortCacheEnabled(value);
                if (cacheAdmin != null) {
                    // Turning caching off deletes the database, so the size row drops to zero.
                    cacheAdmin.setEnabled(value);
                }
                updateCacheRow();
            }
        });
        // Re-entering Settings shows the current cache size instead of the last "cleared" note.
        settingsScreen.sceneProperty().addListener((observable, old, scene) -> {
            if (cacheSizePoll != null) {
                cacheSizePoll.stop();
            }
            if (scene != null && old == null) {
                cacheFailed = false;
                updateCacheRow();
            }
        });

        applyLocale();
        i18n.locale().addListener(localeListener);
        state.requestedTotal().addListener(requestedTotalListener);
        state.indexStamp().addListener(indexListener);

        if (settings.portPath().isPresent()) {
            commitPortPath();
        }
    }

    private final InvalidationListener indexListener = observable -> updateIndexRow();

    private final InvalidationListener localeListener = observable -> applyLocale();

    private void refreshControls() {
        updating = true;
        languageChoice.setValue(i18n.localeValue());
        traySwitch.setSelected(settings.trayEnabled());
        closeToTraySwitch.setSelected(settings.closeToTray());
        autoCloseSwitch.setSelected(settings.autoCloseProgress());
        cacheSwitch.setSelected(settings.portCacheEnabled());
        selectUpdateMode(settings.updateCheckMode());
        updating = false;
    }

    private static ToggleSwitch createSwitch(String id) {
        ToggleSwitch toggle = new ToggleSwitch();
        toggle.setId(id);
        toggle.getStyleClass().add("settings-switch");
        toggle.setFocusTraversable(true);
        toggle.setAccessibleRole(AccessibleRole.CHECK_BOX);
        toggle.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.SPACE || event.getCode() == KeyCode.ENTER) {
                toggle.fire();
                event.consume();
            }
        });
        return toggle;
    }

    /**
     * Two flat radio rows in one group (#72, #127). A {@link RadioButton} brings the
     * {@code RADIO_BUTTON} role, Space activation and arrow navigation for free; the stock
     * indicator is collapsed by CSS and the graphic carries the row anatomy. Selection only
     * persists the mode – nothing here runs MacPorts.
     */
    private void buildUpdateModeRows() {
        syncModeRow = createUpdateModeRow(UpdateCheckMode.SYNC);
        selfupdateModeRow = createUpdateModeRow(UpdateCheckMode.SELFUPDATE);
        updateModeGroup.getToggles().setAll(syncModeRow, selfupdateModeRow);
        updateModeSlot.getChildren().setAll(syncModeRow, selfupdateModeRow);
        updateModeGroup.selectedToggleProperty().addListener(updateModeListener);
    }

    private RadioButton createUpdateModeRow(UpdateCheckMode mode) {
        RadioButton row = new RadioButton();
        row.setId(mode == UpdateCheckMode.SYNC ? "updateModeSync" : "updateModeSelfupdate");
        row.getStyleClass().add("settings-row");
        row.getStyleClass().add("settings-radio");
        if (mode != UpdateCheckMode.SYNC) {
            row.getStyleClass().add("settings-row-split");
        }
        row.setUserData(mode);
        row.setToggleGroup(updateModeGroup);
        row.setMnemonicParsing(false);
        row.setFocusTraversable(true);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        row.setMaxWidth(Double.MAX_VALUE);
        row.setMinWidth(0);
        // Padding and the empty tail of the row must select too, not only the graphic.
        row.setOnMouseClicked(event -> {
            if (!row.isSelected()) {
                row.setSelected(true);
            }
        });

        Region dot = new Region();
        dot.getStyleClass().add("settings-radio-dot");
        dot.setMinSize(14, 14);
        dot.setPrefSize(14, 14);
        dot.setMaxSize(14, 14);

        Label command = new Label(mode.command());
        command.getStyleClass().add("settings-row-label-mono");
        HBox header = new HBox(7, command);
        header.setAlignment(Pos.CENTER_LEFT);
        if (mode.isDefault()) {
            syncModeTag = new Label(i18n.t("settings.update.default"));
            syncModeTag.getStyleClass().add("settings-tag");
            header.getChildren().add(syncModeTag);
        }

        Label description = new Label();
        description.getStyleClass().add("settings-row-sub");
        description.setWrapText(true);
        description.setMinWidth(0);
        if (mode == UpdateCheckMode.SYNC) {
            syncModeDescription = description;
        } else {
            selfupdateModeDescription = description;
        }

        VBox copy = new VBox(2, header, description);
        copy.getStyleClass().add("settings-row-main");
        copy.setMinWidth(0);
        copy.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(copy, Priority.ALWAYS);

        HBox content = new HBox(10, dot, copy);
        content.setAlignment(Pos.TOP_LEFT);
        content.setMinWidth(0);
        content.setMaxWidth(Double.MAX_VALUE);
        row.setGraphic(content);
        return row;
    }

    private void onUpdateModeChanged(Toggle old, Toggle selected) {
        if (updating) {
            return;
        }
        if (selected == null) {
            // A radio group always keeps one option; restore the previous row defensively.
            if (old != null) {
                updating = true;
                old.setSelected(true);
                updating = false;
            }
            return;
        }
        if (selected.getUserData() instanceof UpdateCheckMode mode) {
            settings.setUpdateCheckMode(mode);
        }
    }

    private void selectUpdateMode(UpdateCheckMode mode) {
        RadioButton target = mode == UpdateCheckMode.SELFUPDATE ? selfupdateModeRow : syncModeRow;
        if (target != null && !target.isSelected()) {
            target.setSelected(true);
        }
    }

    // ---- MacPorts installation group (#8) -----------------------------------------------------

    @FXML
    private void onPortPathCommitted() {
        commitPortPathIfChanged();
    }

    @FXML
    private void onChoosePortPath() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(i18n.t("settings.macports.chooseTitle"));
        displayExecutable
                .map(Path::getParent)
                .filter(parent -> Files.isDirectory(parent))
                .ifPresent(directory -> chooser.setInitialDirectory(directory.toFile()));
        File selected;
        try {
            selected = chooser.showOpenDialog(portPathField.getScene() == null
                    ? null
                    : portPathField.getScene().getWindow());
        } catch (RuntimeException unavailable) {
            log.fine("File chooser unavailable: " + unavailable.getMessage());
            return;
        }
        if (selected != null) {
            portPathField.setText(selected.getAbsolutePath());
            commitPortPath();
        }
    }

    @FXML
    private void onResetPortPath() {
        validationGeneration++;
        settings.clearPortPath();
        displayExecutable = installation.detected();
        pathVersion = "";
        portPathField.setText(displayExecutable.map(Path::toString).orElse(""));
        pathStatus = displayExecutable.isPresent() ? PathStatus.DEFAULT : PathStatus.NONE;
        renderPathStatus();
        refreshInstallationFacts();
    }

    private void commitPortPathIfChanged() {
        String current = portPathValue();
        String shown = settings.portPath()
                .orElseGet(() -> displayExecutable.map(Path::toString).orElse(""));
        if (!current.equals(shown)) {
            commitPortPath();
        }
    }

    /**
     * Validates off the FX thread and stores only a path that answered {@code port -q version}.
     * A rejected candidate leaves the previous preference untouched, so the detected port keeps
     * working; a stored path that fails revalidation is cleared.
     */
    private void commitPortPath() {
        String raw = portPathValue();
        if (raw.isEmpty()) {
            validationGeneration++;
            settings.clearPortPath();
            displayExecutable = installation.detected();
            pathVersion = "";
            portPathField.setText(displayExecutable.map(Path::toString).orElse(""));
            pathStatus = displayExecutable.isPresent() ? PathStatus.DEFAULT : PathStatus.NONE;
            renderPathStatus();
            refreshInstallationFacts();
            return;
        }
        Optional<Path> parsed = PortExecutables.configured(raw);
        if (parsed.isEmpty()) {
            pathStatus = PathStatus.INVALID_PATH;
            renderPathStatus();
            return;
        }
        Path candidate = parsed.get();
        long generation = ++validationGeneration;
        pathStatus = PathStatus.CHECKING;
        renderPathStatus();
        CompletableFuture.supplyAsync(
                        () -> PortExecutables.validate(candidate, versionProbe), ioExecutor)
                .thenAccept(validation -> Platform.runLater(() -> onValidated(generation, validation)));
    }

    private String portPathValue() {
        return portPathField.getText() == null ? "" : portPathField.getText().strip();
    }

    private void onValidated(long generation, PortExecutables.Validation validation) {
        if (generation != validationGeneration || validation.path() == null) {
            return;
        }
        Optional<Path> current = PortExecutables.configured(portPathField.getText());
        if (current.isEmpty() || !current.get().equals(validation.path())) {
            // The field changed while the probe ran; this result is already stale.
            return;
        }
        if (validation.valid()) {
            String stored = validation.path().toString();
            settings.setPortPath(stored);
            portPathField.setText(stored);
            displayExecutable = Optional.of(validation.path());
            pathVersion = validation.version();
            pathStatus = PathStatus.VALID;
            renderPathStatus();
            refreshInstallationFacts();
            return;
        }
        // The stored key must not keep pointing at a file that no longer answers as MacPorts.
        if (settings.portPath().filter(stored -> stored.equals(validation.path().toString()))
                .isPresent()) {
            settings.clearPortPath();
        }
        pathStatus = switch (validation.state()) {
            case NOT_EXECUTABLE -> PathStatus.NOT_EXECUTABLE;
            case NOT_A_PORT -> PathStatus.NOT_A_PORT;
            default -> PathStatus.MISSING;
        };
        renderPathStatus();
    }

    private void renderPathStatus() {
        String text;
        boolean error = false;
        boolean ok = false;
        Feather glyph = null;
        switch (pathStatus) {
            case DEFAULT -> text = "";
            case NONE -> {
                text = i18n.t("settings.macports.detectedNone");
                error = true;
                glyph = Feather.ALERT_TRIANGLE;
            }
            case CHECKING -> text = i18n.t("settings.macports.checking");
            case VALID -> {
                text = i18n.t("settings.macports.valid", pathVersion);
                ok = true;
                glyph = Feather.CHECK_CIRCLE;
            }
            case INVALID_PATH -> {
                text = i18n.t("settings.macports.error.path");
                error = true;
                glyph = Feather.ALERT_TRIANGLE;
            }
            case MISSING -> {
                text = i18n.t("settings.macports.error.missing");
                error = true;
                glyph = Feather.ALERT_TRIANGLE;
            }
            case NOT_EXECUTABLE -> {
                text = i18n.t("settings.macports.error.executable");
                error = true;
                glyph = Feather.ALERT_TRIANGLE;
            }
            default -> {
                text = i18n.t("settings.macports.error.notPort");
                error = true;
                glyph = Feather.ALERT_TRIANGLE;
            }
        }
        boolean visible = !text.isBlank();
        portPathStatus.setText(text);
        portPathStatus.setVisible(visible);
        portPathStatus.setManaged(visible);
        portPathStatus.setAccessibleText(text);
        portPathStatus.getStyleClass().removeAll("ok", "error");
        if (ok) {
            portPathStatus.getStyleClass().add("ok");
        }
        if (error) {
            portPathStatus.getStyleClass().add("error");
        }
        if (glyph == null) {
            portPathStatus.setGraphic(null);
        } else {
            statusGlyph.setIconCode(glyph);
            // LabeledSkinBase drops an unparented graphic after DEFAULT/CHECKING; force a
            // detach/attach so every async state paints its symbol again (bug 127-01).
            portPathStatus.setGraphic(null);
            portPathStatus.setGraphic(statusGlyph);
            statusGlyph.setVisible(true);
            statusGlyph.setManaged(true);
        }
    }

    /** Prefix and sources come from the effective executable; both reads stay off the FX thread. */
    private void refreshInstallationFacts() {
        portPrefixValue.setText(i18n.t("settings.macports.reading"));
        portSourcesValue.setText(i18n.t("settings.macports.reading"));
        Optional<Path> executable = displayExecutable;
        CompletableFuture.supplyAsync(() -> {
            Optional<PrefixLayout> layout = executable.flatMap(MacPortsDiskUsage::resolveLayout);
            Optional<Path> prefix = layout.map(PrefixLayout::prefix);
            MacPortsSources sources = prefix
                    .map(found -> sourcesReader.read(found.resolve("etc").resolve("macports")
                            .resolve("sources.conf")))
                    .orElseGet(MacPortsSources::unreadable);
            return new InstallationFacts(prefix, sources);
        }, ioExecutor).thenAccept(facts -> Platform.runLater(() -> renderInstallationFacts(facts)));
    }

    private void renderInstallationFacts(InstallationFacts facts) {
        lastFacts = facts;
        portPrefixValue.setText(facts.prefix().map(Path::toString)
                .orElseGet(() -> i18n.t("settings.macports.unavailable")));
        portPrefixValue.setAccessibleText(portPrefixValue.getText());
        portSourcesValue.setText(sourcesText(facts.sources()));
        String full = sourcesFullText(facts.sources());
        if (sourcesTooltip == null) {
            sourcesTooltip = new Tooltip();
            portSourcesValue.setTooltip(sourcesTooltip);
        }
        sourcesTooltip.setText(full);
        portSourcesValue.setAccessibleText(full);
    }

    /** One ellipsized line: the first source plus how many more are configured. */
    private String sourcesText(MacPortsSources sources) {
        if (!sources.readable()) {
            return i18n.t("settings.macports.sources.none");
        }
        if (sources.entries().isEmpty()) {
            return i18n.t("settings.macports.sources.empty");
        }
        String first = sources.entries().get(0).display();
        int hidden = sources.entries().size() - 1;
        return hidden == 0
                ? first
                : first + " " + i18n.t("settings.macports.sources.more", hidden);
    }

    private String sourcesFullText(MacPortsSources sources) {
        if (!sources.readable()) {
            return i18n.t("settings.macports.sources.none");
        }
        if (sources.entries().isEmpty()) {
            return i18n.t("settings.macports.sources.empty");
        }
        return String.join("\n",
                sources.entries().stream().map(MacPortsSources.Entry::display).toList());
    }

    private void updateIndexRow() {
        IndexSyncText view = IndexSyncText.render(state.indexStamp().get(), Instant.now(),
                i18n.messages(), i18n.localeValue());
        portIndexValue.setText(state.indexStamp().get() == null
                ? i18n.t("settings.macports.unavailable")
                : view.label());
        if (indexTooltip == null) {
            indexTooltip = new Tooltip();
            portIndexValue.setTooltip(indexTooltip);
        }
        indexTooltip.setText(view.tooltip());
        portIndexValue.setAccessibleText(view.tooltip());
    }

    private record InstallationFacts(Optional<Path> prefix, MacPortsSources sources) {
    }

    private void applyLocale() {
        sectionMenuBarTitle.setText(i18n.t("settings.section.menuBar"));
        sectionUpdatesTitle.setText(i18n.t("settings.section.updates"));
        sectionOperationTitle.setText(i18n.t("settings.section.operation"));
        sectionAppearanceLanguageTitle.setText(i18n.t("settings.section.interface"));
        sectionMacPortsTitle.setText(i18n.t("settings.section.macports"));
        sectionStorageTitle.setText(i18n.t("settings.section.storage"));
        sectionMyAppsTitle.setText(i18n.t("settings.section.myApps"));
        updatesLead.setText(i18n.t("settings.updates.lead"));
        macPortsLead.setText(i18n.t("settings.macports.description"));
        cacheLead.setText(i18n.t("settings.cache.lead"));
        cacheSwitchLabel.setText(i18n.t("settings.cache.enable"));
        cacheSwitchDescription.setText(i18n.t("settings.cache.enable.description"));
        cacheTitle.setText(i18n.t("settings.cache.title"));
        cacheClearButton.setText(i18n.t("settings.cache.clear"));

        languageTitle.setText(i18n.t("settings.language.title"));

        traySwitchLabel.setText(i18n.t("settings.tray.show"));
        traySwitchDescription.setText(i18n.t("settings.menuBar.description"));
        closeToTraySwitchLabel.setText(i18n.t("settings.closeToTray.keep"));
        closeToTraySwitchDescription.setText(i18n.t("settings.closeToTray.keep.description"));
        autoCloseSwitchLabel.setText(i18n.t("settings.progress.autoClose"));
        autoCloseSwitchDescription.setText(i18n.t("settings.progress.autoClose.description"));
        if (syncModeTag != null) {
            syncModeTag.setText(i18n.t("settings.update.default"));
        }
        syncModeDescription.setText(i18n.t(UpdateCheckMode.SYNC.descriptionKey()));
        selfupdateModeDescription.setText(i18n.t(UpdateCheckMode.SELFUPDATE.descriptionKey()));
        syncModeRow.setAccessibleText(
                UpdateCheckMode.SYNC.command() + " – " + syncModeDescription.getText());
        syncModeRow.setAccessibleHelp(i18n.t("settings.updates.lead"));
        selfupdateModeRow.setAccessibleText(UpdateCheckMode.SELFUPDATE.command() + " – "
                + selfupdateModeDescription.getText());
        selfupdateModeRow.setAccessibleHelp(i18n.t("settings.updates.lead"));

        portPathLabel.setText(i18n.t("settings.macports.path"));
        portPathSub.setText(i18n.t("settings.macports.path.sub"));
        portPathField.setPromptText(i18n.t("settings.macports.pathPrompt"));
        portPathChoose.setText(i18n.t("settings.macports.choose"));
        portPathReset.setText(i18n.t("settings.macports.useDetected"));
        portPathFoot.setText(i18n.t("settings.macports.foot"));
        portPrefixKey.setText(i18n.t("settings.macports.prefix"));
        portSourcesKey.setText(i18n.t("settings.macports.sources"));
        portIndexKey.setText(i18n.t("settings.macports.index"));
        portPathField.setAccessibleText(i18n.t("settings.macports.path"));
        portPathChoose.setAccessibleText(i18n.t("settings.macports.choose"));
        portPathReset.setAccessibleText(i18n.t("settings.macports.useDetected"));

        myAppsExportButton.setText(i18n.t("settings.myApps.export"));
        myAppsImportButton.setText(i18n.t("settings.myApps.import"));
        myAppsExportButton.setAccessibleText(myAppsExportButton.getText());
        myAppsImportButton.setAccessibleText(myAppsImportButton.getText());
        myAppsNote.setText(i18n.t("settings.myApps.note"));
        updateMyAppsState();

        renderPathStatus();
        updateIndexRow();
        if (lastFacts != null) {
            renderInstallationFacts(lastFacts);
        } else {
            portPrefixValue.setText(i18n.t("settings.macports.reading"));
            portSourcesValue.setText(i18n.t("settings.macports.reading"));
        }

        languageChoice.setAccessibleText(i18n.t("settings.language.title"));
        traySwitch.setAccessibleText(i18n.t("settings.tray.show"));
        traySwitch.setAccessibleHelp(i18n.t("settings.menuBar.description"));
        closeToTraySwitch.setAccessibleText(i18n.t("settings.closeToTray.keep"));
        closeToTraySwitch.setAccessibleHelp(i18n.t("settings.closeToTray.keep.description"));
        autoCloseSwitch.setAccessibleText(i18n.t("settings.progress.autoClose"));
        autoCloseSwitch.setAccessibleHelp(i18n.t("settings.progress.autoClose.description"));
        cacheSwitch.setAccessibleText(i18n.t("settings.cache.enable"));
        cacheClearButton.setAccessibleText(i18n.t("settings.cache.clear"));
        cacheClearButton.setAccessibleHelp(i18n.t("settings.cache.lead"));
        updateCacheRow();

        // Keep the selector in sync when the language changes from the footer.
        boolean wasUpdating = updating;
        updating = true;
        languageChoice.setValue(i18n.localeValue());
        updating = wasUpdating;

        // Force the generic cell renderers to pick up the new locale.
        languageChoice.setConverter(localeConverter);
    }

    @FXML
    private void onExportMyApps() {
        actions.exportMyApps();
    }

    @FXML
    private void onImportMyApps() {
        actions.importMyApps();
    }

    /** Destructive and cheap to rebuild, but never without a confirmation card. */
    @FXML
    private void onClearCache() {
        if (!cacheAvailable() || cacheClearButton.isDisable()) {
            return;
        }
        ModalShell shell = new ModalShell("cacheModal", i18n.t("dialog.cache.title"));
        Label body = new Label(i18n.t("dialog.cache.body"));
        body.setId("cacheModalBody");
        body.setWrapText(true);
        shell.content(body);
        shell.actions(List.of(
                ModalShell.Action.secondary("cacheCancel", i18n.t("dialog.cancel"),
                        shell::dismiss, true),
                ModalShell.Action.primary("cacheClearConfirm", i18n.t("dialog.cache.action"),
                        () -> {
                            shell.dismiss();
                            clearCache(true);
                        })));
        shell.initialFocus(shell.lookup("#cacheCancel"));
        state.modals().show(shell);
    }

    private void clearCache(boolean rebuildAfterwards) {
        cacheFailed = false;
        cacheClearButton.setDisable(true);
        cacheDetail.setText(i18n.t("settings.cache.clearing"));
        CompletableFuture.runAsync(cacheAdmin::clear, ioExecutor)
                .whenComplete((ignored, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        cacheFailed = true;
                        log.log(java.util.logging.Level.FINE, "Cache clear failed", error);
                    }
                    cacheClearButton.setDisable(false);
                    updateCacheRow();
                    if (error == null && rebuildAfterwards && cacheAvailable() && cacheAdmin.enabled()
                            && onCacheCleared != null) {
                        onCacheCleared.run();
                        pollCacheSizeWhileRebuilding();
                    }
                }));
    }

    /**
     * The clear empties the file and the catalogue rebuild writes it back; keep the size row
     * current for a bounded window instead of making the user leave and re-enter Settings.
     */
    private void pollCacheSizeWhileRebuilding() {
        if (cacheSizePoll != null) {
            cacheSizePoll.stop();
        }
        cacheSizePoll = new Timeline(new KeyFrame(Duration.seconds(1), event -> {
            if (!cacheAvailable() || cacheDetail.getScene() == null) {
                cacheSizePoll.stop();
                return;
            }
            updateCacheRow();
        }));
        cacheSizePoll.setCycleCount(120);
        cacheSizePoll.play();
    }

    private boolean cacheAvailable() {
        return cacheAdmin != null && cacheAdmin.available();
    }

    /** Size is three stat calls, safe on the FX thread; the clear itself runs on the executor. */
    private void updateCacheRow() {
        if (!cacheAvailable()) {
            cacheDetail.setText(i18n.t("settings.cache.unavailable"));
            cacheClearButton.setDisable(true);
            return;
        }
        cacheClearButton.setDisable(false);
        if (cacheFailed) {
            cacheDetail.setText(i18n.t("settings.cache.failed"));
        } else {
            cacheDetail.setText(i18n.t("settings.cache.size",
                    ByteSizes.formatCompact(cacheAdmin.sizeBytes())));
        }
    }

    /**
     * One row, no badge: a positive count shows the localized marked phrase, zero shows the empty
     * lead, and {@link AppState#UNKNOWN_TOTAL} hides the phrase entirely. Never writes state and
     * never runs MacPorts.
     */
    private void updateMyAppsState() {
        int total = state.requestedTotal().get();
        boolean unknown = total == AppState.UNKNOWN_TOTAL;
        myAppsLabel.setVisible(!unknown);
        myAppsLabel.setManaged(!unknown);
        if (unknown) {
            myAppsSub.setText(i18n.t("settings.myApps.sub"));
            return;
        }
        if (total == 0) {
            myAppsLabel.setText(i18n.t("settings.myApps.emptyLead"));
            myAppsSub.setText(i18n.t("settings.myApps.emptySub"));
            return;
        }
        myAppsLabel.setText(i18n.t(total == 1
                ? "settings.myApps.count.one"
                : "settings.myApps.count.other", total));
        myAppsSub.setText(i18n.t("settings.myApps.sub"));
    }

    @Override
    public void close() {
        i18n.locale().removeListener(localeListener);
        state.requestedTotal().removeListener(requestedTotalListener);
        state.indexStamp().removeListener(indexListener);
        updateModeGroup.selectedToggleProperty().removeListener(updateModeListener);
    }
}
