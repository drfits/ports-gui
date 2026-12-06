package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.core.ByteSizes;
import com.drfits.ports.portsgui.core.CleanPreviewText;
import com.drfits.ports.portsgui.core.CleanSelection;
import com.drfits.ports.portsgui.core.DiskUsage;
import com.drfits.ports.portsgui.core.InactiveBuild;
import com.drfits.ports.portsgui.core.OrphanLeaves;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.Icons;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * Modal Clean confirmation (#82, redesigned in #115) inside the shared #88 shell: one
 * {@code Reclaimable} scan total, a partial-scan warning under it, and three flat sections whose
 * checkbox owns the title – inactive builds with per-archive rows, distfiles with one path line,
 * and unused leaf dependencies as a single plain list. Data comes from the #12 {@link DiskUsage}
 * snapshot and one #45 leaves read; nothing is removed until confirm. The accent button carries the
 * checked amount, while the summary keeps the scan total. FX thread only.
 */
public final class CleanConfirmationDialog {

    private static final double PREVIEW_WIDTH = 520;
    /**
     * Text column inside a card at the sheet's pref width (520 content − 24 card padding = 496;
     * the indent's 23 px stay with the label). Pinning it keeps the pref height equal to the
     * wrapped layout, so the fixed body never clips a wrapped explainer.
     */
    private static final double PREVIEW_TEXT_WIDTH = 498;
    /**
     * Reserved leaves detail slot, identical in loading, preview and expanded states: the three-row
     * 42 px box, the 15 px disclosure row and the 16 px count line stack to 73 px. The prototype
     * order needs one more row than the old 60 px slot could hold; growing it keeps the card and
     * Reclaim still while avoiding a clipped "Show Less".
     */
    private static final double LEAVES_DETAIL_HEIGHT = 73;
    /** Visible leaf names inline; the disclosure opens every retained row in the three-row box. */
    private static final int MAX_LEAF_NAMES = 7;
    /** Characters of one 11 px mono line in the 467 px list column (measured ≈70, kept 10 % under). */
    private static final int LEAF_LINE_CHARS = 60;
    /** Lines the inline preview holds; it drops names instead of wrapping past this. */
    private static final int MAX_LEAF_LINES = 2;
    private static final String LEAF_SEPARATOR = " · ";
    /** Visible archive rows; the rest live in the same four-row box behind the disclosure. */
    private static final int MAX_BUILD_ROWS = 4;
    /** Four 14 px rows plus three 2 px gaps, so the fourth row is fully visible. */
    private static final double BUILD_BOX_VIEWPORT = 66;
    /** Three 14 px mono rows, the prototype's {@code .plist-rows} box. */
    private static final double LEAF_BOX_VIEWPORT = 53;

    private final ModalRelay modals;
    private final PortsGateway gateway;
    private final DiskUsage usage;
    private final Set<String> installedNames;
    private final Set<String> requestedNames;
    private final boolean requestedKnown;
    private final I18n i18n;

    private final ModalShell shell;
    private final VBox buildRows = new VBox(2);
    private final ScrollPane buildScroll = new ScrollPane();
    private final Button buildsDisclosure = new Button();
    private final CheckBox buildsToggle = new CheckBox();
    private final CheckBox distfilesToggle = new CheckBox();
    private final Label leavesStatus = new Label();
    private final HBox leavesStatusRow = new HBox(8);
    private final VBox leavesCard = new VBox(4);
    private final VBox leavesDetail = new VBox();
    private final CheckBox leavesToggle = new CheckBox();
    private final ProgressIndicator leavesSpinner = new ProgressIndicator();
    private final Label leavesSize = new Label();
    private final Label leavesList = new Label();
    private final ScrollPane leavesScroll = new ScrollPane();
    private final VBox leavesRows = new VBox();
    private final VBox leavesMeta = new VBox();
    private final Button leavesDisclosure = new Button();
    private final Label leavesCount = new Label();
    private final Label buildsCount = new Label();
    private final Label summaryTotal = new Label();
    private Button confirmButton;
    private long leavesBytes;
    private Consumer<Selection> onResult;
    private boolean buildsExpanded;
    private boolean leavesExpanded;
    private boolean confirmed;

    /**
     * Confirm decision: {@code confirmed=false} for Cancel, Escape or backdrop.
     * {@code reclaim} covers both reclaim cards because {@code port -N reclaim} is atomic;
     * {@code uninstallLeaves} follows it only when the leaf card is checked.
     */
    public record Selection(boolean confirmed, boolean reclaim, boolean uninstallLeaves) {
    }

    public CleanConfirmationDialog(ModalRelay modals, DiskUsage usage, PortsGateway gateway,
                                   Set<String> installedNames, Set<String> requestedNames,
                                   boolean requestedKnown, I18n i18n) {
        this.modals = Objects.requireNonNull(modals, "modals");
        this.usage = Objects.requireNonNull(usage, "usage");
        this.gateway = Objects.requireNonNull(gateway, "gateway");
        this.installedNames = installedNames == null ? Set.of() : installedNames;
        this.requestedNames = requestedNames == null ? Set.of() : requestedNames;
        this.requestedKnown = requestedKnown;
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.shell = buildShell();
    }

    /**
     * Mounts the dialog and delivers exactly one {@link Selection} when it closes. A missing modal
     * host (single-view fixture) leaves the dialog unshown and never calls back.
     */
    public void show(Consumer<Selection> result) {
        onResult = result;
        shell.onClose(() -> {
            Consumer<Selection> sink = onResult;
            onResult = null;
            Selection selection = new Selection(confirmed, currentSelection().reclaim(),
                    leavesToggle.isSelected());
            if (sink != null) {
                sink.accept(selection);
            }
        });
        if (!modals.show(shell)) {
            return;
        }
        if (requestedKnown) {
            loadLeaves();
        }
    }

    private ModalShell buildShell() {
        buildLeavesCard();

        VBox root = new VBox(6, summary(), buildsCard(), distfilesCard(), leavesCard);
        root.setId("cleanPreview");
        root.setPrefWidth(PREVIEW_WIDTH);

        ModalShell built = new ModalShell("cleanModal", i18n.t("dialog.clean.title"));
        built.subtitle(i18n.t("dialog.clean.subtitle") + "\n"
                + i18n.t("dialog.clean.summaryNote"));
        built.content(root);
        built.footerLeading(privilegesNote());
        built.actions(List.of(
                ModalShell.Action.secondary("cleanCancel", i18n.t("dialog.cancel"),
                        () -> finish(false), true),
                ModalShell.Action.primary("cleanReclaim", reclaimLabel(), () -> finish(true))));
        built.initialFocus(built.lookup("#cleanCancel"));
        confirmButton = (Button) Objects.requireNonNull(built.lookup("#cleanReclaim"),
                "cleanReclaim");
        buildsToggle.selectedProperty().addListener((obs, old, value) -> refreshTotal());
        distfilesToggle.selectedProperty().addListener((obs, old, value) -> refreshTotal());
        leavesToggle.selectedProperty().addListener((obs, old, value) -> refreshTotal());
        refreshTotal();
        return built;
    }

    /** Footer note with the lock glyph, at the leading edge next to Cancel/Reclaim. */
    private Region privilegesNote() {
        Label note = new Label(i18n.t("dialog.clean.privileges"));
        note.setId("cleanPrivileges");
        note.setWrapText(false);
        note.getStyleClass().addAll("clean-foot-note", "muted");
        Node lock = Icons.of(Feather.LOCK);
        lock.setId("cleanPrivilegesIcon");
        note.setGraphic(lock);
        note.setGraphicTextGap(5);
        return note;
    }

    /** The pending action for the current checkbox state; one source for total and command. */
    private CleanSelection currentSelection() {
        return new CleanSelection(buildsToggle.isSelected(), distfilesToggle.isSelected(),
                leavesToggle.isSelected());
    }

    /** The scan total the summary shows: reclaimable bytes plus the known leaf bytes (D-4). */
    private long scanTotalBytes() {
        return usage.reclaimableBytes() + leavesBytes;
    }

    /** The only place the partial-scan {@code ≥} prefix is applied (D-5). */
    private String amount(long bytes) {
        String compact = ByteSizes.formatCompact(bytes);
        return usage.complete() ? compact : i18n.t("dialog.clean.atLeast", compact);
    }

    /** Bare {@code Reclaim} when nothing is checked, otherwise the checked amount (FR-5). */
    private String reclaimLabel() {
        CleanSelection selection = currentSelection();
        if (!selection.anySelected()) {
            return i18n.t("dialog.clean.reclaimBare");
        }
        long total = selection.totalBytes(usage.inactiveArchiveBytes(), usage.distfilesBytes(),
                leavesBytes);
        return i18n.t("dialog.clean.reclaim", amount(total));
    }

    /**
     * Recalculates the summary from the scan total and the confirm label from the selection
     * (in-memory sizes only, never a rescan), and disables confirm when nothing is checked.
     */
    private void refreshTotal() {
        summaryTotal.setText(amount(scanTotalBytes()));
        confirmButton.setText(reclaimLabel());
        confirmButton.setDisable(!currentSelection().anySelected());
    }

    private VBox summary() {
        Label label = new Label(i18n.t("dialog.clean.summaryLabel"));
        label.setId("cleanSummaryLabel");
        label.getStyleClass().add("clean-total-label");

        summaryTotal.setId("cleanSummaryTotal");
        summaryTotal.getStyleClass().add("clean-total-value");

        Label warning = new Label(i18n.t("dialog.clean.incomplete"));
        warning.setId("cleanIncomplete");
        warning.setWrapText(true);
        warning.getStyleClass().add("clean-warning");
        Node icon = Icons.of(Feather.ALERT_TRIANGLE);
        icon.setId("cleanIncompleteIcon");
        warning.setGraphic(icon);
        warning.setVisible(!usage.complete());
        warning.setManaged(!usage.complete());
        VBox.setMargin(warning, new Insets(4, 0, 0, 0));

        VBox box = new VBox(2, label, summaryTotal, warning);
        box.setId("cleanSummary");
        box.getStyleClass().add("clean-summary");
        return box;
    }

    private VBox buildsCard() {
        int detected = usage.inactiveBuildCount();
        boolean hasBuilds = detected > 0 || !usage.inactiveBuilds().isEmpty();
        buildsToggle.setId("cleanBuildsToggle");
        buildsToggle.setText(i18n.t("dialog.clean.buildsHeader"));
        buildsToggle.setMnemonicParsing(false);
        buildsToggle.getStyleClass().add("clean-card-toggle");
        buildsToggle.setSelected(hasBuilds);
        buildsToggle.setDisable(!hasBuilds);

        buildsCount.setId("cleanBuildsCount");
        buildsCount.setText(String.valueOf(detected));
        buildsCount.getStyleClass().addAll("clean-card-count", "mono");

        Label size = new Label(amount(usage.inactiveArchiveBytes()));
        size.setId("cleanBuildsSize");
        size.getStyleClass().addAll("clean-card-size", "mono");

        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);

        HBox head = new HBox(9, buildsToggle, buildsCount, grow, size);
        head.setId("cleanBuildsHead");
        head.setAlignment(Pos.TOP_LEFT);
        head.getStyleClass().add("clean-card-head");

        Label explain = new Label(i18n.t("dialog.clean.buildsExplain"));
        explain.setId("cleanBuildsExplain");
        explain.setWrapText(true);
        explain.setPrefWidth(PREVIEW_TEXT_WIDTH);
        explain.getStyleClass().add("clean-card-explain");

        buildRows.setId("cleanBuildRows");
        buildRows.getStyleClass().add("clean-items");
        for (int i = 0; i < usage.inactiveBuilds().size(); i++) {
            buildRows.getChildren().add(buildRow(usage.inactiveBuilds().get(i), i));
        }

        styleListBox(buildScroll, "cleanBuildScroll", "clean-build-box", BUILD_BOX_VIEWPORT);
        buildScroll.setContent(buildRows);
        buildScroll.setVisible(hasBuilds);
        buildScroll.setManaged(hasBuilds);

        buildsDisclosure.setId("cleanBuildsDisclosure");
        buildsDisclosure.setMnemonicParsing(false);
        buildsDisclosure.getStyleClass().add("clean-disclosure");
        buildsDisclosure.setVisible(detected > MAX_BUILD_ROWS);
        buildsDisclosure.setManaged(hasBuilds);
        buildsDisclosure.setOnAction(event -> setBuildsExpanded(!buildsExpanded));
        fireOnEnter(buildsDisclosure);
        setBuildsExpanded(false);

        Label empty = new Label(i18n.t("dialog.clean.buildsEmpty"));
        empty.setId("cleanBuildsEmpty");
        empty.setWrapText(true);
        empty.getStyleClass().add("clean-card-explain");
        empty.setVisible(!hasBuilds);
        empty.setManaged(!hasBuilds);

        VBox card = new VBox(4, head, explain, buildScroll, buildsDisclosure, empty);
        card.setId("cleanBuildsCard");
        card.getStyleClass().add("clean-card");
        wireCard(card, buildsToggle);
        return card;
    }

    /** Shared bounds for the two disclosure lists: each box owns a bounded viewport. */
    private static void styleListBox(ScrollPane box, String id, String styleClass,
                                     double viewportHeight) {
        box.setId(id);
        box.getStyleClass().addAll("clean-list-box", styleClass);
        box.setFitToWidth(true);
        box.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        box.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        box.setPrefViewportHeight(viewportHeight);
        box.setFocusTraversable(false);
    }

    /** Shows the first four rows, or every row inside the same four-row box when expanded. */
    private void setBuildsExpanded(boolean expanded) {
        buildsExpanded = expanded;
        int shown = expanded
                ? buildRows.getChildren().size()
                : Math.min(buildRows.getChildren().size(), MAX_BUILD_ROWS);
        for (int i = 0; i < buildRows.getChildren().size(); i++) {
            buildRows.getChildren().get(i).setManaged(i < shown);
            buildRows.getChildren().get(i).setVisible(i < shown);
        }
        buildsDisclosure.setText(expanded
                ? i18n.t("dialog.clean.showLess")
                : i18n.t("dialog.clean.showAllBuilds", usage.inactiveBuildCount()));
        if (!expanded) {
            buildScroll.setVvalue(0);
        }
    }

    private HBox buildRow(InactiveBuild build, int index) {
        Label name = new Label(CleanPreviewText.buildRowName(build, i18n.messages()));
        name.setId("cleanBuildRow-" + index);
        name.setMaxWidth(Double.MAX_VALUE);
        name.getStyleClass().addAll("clean-item-name", "mono");
        HBox.setHgrow(name, Priority.ALWAYS);

        Label size = new Label(CleanPreviewText.buildRowSize(build));
        size.setId("cleanBuildSize-" + index);
        size.getStyleClass().addAll("clean-item-size", "mono");

        HBox row = new HBox(8, name, size);
        row.setId("cleanBuildItem-" + index);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("clean-item-row");
        return row;
    }

    private VBox distfilesCard() {
        boolean hasDistfiles = usage.distfilesFileCount() > 0 || usage.distfilesBytes() > 0;
        distfilesToggle.setId("cleanDistfilesToggle");
        distfilesToggle.setText(i18n.t("dialog.clean.distfilesHeader"));
        distfilesToggle.setMnemonicParsing(false);
        distfilesToggle.getStyleClass().add("clean-card-toggle");
        distfilesToggle.setSelected(hasDistfiles);
        distfilesToggle.setDisable(!hasDistfiles);

        Label size = new Label(amount(usage.distfilesBytes()));
        size.setId("cleanDistfilesSize");
        size.getStyleClass().addAll("clean-card-size", "mono");

        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);

        HBox head = new HBox(9, distfilesToggle, grow, size);
        head.setId("cleanDistfilesHead");
        head.setAlignment(Pos.TOP_LEFT);
        head.getStyleClass().add("clean-card-head");

        Label explain = new Label(i18n.t("dialog.clean.distfilesExplain"));
        explain.setId("cleanDistfilesExplain");
        explain.setWrapText(true);
        explain.setPrefWidth(PREVIEW_TEXT_WIDTH);
        explain.getStyleClass().add("clean-card-explain");

        Label path = new Label(CleanPreviewText.distfilesPath(
                usage.distfilesFileCount(), i18n.messages()));
        path.setId("cleanDistfilesPath");
        path.setWrapText(true);
        path.getStyleClass().addAll("clean-card-explain", "mono");
        path.setVisible(hasDistfiles);
        path.setManaged(hasDistfiles);

        Label empty = new Label(i18n.t("dialog.clean.distfilesEmpty"));
        empty.setId("cleanDistfilesEmpty");
        empty.setWrapText(true);
        empty.getStyleClass().add("clean-card-explain");
        empty.setVisible(!hasDistfiles);
        empty.setManaged(!hasDistfiles);

        VBox card = new VBox(4, head, explain, path, empty);
        card.setId("cleanDistfilesCard");
        card.getStyleClass().add("clean-card");
        wireCard(card, distfilesToggle);
        return card;
    }

    private void buildLeavesCard() {
        leavesToggle.setId("cleanLeavesToggle");
        leavesToggle.setText(i18n.t("dialog.clean.leavesHeader"));
        leavesToggle.setMnemonicParsing(false);
        leavesToggle.getStyleClass().add("clean-card-toggle");
        leavesToggle.setSelected(false);
        leavesToggle.setDisable(true);

        leavesSize.setId("cleanLeavesSize");
        leavesSize.getStyleClass().addAll("clean-card-size", "mono");
        leavesSize.setVisible(false);
        leavesSize.setManaged(false);

        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);

        HBox head = new HBox(9, leavesToggle, grow, leavesSize);
        head.setId("cleanLeavesHead");
        head.setAlignment(Pos.TOP_LEFT);
        head.getStyleClass().add("clean-card-head");

        Label explain = new Label(i18n.t("dialog.clean.leavesExplain"));
        explain.setId("cleanLeavesExplain");
        explain.setWrapText(true);
        explain.setPrefWidth(PREVIEW_TEXT_WIDTH);
        explain.getStyleClass().add("clean-card-explain");

        leavesSpinner.setId("cleanLeavesSpinner");
        leavesSpinner.getStyleClass().add("clean-spinner");
        leavesSpinner.setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
        leavesSpinner.setVisible(false);
        leavesSpinner.setManaged(false);

        leavesStatus.setId("cleanLeavesStatus");
        leavesStatus.setWrapText(true);
        leavesStatus.getStyleClass().add("muted");
        leavesStatus.setVisible(false);
        leavesStatus.setManaged(false);

        leavesStatusRow.getStyleClass().add("clean-leaves-status");
        leavesStatusRow.getChildren().addAll(leavesSpinner, leavesStatus);
        leavesStatusRow.setAlignment(Pos.CENTER_LEFT);
        leavesStatusRow.setVisible(false);
        leavesStatusRow.setManaged(false);

        leavesList.setId("cleanLeavesList");
        leavesList.setWrapText(true);
        leavesList.getStyleClass().addAll("clean-list", "mono");
        leavesList.setVisible(false);
        leavesList.setManaged(false);

        leavesRows.setId("cleanLeavesRows");
        leavesRows.getStyleClass().add("clean-leaf-rows");
        styleListBox(leavesScroll, "cleanLeavesScroll", "clean-leaf-box", LEAF_BOX_VIEWPORT);
        leavesScroll.setContent(leavesRows);
        leavesScroll.setVisible(false);
        leavesScroll.setManaged(false);

        leavesCount.setId("cleanLeavesCount");
        leavesCount.setWrapText(true);
        leavesCount.getStyleClass().add("clean-list");
        leavesCount.setVisible(false);
        leavesCount.setManaged(false);

        leavesDisclosure.setId("cleanLeavesDisclosure");
        leavesDisclosure.setMnemonicParsing(false);
        leavesDisclosure.getStyleClass().add("clean-disclosure");
        leavesDisclosure.setVisible(false);
        leavesDisclosure.setManaged(false);
        leavesDisclosure.setOnAction(event -> setLeavesExpanded(!leavesExpanded));
        fireOnEnter(leavesDisclosure);

        leavesMeta.setId("cleanLeavesMeta");
        leavesMeta.setAlignment(Pos.TOP_LEFT);
        leavesMeta.getChildren().addAll(leavesDisclosure, leavesCount);
        leavesMeta.setVisible(false);
        leavesMeta.setManaged(false);

        leavesDetail.setId("cleanLeavesDetail");
        leavesDetail.setMinHeight(LEAVES_DETAIL_HEIGHT);
        leavesDetail.setPrefHeight(LEAVES_DETAIL_HEIGHT);
        leavesDetail.getChildren().addAll(leavesStatusRow, leavesList, leavesScroll, leavesMeta);

        leavesCard.setId("cleanLeavesCard");
        leavesCard.getStyleClass().add("clean-card");
        leavesCard.getChildren().addAll(head, explain, leavesDetail);
        wireCard(leavesCard, leavesToggle);
    }

    /** macOS buttons fire on Space natively; Enter is added for the disclosure links. */
    private static void fireOnEnter(Button button) {
        button.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                button.fire();
                event.consume();
            }
        });
    }

    /** Inline preview or the same box with every row; the reserved detail slot never moves. */
    private void setLeavesExpanded(boolean expanded) {
        leavesExpanded = expanded;
        leavesList.setVisible(!expanded);
        leavesList.setManaged(!expanded);
        leavesScroll.setVisible(expanded);
        leavesScroll.setManaged(expanded);
        leavesDisclosure.setText(expanded
                ? i18n.t("dialog.clean.showLess")
                : i18n.t("dialog.clean.showAllPorts", leavesRows.getChildren().size()));
        if (!expanded) {
            leavesScroll.setVvalue(0);
        }
    }

    /**
     * Makes the whole card a toggle target while the checkbox stays the only focus stop. A click
     * inside the checkbox subtree is left to the control's own behaviour, so one gesture is one
     * flip; the card (head, count, size, explainer) flips it once. Cursor follows the enabled state.
     */
    private static void wireCard(Region card, CheckBox toggle) {
        card.setOnMouseClicked(event -> {
            if (event.getButton() != MouseButton.PRIMARY || inside(toggle, event.getTarget())
                    || ownsItsClick(event.getTarget())) {
                return;
            }
            if (!toggle.isDisabled()) {
                toggle.fire();
            }
        });
        card.cursorProperty().bind(Bindings.when(toggle.disabledProperty())
                .then(Cursor.DEFAULT).otherwise(Cursor.HAND));
        toggle.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER) {
                toggle.fire();
                event.consume();
            }
        });
    }

    private static boolean inside(Node root, Object target) {
        Node node = target instanceof Node picked ? picked : null;
        while (node != null && node != root) {
            node = node.getParent();
        }
        return node == root;
    }

    /** The disclosure and the list scrollbars act on their own, never on the card checkbox. */
    private static boolean ownsItsClick(Object target) {
        Node node = target instanceof Node picked ? picked : null;
        while (node != null) {
            if (node instanceof ScrollBar || node.getStyleClass().contains("clean-disclosure")) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private void finish(boolean reclaim) {
        confirmed = reclaim;
        shell.dismiss();
    }

    private void loadLeaves() {
        showStatus(i18n.t("dialog.clean.leavesChecking"), true);
        gateway.leaves().whenComplete((leaves, error) -> Platform.runLater(() -> {
            if (shell.isDismissed()) {
                return;
            }
            if (error != null) {
                showStatus(i18n.t(timedOut(error)
                        ? "dialog.clean.leavesTimeout"
                        : "dialog.clean.leavesFailed"), false);
                return;
            }
            OrphanLeaves.Preview preview =
                    OrphanLeaves.select(leaves, installedNames, requestedNames);
            if (preview.total() == 0) {
                showStatus(i18n.t("dialog.clean.leavesNone"), false);
                return;
            }
            renderLeaves(preview);
        }));
    }

    /**
     * Failure, timeout, "none" and loading all keep the card and its reserved slot in place; the
     * leaf selection is cleared before the total is recomputed (edge case 7).
     */
    private void showStatus(String text, boolean spinner) {
        leavesStatus.setText(text);
        leavesStatus.setVisible(true);
        leavesStatus.setManaged(true);
        leavesStatusRow.setVisible(true);
        leavesStatusRow.setManaged(true);
        leavesSpinner.setVisible(spinner);
        leavesSpinner.setManaged(spinner);
        leavesList.setVisible(false);
        leavesList.setManaged(false);
        leavesScroll.setVisible(false);
        leavesScroll.setManaged(false);
        leavesMeta.setVisible(false);
        leavesMeta.setManaged(false);
        leavesSize.setVisible(false);
        leavesSize.setManaged(false);
        leavesBytes = 0;
        leavesToggle.setSelected(false);
        leavesToggle.setDisable(true);
        refreshTotal();
    }

    private void renderLeaves(OrphanLeaves.Preview preview) {
        List<String> names = preview.names();
        int visible = Math.min(names.size(), MAX_LEAF_NAMES);
        while (visible > 1 && wrappedLines(names, visible) > MAX_LEAF_LINES) {
            visible--;
        }
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < visible; i++) {
            if (i > 0) {
                list.append(LEAF_SEPARATOR);
            }
            list.append(names.get(i));
        }
        leavesList.setText(list.toString());

        leavesRows.getChildren().clear();
        for (int i = 0; i < names.size(); i++) {
            Label row = new Label(names.get(i));
            row.setId("cleanLeafRow-" + i);
            row.getStyleClass().addAll("clean-leaf-row", "mono");
            leavesRows.getChildren().add(row);
        }
        leavesCount.setText(i18n.t(preview.total() == 1
                ? "dialog.clean.leavesCount.one"
                : "dialog.clean.leavesCount.other", preview.total()));

        OrphanLeaves.Size size = OrphanLeaves.size(preview, usage.softwareBytesByPort());
        leavesSize.setText(size.complete()
                ? amount(size.knownBytes())
                : i18n.t("dialog.clean.leavesSizeUnknown"));
        leavesBytes = size.complete() ? size.knownBytes() : 0;
        leavesToggle.setDisable(false);

        leavesStatus.setVisible(false);
        leavesStatus.setManaged(false);
        leavesStatusRow.setVisible(false);
        leavesStatusRow.setManaged(false);
        leavesSpinner.setVisible(false);
        leavesSpinner.setManaged(false);
        setLeavesExpanded(false);
        leavesDisclosure.setVisible(visible < names.size());
        leavesDisclosure.setManaged(true);
        leavesMeta.setVisible(true);
        leavesMeta.setManaged(true);
        leavesCount.setVisible(true);
        leavesCount.setManaged(true);
        leavesSize.setVisible(true);
        leavesSize.setManaged(true);
        refreshTotal();
    }

    /**
     * Mono lines the inline preview takes at the reserved column width. Every glyph shares one
     * advance, so the count is character based; {@link #LEAF_LINE_CHARS} stays under the measured
     * column, so even a fallback mono font cannot wrap past {@link #MAX_LEAF_LINES}.
     */
    private static int wrappedLines(List<String> names, int visible) {
        int lines = 1;
        int used = 0;
        for (int i = 0; i < visible; i++) {
            int word = names.get(i).length();
            if (used > 0 && used + LEAF_SEPARATOR.length() + word > LEAF_LINE_CHARS) {
                lines++;
                used = word;
            } else {
                used += (used > 0 ? LEAF_SEPARATOR.length() : 0) + word;
            }
        }
        return lines;
    }

    private static boolean timedOut(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof TimeoutException) {
                return true;
            }
            if (current.getCause() == current) {
                return false;
            }
        }
        return false;
    }
}
