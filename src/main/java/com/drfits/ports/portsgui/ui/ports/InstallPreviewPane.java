package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.BuildCost;
import com.drfits.ports.portsgui.core.BuildCostAnalyzer;
import com.drfits.ports.portsgui.core.InstallCompatibility;
import com.drfits.ports.portsgui.core.InstallEnvironment;
import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.OsPlatform;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortVariant;
import com.drfits.ports.portsgui.core.PortVariantsParser;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.Icons;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Reusable install-preview pane for the Search view. It owns a pinned head with the back/close
 * dismissal, the scroll body and the pinned action bar; the controller owns loading and the
 * privileged install. Wrapping labels bind to the pane width, never to a fixed content width.
 */
public final class InstallPreviewPane extends VBox {

    /** Callbacks into the search controller; the pane never touches the gateway directly. */
    public interface Actions {

        void openUrl(String url);

        /** Explicit install with the selected variants; called only from the primary button. */
        void install(String name, String version, List<String> added, List<String> removed,
                     List<String> selection);

        /** Closes the preview and drops the selection. */
        void cancel();

        /** Hides the preview but keeps the row selected; used by Back and Close. */
        void dismissPreview();

        /** Navigates to the Installed route and selects the named port. */
        void showInstalled(String portName);
    }

    private static final int MAX_ROWS = 100;
    /** Scrollbar gutter (9 px) plus leading 16 px and trailing 18 px body insets. */
    private static final double BODY_INSET = 43;
    /** Pinned head has no scrollbar: leading 0, trailing 18 px. */
    private static final double HEAD_INSET = 18;

    private final Actions actions;
    private final ObservableBooleanValue busy;
    private final I18n i18n;
    private final InstallEnvironment environment;
    private final OsPlatform platform;

    private final HBox head = new HBox(8);
    private final ScrollPane scroll = new ScrollPane();
    private final VBox content = new VBox(10);
    private final HBox actionBar = new HBox(8);
    private final Map<String, CheckBox> variantChecks = new LinkedHashMap<>();

    private Mode mode = Mode.EMPTY;
    private InstallPreview preview = InstallPreview.empty("");
    private Set<String> installedNames = Set.of();
    private Set<String> baseline = Set.of();
    private Set<String> defaults = Set.of();
    private String errorMessage = "";
    private boolean compact;
    private VBox buildBanner;
    private Label buildBadge;
    private Label buildExplanation;

    private enum Mode {
        EMPTY,
        LOADING,
        ERROR,
        CONTENT
    }

    public InstallPreviewPane(Actions actions, ObservableBooleanValue busy, I18n i18n) {
        this(actions, busy, i18n, InstallEnvironment.capture(), OsPlatform.detect());
    }

    /** Test seam: fixed host facts keep the banner independent from the CI machine. */
    public InstallPreviewPane(Actions actions, ObservableBooleanValue busy, I18n i18n,
                              InstallEnvironment environment, OsPlatform platform) {
        this.actions = Objects.requireNonNull(actions, "actions");
        this.busy = Objects.requireNonNull(busy, "busy");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.environment = environment == null ? InstallEnvironment.capture() : environment;
        this.platform = platform == null ? OsPlatform.detect() : platform;
        setId("installPreview");
        getStyleClass().add("install-preview");
        setSpacing(0);

        head.setId("installPreviewHead");
        head.getStyleClass().add("preview-head");
        head.setAlignment(Pos.TOP_LEFT);
        head.setFillHeight(false);

        content.setId("installPreviewBody");
        content.getStyleClass().add("inspector-body");
        scroll.setId("installPreviewScroll");
        scroll.getStyleClass().add("inspector");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setContent(content);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        actionBar.setId("installPreviewActions");
        actionBar.getStyleClass().add("preview-actionbar");
        actionBar.setAlignment(Pos.CENTER_LEFT);
        getChildren().setAll(head, scroll, actionBar);
    }

    public void showLoading(String name) {
        mode = Mode.LOADING;
        this.preview = InstallPreview.empty(name);
        this.errorMessage = "";
        clearVariants();
        rebuildHead();
        content.getChildren().setAll(muted(i18n.t("inspector.loading")));
        actionBar.getChildren().clear();
        scroll.setVvalue(0);
    }

