package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.Icons;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Update All confirmation (#109, rebuilt for #118), built on the shared modal shell (#88, #108)
 * like {@link SyncConsentDialog}: one in-window card that names the outdated ports, wraps them in
 * a fixed-height list box and states what actually runs. The count-aware title never changes with
 * the download-only checkbox; only the Port index fact, the help line and the accent label do.
 * Escape, a backdrop press and Cancel all dismiss without choosing anything. FX thread only.
 */
final class UpdateAllConfirmationDialog {

    /** Collapsed rows before the disclosure appears. */
    private static final int COLLAPSED_ROWS = 4;
    /** Fixed list box height once there are more rows than {@link #COLLAPSED_ROWS}. */
    private static final double LIST_HEIGHT = 122;
    /** 480 card − 2×24 padding − 92 label column − 14 hgap: the fact value wrap width. */
    private static final double FACT_VALUE_WIDTH = 326;

    /** What the user asked the accent action to do. */
    enum Mode {
        /** {@code selfupdate} + {@code upgradeOutdated}, the historical Update All argv. */
        UPDATE,
        /** {@code fetch outdated} only, the historical Download Updates Only path. */
        DOWNLOAD
    }

    private final ModalRelay modals;
    private final I18n i18n;
    private final List<PortRow> ports;
    private final List<HBox> rows;
    private final ModalShell shell;
    private final ScrollPane listScroll;
    private final Button toggle;
    private final CheckBox downloadOnly;
    private final Label accessLabel;
    private final Label accessValue;
    private final Label indexLabel;
    private final Label indexValue;
    private final Label help;
    private final InvalidationListener localeListener = observable -> render();

    private boolean expanded;
    private Mode chosen;

    private UpdateAllConfirmationDialog(ModalRelay modals, I18n i18n, List<PortRow> ports) {
        this.modals = Objects.requireNonNull(modals, "modals");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.ports = sortedCopy(ports);
        this.rows = buildRows(this.ports);

        this.listScroll = new ScrollPane();
        this.toggle = new Button();
        this.downloadOnly = new CheckBox();
        this.accessLabel = new Label();
        this.accessValue = new Label();
        this.indexLabel = new Label();
        this.indexValue = new Label();
        this.help = new Label();

        this.shell = buildShell();
        render();
    }

    /**
     * Mounts the card and notifies {@code onConfirmed} only when the user pressed the accent
     * action. A rejected mount (no host, or another modal already showing) runs nothing.
     */
    static void show(ModalRelay modals, I18n i18n, List<PortRow> ports,
                     Consumer<Mode> onConfirmed) {
        Consumer<Mode> callback = Objects.requireNonNull(onConfirmed, "onConfirmed");
        new UpdateAllConfirmationDialog(modals, i18n, ports).show(callback);
    }

    private void show(Consumer<Mode> onConfirmed) {
        shell.onClose(() -> {
            i18n.locale().removeListener(localeListener);
            if (chosen != null) {
                onConfirmed.accept(chosen);
            }
        });
        if (!modals.show(shell)) {
            return;
        }
        i18n.locale().addListener(localeListener);
        shell.initialFocus(shell.lookup("#updateAllCancel"));
    }

    private ModalShell buildShell() {
        ModalShell built = new ModalShell("updateAllModal", titleText());
        built.card().getStyleClass().addAll("dialog-card", "update-all-card");
        built.card().setPrefWidth(480);
        built.card().setMaxWidth(480);
        built.content(body());
        built.actions(List.of(
                ModalShell.Action.secondary("updateAllCancel", i18n.t("dialog.cancel"),
                        this::dismiss, false),
                new ModalShell.Action("updateAllConfirm", primaryText(), this::accept, true, true)));
        return built;
    }

    private VBox body() {
        listScroll.setId("updateAllListScroll");
        listScroll.getStyleClass().add("update-all-list-scroll");
        listScroll.setContent(list());
        listScroll.setFitToWidth(true);
        listScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        listScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        listScroll.setFocusTraversable(false);
        if (ports.size() > COLLAPSED_ROWS) {
            listScroll.setMinHeight(LIST_HEIGHT);
            listScroll.setPrefHeight(LIST_HEIGHT);
            listScroll.setMaxHeight(LIST_HEIGHT);
        } else {
            listScroll.setMinHeight(Region.USE_PREF_SIZE);
            listScroll.setMaxHeight(Region.USE_PREF_SIZE);
        }

        toggle.setId("updateAllToggle");
        toggle.getStyleClass().add("update-all-toggle");
        toggle.setMnemonicParsing(false);
        toggle.setFocusTraversable(true);
        toggle.setManaged(ports.size() > COLLAPSED_ROWS);
        toggle.setVisible(ports.size() > COLLAPSED_ROWS);
        toggle.setOnAction(event -> {
            expanded = !expanded;
            listScroll.setFocusTraversable(expanded);
            if (!expanded && listScroll.isFocused()) {
                toggle.requestFocus();
            }
            renderList();
            renderToggle();
        });

        GridPane facts = facts();

        downloadOnly.setId("updateAllDownloadOnly");
        downloadOnly.getStyleClass().add("update-all-checkbox");
        downloadOnly.setMnemonicParsing(false);
        downloadOnly.setSelected(false);
        downloadOnly.selectedProperty().addListener(
                (observable, oldValue, selected) -> renderCheckboxState());

        help.setId("updateAllHelp");
        help.getStyleClass().add("update-all-help");
        help.setWrapText(true);
        help.setMaxWidth(460);

        VBox checkBlock = new VBox(2, downloadOnly, help);
        checkBlock.setId("updateAllCheckBlock");

        VBox content = new VBox(listScroll, toggle, facts, checkBlock);
        content.setId("updateAllContent");
        VBox.setMargin(listScroll, new Insets(14, 0,
                ports.size() <= COLLAPSED_ROWS ? 3 : 0, 0));
        VBox.setMargin(toggle, new Insets(8, 0, 0, 0));
        VBox.setMargin(facts, new Insets(14, 0, 0, 0));
        VBox.setMargin(checkBlock, new Insets(20, 0, 0, 0));
        VBox.setMargin(help, new Insets(0, 0, 0, 20));
        renderList();
        return content;
    }

    private VBox list() {
        VBox list = new VBox();
        list.setId("updateAllList");
        list.getStyleClass().add("update-all-list");
        return list;
    }

    private List<HBox> buildRows(List<PortRow> source) {
        List<HBox> built = new ArrayList<>(source.size());
        for (int index = 0; index < source.size(); index++) {
            PortRow port = source.get(index);

            Label name = new Label(port.name());
            name.setId("updateAllRow" + index + "Name");
            name.getStyleClass().add("update-all-name");
            name.setMinWidth(0);
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);

            Label version = new Label(port.versionLabel());
            version.setId("updateAllRow" + index + "Version");
            version.getStyleClass().addAll("mono", "update-all-version");
            version.setMinWidth(Region.USE_PREF_SIZE);

            HBox row = new HBox(name, version);
            row.setId("updateAllRow" + index);
            row.getStyleClass().add("update-all-row");
            row.setAlignment(Pos.CENTER_LEFT);
            built.add(row);
        }
        return built;
    }

    /** One fact row: fixed 92 px labels that wrap, values wrap in the growing column (#117). */
    private GridPane facts() {
        GridPane facts = new GridPane();
        facts.setId("updateAllFacts");
        facts.setHgap(14);
        facts.setVgap(7);
        ColumnConstraints labels = new ColumnConstraints(92);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        facts.getColumnConstraints().addAll(labels, values);
        addFact(facts, 0, "updateAllFactAccess", accessLabel, accessValue);
        addFact(facts, 1, "updateAllFactIndex", indexLabel, indexValue);
        return facts;
    }

    private static void addFact(GridPane facts, int row, String idPrefix, Label label, Label value) {
        label.setId(idPrefix);
        label.getStyleClass().add("sync-fact-label");
        label.setWrapText(true);
        label.setMinWidth(0);

        value.setId(idPrefix + "Value");
        value.getStyleClass().add("sync-fact-value");
        value.setWrapText(true);
        value.setPrefWidth(FACT_VALUE_WIDTH);
        value.setMaxWidth(Double.MAX_VALUE);
        value.setMinWidth(0);
        value.setMinHeight(Region.USE_PREF_SIZE);
        GridPane.setConstraints(label, 0, row);
        GridPane.setConstraints(value, 1, row);
        GridPane.setHgrow(value, Priority.ALWAYS);
        facts.getChildren().addAll(label, value);
    }

    /** Re-renders every localized string; the list itself holds names and versions only. */
    private void render() {
        shell.title(titleText());
        shell.actionText("updateAllConfirm", primaryText());
        downloadOnly.setText(i18n.t("dialog.updateAll.downloadOnly"));
        accessLabel.setText(i18n.t("sync.consent.fact.access"));
        accessValue.setText(i18n.t("dialog.updateAll.fact.access"));
        indexLabel.setText(i18n.t("dialog.updateAll.fact.index"));
        renderCheckboxState();
        renderToggle();
    }

    private void renderCheckboxState() {
        boolean download = downloadOnly.isSelected();
        indexValue.setText(i18n.t(download
                ? "dialog.updateAll.fact.index.download"
                : "dialog.updateAll.fact.index.refresh"));
        help.setText(i18n.t(download
                ? "dialog.updateAll.help.download"
                : "dialog.updateAll.help"));
        shell.actionText("updateAllConfirm", primaryText());
    }

    private void renderToggle() {
        if (ports.size() <= COLLAPSED_ROWS) {
            return;
        }
        toggle.setText(expanded
                ? i18n.t("dialog.updateAll.showLess")
                : i18n.t("dialog.updateAll.showAll", ports.size()));
        FontIcon chevron = Icons.of(expanded ? Feather.CHEVRON_UP : Feather.CHEVRON_DOWN);
        chevron.setIconSize(11);
        chevron.getStyleClass().add("update-all-chevron");
        toggle.setGraphic(chevron);
        toggle.setContentDisplay(ContentDisplay.RIGHT);
    }

    /** Collapsed: four rows; expanded: every row in the same fixed box; never changes height. */
    private void renderList() {
        int shown = expanded ? rows.size() : Math.min(COLLAPSED_ROWS, rows.size());
        List<HBox> visible = rows.subList(0, shown);
        for (int index = 0; index < shown; index++) {
            HBox row = visible.get(index);
            row.getStyleClass().remove("last");
            if (index == shown - 1) {
                row.getStyleClass().add("last");
            }
        }
        VBox list = (VBox) listScroll.getContent();
        list.getChildren().setAll(visible);
    }

    private String titleText() {
        return ports.size() == 1
                ? i18n.t("dialog.updateAll.title.one")
                : i18n.t("dialog.updateAll.title.other", ports.size());
    }

    private String primaryText() {
        return i18n.t(downloadOnly.isSelected()
                ? "dialog.updateAll.download"
                : "ports.updateAll");
    }

    /** Defensive copy, sorted by name (case-insensitive, then exact) and capped (#118). */
    static List<PortRow> sortedCopy(List<PortRow> source) {
        List<PortRow> copy = new ArrayList<>(Objects.requireNonNull(source, "ports"));
        copy.sort(Comparator.comparing(PortRow::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(PortRow::name));
        return copy.size() > AppState.MAX_INSTALLED
                ? List.copyOf(copy.subList(0, AppState.MAX_INSTALLED))
                : List.copyOf(copy);
    }

    private void accept() {
        chosen = downloadOnly.isSelected() ? Mode.DOWNLOAD : Mode.UPDATE;
        shell.dismiss();
    }

    private void dismiss() {
        chosen = null;
        shell.dismiss();
    }
}
