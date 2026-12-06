package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.MyAppsProfile;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Confirmation step of the {@code My Apps} restore, rebuilt on the shared modal shell (#88, #106,
 * #108, #122): a lead, the found / already installed / to install stat strip, a {@code Select All}
 * master and one 27 px checkbox row per installable port, every row checked by default. Variants
 * render as mono chips next to the port name; the name keeps its width and the chips truncate.
 * When nothing is installable the card becomes a read-only {@code Nothing to Import} sheet with the
 * same stats, one note and a single neutral {@code Close}. Footer is macOS order – neutral Cancel
 * left, accent default {@code Install Selected} right, disabled while nothing is checked. Only the
 * checked entries reach the privileged install; Escape, the backdrop and Cancel return nothing.
 * The card unmounts before the callback runs, so no second modal can stack. FX thread only.
 */
final class MyAppsImportDialog {

    private static final double MAX_LIST_HEIGHT = 240;
    private static final double ROW_HEIGHT = 27;
    private static final double CHIP_HEIGHT = 17;
    private static final double CONTENT_WIDTH = 460;

    private final ModalRelay modals;
    private final I18n i18n;
    private final MyAppsProfile.Plan plan;
    private final List<CheckBox> boxes;
    private final boolean nothingToImport;
    private final ModalShell shell;

    private CheckBox selectAll;
    private Button install;
    private List<MyAppsProfile.Entry> selected = List.of();
    private boolean accepted;

    private MyAppsImportDialog(ModalRelay modals, I18n i18n, MyAppsProfile.Plan plan) {
        this.modals = Objects.requireNonNull(modals, "modals");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.plan = Objects.requireNonNull(plan, "plan");
        this.boxes = new ArrayList<>(plan.installable().size());
        this.nothingToImport = plan.installable().isEmpty();
        this.shell = buildShell();
    }

    /**
     * Mounts the import card and calls {@code onInstall} with the checked entries in plan order,
     * only when the user pressed {@code Install Selected}. Cancel and every dismissal run nothing.
     */
    static void show(ModalRelay modals, I18n i18n, MyAppsProfile.Plan plan,
                     Consumer<List<MyAppsProfile.Entry>> onInstall) {
        new MyAppsImportDialog(modals, i18n, plan).show(onInstall);
    }

    private void show(Consumer<List<MyAppsProfile.Entry>> onInstall) {
        Consumer<List<MyAppsProfile.Entry>> callback =
                Objects.requireNonNull(onInstall, "onInstall");
        shell.onClose(() -> {
            if (accepted) {
                callback.accept(selected);
            }
        });
        install = (Button) shell.lookup("#myAppsImportInstall");
        updateSelectionState();
        if (!modals.show(shell)) {
            return;
        }
        shell.initialFocus(shell.lookup(nothingToImport
                ? "#myAppsImportClose" : "#myAppsImportCancel"));
    }

    private ModalShell buildShell() {
        ModalShell built = new ModalShell("myAppsImportDialog", i18n.t(nothingToImport
                ? "profile.import.empty.title" : "profile.import.title"));
        built.card().getStyleClass().add("dialog-card");
        built.content(content());
        built.actions(nothingToImport
                ? List.of(ModalShell.Action.secondary("myAppsImportClose",
                        i18n.t("dialog.close"), this::cancel, true))
                : List.of(
                        ModalShell.Action.secondary("myAppsImportCancel",
                                i18n.t("dialog.cancel"), this::cancel, false),
                        new ModalShell.Action("myAppsImportInstall",
                                i18n.t("profile.import.install"), this::accept, true, true)));
        return built;
    }

    private VBox content() {
        VBox content = new VBox(12);
        content.setId("myAppsImportContent");
        content.setMaxWidth(CONTENT_WIDTH);

        Label lead = new Label(i18n.t(nothingToImport
                ? "profile.import.empty.body" : "profile.import.lead"));
        lead.setId("myAppsImportLead");
        lead.getStyleClass().add("import-lead");
        lead.setWrapText(true);
        lead.setMaxWidth(CONTENT_WIDTH);
        content.getChildren().addAll(lead, stats(!nothingToImport));

        if (nothingToImport) {
            Label note = new Label(i18n.t("profile.import.empty.note"));
            note.setId("myAppsImportNote");
            note.getStyleClass().add("import-note");
            note.setWrapText(true);
            note.setMaxWidth(CONTENT_WIDTH);
            content.getChildren().add(note);
        } else {
            content.getChildren().addAll(listHead(), list());
        }
        return content;
    }

    private HBox stats(boolean accentThird) {
        HBox stats = new HBox();
        stats.setId("myAppsImportStats");
        stats.getStyleClass().add("import-stats");
        stats.setMaxWidth(CONTENT_WIDTH);
        stats.getChildren().addAll(
                stat("myAppsImportFound", plan.found(),
                        i18n.t("profile.import.fact.found"), false, false),
                stat("myAppsImportInstalled", plan.alreadyInstalled().size(),
                        i18n.t("profile.import.fact.installed"), false, false),
                stat("myAppsImportToInstall", plan.installable().size(),
                        i18n.t("profile.import.fact.toInstall"), true, accentThird));
        return stats;
    }

    private static VBox stat(String id, int value, String label, boolean last, boolean accent) {
        Label number = new Label(Integer.toString(value));
        number.setId(id);
        number.getStyleClass().add("import-stat-value");
        if (accent) {
            number.getStyleClass().add("import-stat-accent");
        }
        Label caption = new Label(label);
        caption.setId(id + "Label");
        caption.getStyleClass().add("import-stat-label");
        caption.setWrapText(false);

        VBox stat = new VBox(1, number, caption);
        stat.getStyleClass().add("import-stat");
        if (last) {
            stat.getStyleClass().add("import-stat-last");
        }
        stat.setMinWidth(0);
        stat.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(stat, Priority.ALWAYS);
        return stat;
    }

    private HBox listHead() {
        Label title = new Label(i18n.t(plan.installable().size() == 1
                ? "profile.import.listTitle.one" : "profile.import.listTitle.other",
                plan.installable().size()));
        title.setId("myAppsImportListTitle");
        title.getStyleClass().add("import-list-title");
        title.setMinWidth(0);
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);

        selectAll = new CheckBox(i18n.t("profile.import.selectAll"));
        selectAll.setId("myAppsImportSelectAll");
        selectAll.getStyleClass().add("import-select-all");
        selectAll.setAllowIndeterminate(false);
        selectAll.setSelected(true);
        selectAll.setOnAction(event -> toggleAll());

        HBox head = new HBox(8, title, selectAll);
        head.setId("myAppsImportListHead");
        head.getStyleClass().add("import-list-head");
        head.setAlignment(Pos.CENTER_LEFT);
        head.setMaxWidth(CONTENT_WIDTH);
        return head;
    }

    private ScrollPane list() {
        VBox rows = new VBox();
        rows.setId("myAppsImportRows");
        for (MyAppsProfile.Entry entry : plan.installable()) {
            rows.getChildren().add(row(entry));
        }

        ScrollPane scroll = new ScrollPane(rows);
        scroll.setId("myAppsImportScroll");
        scroll.getStyleClass().add("import-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPrefViewportHeight(Math.min(MAX_LIST_HEIGHT, ROW_HEIGHT * boxes.size()));
        scroll.setMinWidth(0);
        scroll.setMaxHeight(MAX_LIST_HEIGHT);
        scroll.setMaxWidth(CONTENT_WIDTH);
        return scroll;
    }

    /**
     * One row is one {@link CheckBox}: the name and its variant chips are its graphic, so the
     * whole 27 px row is the click target (prototype row is a {@code <label>}) and the native
     * control keeps focus and Space. The accessible name is the visible row text.
     */
    private CheckBox row(MyAppsProfile.Entry entry) {
        CheckBox box = new CheckBox();
        box.setId("importPort-" + entry.name());
        box.getStyleClass().addAll("import-row", "import-check");
        box.setSelected(true);
        box.setUserData(entry);
        box.setAccessibleText(entry.line());
        box.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        box.selectedProperty().addListener((observable, before, after) ->
                updateSelectionState());
        boxes.add(box);

        Label name = new Label(entry.name());
        name.setId("importName-" + entry.name());
        name.getStyleClass().addAll("import-name", "mono");
        name.setMinWidth(Region.USE_PREF_SIZE);
        name.setMaxWidth(Region.USE_PREF_SIZE);

        HBox chips = new HBox(4);
        chips.setId("importChips-" + entry.name());
        chips.getStyleClass().add("import-chips");
        chips.setAlignment(Pos.CENTER_LEFT);
        chips.setMinWidth(0);
        HBox.setHgrow(chips, Priority.ALWAYS);
        for (String variant : entry.variants()) {
            Label chip = new Label(variant);
            chip.getStyleClass().addAll("import-chip", "mono");
            chip.setAlignment(Pos.CENTER);
            chip.setTextOverrun(OverrunStyle.ELLIPSIS);
            chip.setMinWidth(0);
            chip.setMaxWidth(Double.MAX_VALUE);
            chip.setMinHeight(CHIP_HEIGHT);
            chip.setPrefHeight(CHIP_HEIGHT);
            chip.setMaxHeight(CHIP_HEIGHT);
            chips.getChildren().add(chip);
        }
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(chips.widthProperty());
        clip.heightProperty().bind(chips.heightProperty());
        chips.setClip(clip);

        HBox graphic = new HBox(8, name, chips);
        graphic.setId("importRow-" + entry.name());
        graphic.setAlignment(Pos.CENTER_LEFT);
        graphic.setMinWidth(0);
        graphic.setPrefWidth(CONTENT_WIDTH - 40);
        graphic.setMaxWidth(CONTENT_WIDTH - 40);
        box.setGraphic(graphic);

        box.setMinHeight(ROW_HEIGHT);
        box.setPrefHeight(ROW_HEIGHT);
        box.setMaxHeight(ROW_HEIGHT);
        box.setMaxWidth(CONTENT_WIDTH);
        return box;
    }

    /** Master click: none or mixed selects all, all clears; the glyph follows the rows. */
    private void toggleAll() {
        boolean select = checkedCount() < boxes.size();
        for (CheckBox box : boxes) {
            box.setSelected(select);
        }
        updateSelectionState();
    }

    private int checkedCount() {
        int checked = 0;
        for (CheckBox box : boxes) {
            if (box.isSelected()) {
                checked++;
            }
        }
        return checked;
    }

    /** One guarded update: master glyph, unchanged label, and the accent verb's enablement. */
    private void updateSelectionState() {
        int checked = checkedCount();
        if (selectAll != null) {
            selectAll.setIndeterminate(checked > 0 && checked < boxes.size());
            selectAll.setSelected(!boxes.isEmpty() && checked == boxes.size());
        }
        if (install != null) {
            install.setDisable(checked == 0);
        }
    }

    private void accept() {
        if (checkedCount() == 0) {
            return;
        }
        accepted = true;
        selected = checked();
        shell.dismiss();
    }

    private void cancel() {
        accepted = false;
        selected = List.of();
        shell.dismiss();
    }

    private List<MyAppsProfile.Entry> checked() {
        List<MyAppsProfile.Entry> checked = new ArrayList<>(boxes.size());
        for (CheckBox box : boxes) {
            if (box.isSelected() && box.getUserData() instanceof MyAppsProfile.Entry entry) {
                checked.add(entry);
            }
        }
        return List.copyOf(checked);
    }
}