    public void showError(String name, String message) {
        mode = Mode.ERROR;
        this.preview = InstallPreview.empty(name);
        this.errorMessage = message == null ? "" : message;
        clearVariants();
        rebuildHead();
        Label title = sectionTitle(i18n.t("inspector.error"));
        Label detail = new Label(errorMessage.isBlank() ? i18n.t("inspector.error") : errorMessage);
        detail.setId("installPreviewError");
        fitToPane(detail);
        detail.getStyleClass().add("inspector-error");
        content.getChildren().setAll(title, detail);
        actionBar.getChildren().clear();
        scroll.setVvalue(0);
    }

    /** Shows one loaded preview; called on the FX thread only. */
    public void show(InstallPreview loaded, Set<String> installedNames) {
        this.preview = loaded == null ? InstallPreview.empty("") : loaded;
        this.installedNames = installedNames == null ? Set.of() : Set.copyOf(installedNames);
        this.mode = Mode.CONTENT;
        this.errorMessage = "";
        rebuild();
        scroll.setVvalue(0);
    }

    public void clear() {
        mode = Mode.EMPTY;
        preview = InstallPreview.empty("");
        errorMessage = "";
        installedNames = Set.of();
        baseline = Set.of();
        defaults = Set.of();
        clearVariants();
        head.getChildren().clear();
        content.getChildren().clear();
        actionBar.getChildren().clear();
    }

    /** Rebuilds every app-owned string from the cached preview; no gateway call. */
    public void retranslate() {
        switch (mode) {
            case LOADING -> showLoading(preview.name());
            case ERROR -> showError(preview.name(), errorMessage);
            case CONTENT -> rebuild();
            case EMPTY -> {
                // Nothing to rebuild.
            }
        }
    }

    private void rebuild() {
        clearVariants();
        rebuildHead();
        content.getChildren().clear();
        actionBar.getChildren().clear();

        List<Node> sections = new ArrayList<>(5);
        sections.add(buildStateLine());
        sections.add(buildDescription());
        if (!preview.info().homepage().isBlank()) {
            sections.add(homepageLink(preview.info().homepage()));
        }
        sections.add(buildPackageDetails());
        Node banner = buildBannerSection();
        if (banner != null) {
            sections.add(banner);
        }
        sections.add(buildVariantsSection());
        sections.add(buildInstallNote());
        content.getChildren().setAll(sections);
        buildActionBar();
    }

    /** Pinned head: compact Back, title/version and the icon-only Close (prototype :977-989). */
    private void rebuildHead() {
        Button back = new Button(i18n.t("installPreview.back"));
        back.setId("installPreviewBack");
        back.setMnemonicParsing(false);
        back.getStyleClass().add("preview-back");
        back.setGraphic(Icons.of(Feather.CHEVRON_LEFT));
        back.setAccessibleText(i18n.t("installPreview.back"));
        back.setOnAction(event -> actions.dismissPreview());

        Label name = new Label(preview.name());
        name.setId("installPreviewName");
        name.getStyleClass().add("inspector-name");
        name.setWrapText(true);
        fitHeaderToPane(name);
        HBox.setHgrow(name, Priority.ALWAYS);

        Label version = new Label(preview.version());
        version.setId("installPreviewVersion");
        version.getStyleClass().add("preview-version");
        version.setWrapText(false);
        version.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        version.setMinWidth(0);
        fitHeaderToPane(version);
        boolean versionPresent = !preview.version().isBlank();
        version.setVisible(versionPresent);
        version.setManaged(versionPresent);

        // A plain content-sized mono line, never a fill-width capsule (prototype :374, :984).
        HBox versionRow = new HBox(version);
        versionRow.setAlignment(Pos.CENTER_LEFT);
        versionRow.setFillHeight(false);
        VBox title = new VBox(1, name, versionRow);
        title.setMinWidth(0);
        HBox.setHgrow(title, Priority.ALWAYS);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button close = new Button();
        close.setId("installPreviewClose");
        close.setMnemonicParsing(false);
        close.getStyleClass().add("preview-close");
        close.setGraphic(Icons.of(Feather.X));
        Icons.accessible(close, i18n.t("dialog.close"));
        close.setTooltip(new Tooltip(i18n.t("dialog.close")));
        close.setOnAction(event -> actions.dismissPreview());

        back.setVisible(compact);
        back.setManaged(compact);
        close.setVisible(!compact);
        close.setManaged(!compact);
        head.getChildren().setAll(back, title, spacer, close);
    }

    /** Compact keeps Back and drops Close; wide is the reverse. */
    public void setCompact(boolean compact) {
        this.compact = compact;
        Node back = head.lookup("#installPreviewBack");
        if (back != null) {
            back.setVisible(compact);
            back.setManaged(compact);
        }
        Node close = head.lookup("#installPreviewClose");
        if (close != null) {
            close.setVisible(!compact);
            close.setManaged(!compact);
        }
    }

    private Region buildStateLine() {
        HBox line = new HBox(9, new Label());
        line.setId("installPreviewStateLine");
        line.getStyleClass().add("preview-state-line");
        line.setAlignment(Pos.BASELINE_LEFT);
        Label status = plain(new Label(i18n.t(preview.installed()
                ? "search.installed"
                : "installPreview.notInstalled")));
        status.setId("installPreviewStatus");
        status.getStyleClass().add("preview-state");
        line.getChildren().setAll(status);
        if (!preview.categories().isEmpty()) {
            Label category = new Label(preview.categories().get(0));
            category.setId("installPreviewCategory");
            category.getStyleClass().add("preview-state-category");
            line.getChildren().add(category);
        }
        return line;
    }

    private Label buildDescription() {
        Label description = new Label(preview.info().displayDescription().isBlank()
                ? i18n.t("inspector.noDescription")
                : preview.info().displayDescription());
        description.setId("installPreviewDescription");
        description.getStyleClass().add("port-description");
        fitToPane(description);
        return description;
    }

    private Hyperlink homepageLink(String url) {
        Hyperlink link = new Hyperlink(url);
        link.setId("installPreviewHomepage");
        fitToPane(link);
        link.getStyleClass().add("preview-link");
        link.setOnAction(event -> {
            if (isWebUrl(url)) {
                actions.openUrl(url);
            }
        });
        return link;
    }

    private VBox buildBannerSection() {
        buildBanner = new VBox(3);
        buildBanner.setId("installPreviewBuildBanner");
        buildBanner.getStyleClass().add("build-banner");

        Label system = plain(new Label(i18n.t("installPreview.system",
                valueOrDash(environment.osVersion()), valueOrDash(environment.arch()))));
        system.setId("installPreviewSystem");
        system.getStyleClass().add("muted");
        fitToPane(system);

        InstallCompatibility compatibility =
                InstallCompatibility.analyze(preview.platforms(), platform);
        HBox hostRow = new HBox(6, system);
        hostRow.setAlignment(Pos.CENTER_LEFT);
        if (compatibility.known()) {
            Label chip = plain(new Label(i18n.t(compatibility.compatible()
                    ? "installPreview.compatible"
                    : "installPreview.incompatible")));
            chip.setId("installPreviewCompatibility");
            chip.getStyleClass().addAll("badge", "compat-chip",
                    compatibility.compatible() ? "compat-ok" : "compat-bad");
            hostRow.getChildren().add(chip);
        }

        buildBanner.getChildren().add(hostRow);
        if (!preview.installed()) {
            buildBadge = plain(new Label());
            buildBadge.setId("installPreviewBuildBadge");
            buildBadge.getStyleClass().add("build-badge");
            fitToPane(buildBadge);
            buildExplanation = plain(new Label());
            buildExplanation.setId("installPreviewBuildExplanation");
            fitToPane(buildExplanation);
            buildBanner.getChildren().addAll(buildBadge, buildExplanation);
            recomputeBanner();
        } else {
            buildBadge = null;
            buildExplanation = null;
            buildBanner.getStyleClass().add("build-banner-fast");
        }
        return buildBanner;
    }

    /** Re-evaluates the binary/source estimate after a variant checkbox changes. */
    private void recomputeBanner() {
        if (buildBadge == null || buildExplanation == null) {
            return;
        }
        BuildCost cost = BuildCostAnalyzer.analyze(preview.dependencies(), installedNames,
                new LinkedHashSet<>(checkedVariants()), defaults);
        Messages messages = i18n.messages();
        buildBadge.setText(cost.heavy()
                ? messages.t("build.heavy")
                : messages.t("build.fast"));
        String explanation = cost.explanation(messages);
        explanation = cost.heavy()
                ? explanation + " " + messages.t("build.requiresXcode")
                : explanation + " " + messages.t("build.binaryTime");
        buildExplanation.setText(explanation);
        buildBanner.getStyleClass().setAll("build-banner",
                cost.heavy() ? "build-banner-heavy" : "build-banner-fast");
    }

    private VBox buildPackageDetails() {
        VBox rows = new VBox(4);
        rows.setId("installPreviewPackageDetails");
        rows.getChildren().add(sectionTitle(i18n.t("installPreview.packageDetails")));
        Label latest = new Label(valueOrDash(preview.version()));
        latest.setId("installPreviewLatest");
        latest.getStyleClass().add("preview-mono");
        latest.setWrapText(false);
        latest.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        fitWidthToPane(latest);
        rows.getChildren().add(metaRow(i18n.t("installPreview.latest"), latest));
        rows.getChildren().add(metaRow(i18n.t("installPreview.maintainers"),
                preview.maintainers().isEmpty()
                        ? "–"
                        : String.join(", ", preview.maintainers()),
                "installPreviewMaintainers"));
        rows.getChildren().add(metaRow(i18n.t("search.license"),
                valueOrDash(preview.info().license()), "installPreviewLicense"));
        rows.getChildren().add(metaRow(i18n.t("installPreview.installSize"),
                preview.installSize().isBlank()
                        ? i18n.t("installPreview.unknownSize")
                        : preview.installSize(),
                "installPreviewSize"));
        rows.getChildren().add(metaRow(i18n.t("installPreview.categories"),
                preview.categories().isEmpty()
                        ? "–"
                        : String.join(", ", preview.categories()),
                "installPreviewCategories"));
        return rows;
    }

    private Region metaRow(String caption, String value, String id) {
        Label val = new Label(value);
        val.setId(id);
        fitToPane(val);
        return metaRow(caption, val);
    }

    private Region metaRow(String caption, Label value) {
        Label key = plain(new Label(caption));
        key.getStyleClass().add("muted");
        key.setMinWidth(Region.USE_PREF_SIZE);
        HBox.setHgrow(value, Priority.ALWAYS);
        HBox row = new HBox(8, key, value);
        row.setAlignment(Pos.TOP_LEFT);
        row.getStyleClass().add("preview-meta-row");
        return row;
    }

    private VBox buildVariantsSection() {
        VBox box = new VBox(6);
        box.setId("installPreviewVariants");
        List<PortVariant> variants = preview.variants();
        defaults = defaultsOf(variants);
        baseline = preview.installed() ? installedVariants() : defaults;
        if (variants.isEmpty()) {
            box.getChildren().add(sectionTitle(i18n.t("installPreview.variantsTitle")));
            box.getChildren().add(muted(i18n.t("inspector.noVariants")));
            return box;
        }
        Label title = sectionTitle(i18n.t("installPreview.variantsTitle")
                + " · " + i18n.t("installPreview.available", variants.size()));
        box.getChildren().add(title);
        int shown = 0;
        for (PortVariant variant : variants) {
            if (shown >= MAX_ROWS) {
                break;
            }
            box.getChildren().add(variantItem(variant));
            shown++;
        }
        if (variants.size() > shown) {
            box.getChildren().add(muted(i18n.t("inspector.more", variants.size() - shown)));
        }
        return box;
    }

    private Region variantItem(PortVariant variant) {
        CheckBox check = plain(new CheckBox(variant.name()));
        check.setId("installPreviewVariant-" + slug(variant.name()));
        check.setSelected(baseline.contains(variant.name()));
        check.setDisable(preview.installed());
        check.selectedProperty().addListener((obs, old, value) -> recomputeBanner());
        variantChecks.put(variant.name(), check);

        HBox line = new HBox(6, check);
        line.setAlignment(Pos.CENTER_LEFT);
        if (!variant.defaultVariant()) {
            Label source = plain(new Label(i18n.t("inspector.sourceBuild")));
            source.getStyleClass().add("source-badge");
            line.getChildren().add(source);
        }

        VBox item = new VBox(2, line);
        i18n.hints().hint(preview.name(), variant.name()).ifPresent(hint -> {
            Label hintLabel = new Label(hint);
            hintLabel.getStyleClass().add("variant-hint");
            fitToPane(hintLabel);
            item.getChildren().add(hintLabel);
        });
        if (!variant.description().isBlank()) {
            Label description = new Label(variant.description());
            description.getStyleClass().add("variant-description");
            fitToPane(description);
            item.getChildren().add(description);
        }
        return item;
    }

    private Label buildInstallNote() {
        Label note = new Label(i18n.t("installPreview.installNote"));
        note.setId("installPreviewInstallNote");
        note.getStyleClass().add("install-note");
        fitToPane(note);
        return note;
    }

    private void buildActionBar() {
        if (preview.installed()) {
            Label hint = actionHint(i18n.t("installPreview.installed",
                    valueOrDash(preview.installedVersion())), "installPreviewInstalledHint");
            Button show = plain(new Button(i18n.t("installPreview.showInstalled")));
            show.setId("installPreviewShowInstalled");
            show.setMnemonicParsing(false);
            show.setMinWidth(Region.USE_PREF_SIZE);
            show.setOnAction(event -> actions.showInstalled(preview.name()));
            actionBar.getChildren().setAll(hint, show);
            return;
        }
        Label hint = actionHint(i18n.t("installPreview.privileged"),
                "installPreviewPrivilegedHint");
        Button cancel = plain(new Button(i18n.t("dialog.cancel")));
        cancel.setId("installPreviewCancel");
        cancel.setMnemonicParsing(false);
        cancel.setMinWidth(Region.USE_PREF_SIZE);
        cancel.setOnAction(event -> actions.cancel());
        Button install = plain(new Button(i18n.t("inspector.install")));
        install.setId("installPreviewInstall");
        install.setMnemonicParsing(false);
        install.getStyleClass().add("accent");
        install.setMinWidth(Region.USE_PREF_SIZE);
        install.disableProperty().bind(busy);
        install.setOnAction(event -> actions.install(preview.name(), preview.version(),
                checkedVariants(), removedDefaults(), checkedVariants()));
        actionBar.getChildren().setAll(hint, cancel, install);
    }

    /** The hint shrinks or wraps first; the action verb keeps its preferred width. */
    private Label actionHint(String text, String id) {
        Label hint = plain(new Label(text));
        hint.setId(id);
        hint.getStyleClass().add("action-hint");
        hint.setMinWidth(0);
        hint.setMaxWidth(Double.MAX_VALUE);
        hint.setWrapText(true);
        HBox.setHgrow(hint, Priority.ALWAYS);
        return hint;
    }

    /** Selected variants in display order; every one becomes a {@code +variant} argument. */
    private List<String> checkedVariants() {
        Set<String> checked = new LinkedHashSet<>();
        variantChecks.forEach((name, check) -> {
            if (check.isSelected()) {
                checked.add(name);
            }
        });
        return List.copyOf(checked);
    }

    /** Default variants the user cleared; each becomes a {@code -variant} argument. */
    private List<String> removedDefaults() {
        if (preview.installed()) {
            return List.of();
        }
        List<String> removed = new ArrayList<>();
        for (String name : defaults) {
            CheckBox check = variantChecks.get(name);
            if (check != null && !check.isSelected()) {
                removed.add(name);
            }
        }
        return List.copyOf(removed);
    }

    private Set<String> installedVariants() {
        PortEntry active = preview.activeEntry();
        return active == null ? Set.of()
                : PortVariantsParser.parseInstalledVariants(active.variants());
    }

    private void clearVariants() {
        variantChecks.clear();
        baseline = Set.of();
        defaults = Set.of();
    }

    /** Wrap plus a live width binding: the label never reaches the scrollbar or the pane edge. */
    private void fitToPane(Labeled labeled) {
        labeled.setWrapText(true);
        labeled.maxWidthProperty().bind(widthProperty().subtract(BODY_INSET));
    }

    /** Width only: keeps the label single-line and lets its own overrun policy ellipsize. */
    private void fitWidthToPane(Labeled labeled) {
        labeled.maxWidthProperty().bind(widthProperty().subtract(BODY_INSET));
    }

    private void fitHeaderToPane(Labeled labeled) {
        labeled.maxWidthProperty().bind(widthProperty().subtract(HEAD_INSET));
    }

    private static Set<String> defaultsOf(List<PortVariant> variants) {
        Set<String> values = new LinkedHashSet<>();
        for (PortVariant variant : variants) {
            if (variant.defaultVariant()) {
                values.add(variant.name());
            }
        }
        return Set.copyOf(values);
    }

    private static String valueOrDash(String value) {
        return value == null || value.isBlank() ? "–" : value.strip();
    }

    private static String slug(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            out.append(Character.isLetterOrDigit(c) ? c : '-');
        }
        return out.toString();
    }

    /** Mnemonic parsing must stay off: versions and variant names can contain {@code _}. */
    private static <T extends Labeled> T plain(T labeled) {
        labeled.setMnemonicParsing(false);
        return labeled;
    }

    private Label sectionTitle(String text) {
        Label title = plain(new Label(text));
        title.getStyleClass().add("inspector-section-title");
        fitToPane(title);
        return title;
    }

    private Label muted(String text) {
        Label label = plain(new Label(text));
        label.getStyleClass().add("muted");
        fitToPane(label);
        return label;
    }

    private static boolean isWebUrl(String url) {
        if (url == null) {
            return false;
        }
        String value = url.strip().toLowerCase(java.util.Locale.ROOT);
        return value.startsWith("http://") || value.startsWith("https://");
    }
}
