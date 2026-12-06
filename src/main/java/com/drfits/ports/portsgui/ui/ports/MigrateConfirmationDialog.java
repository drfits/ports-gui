package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.MacPortsCommands;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;

/**
 * Confirmation before {@code port -N migrate}, rebuilt on the shared modal shell (#88, #106, #108):
 * one in-window card with a single title, one lead, three facts (access, duration, when to run) and
 * the exact privileged command in the mono command card, then macOS footer order – neutral Cancel
 * left, accent default {@code Migrate} right. Escape, a backdrop press and Cancel all dismiss
 * without running anything. FX thread only.
 */
final class MigrateConfirmationDialog {

    /** 480 card − 2×24 padding: the wrapping width for the lead and the command line. */
    private static final double CONTENT_WIDTH = 432;
    /** 480 card − 2×24 padding − 92 label column − 14 hgap: the fact value wrap width. */
    private static final double FACT_VALUE_WIDTH = 326;

    private final ModalRelay modals;
    private final I18n i18n;
    private final String command;
    private final ModalShell shell;
    private boolean accepted;

    private MigrateConfirmationDialog(ModalRelay modals, I18n i18n, String executable) {
        this.modals = Objects.requireNonNull(modals, "modals");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.command = commandText(executable);
        this.shell = buildShell();
    }

    /**
     * Mounts the migrate card and calls {@code onConfirmed} only when the user pressed
     * {@code Migrate}. A rejected mount (no host, or another modal already showing) runs nothing.
     */
    static void show(ModalRelay modals, I18n i18n, String executable, Runnable onConfirmed) {
        new MigrateConfirmationDialog(modals, i18n, executable).show(onConfirmed);
    }

    private void show(Runnable onConfirmed) {
        Runnable callback = Objects.requireNonNull(onConfirmed, "onConfirmed");
        shell.onClose(() -> {
            if (accepted) {
                callback.run();
            }
        });
        if (!modals.show(shell)) {
            return;
        }
        shell.initialFocus(shell.lookup("#migrateCancel"));
    }

    private ModalShell buildShell() {
        ModalShell built = new ModalShell("migrateModal", i18n.t("dialog.migrate.title"));
        built.card().getStyleClass().add("migrate-card");
        built.content(body());
        built.actions(List.of(
                ModalShell.Action.secondary("migrateCancel", i18n.t("dialog.cancel"),
                        this::dismiss, false),
                new ModalShell.Action("migrateConfirm", i18n.t("dialog.migrate.action"),
                        this::accept, true, true)));
        return built;
    }

    private VBox body() {
        Label lead = new Label(i18n.t("dialog.migrate.lead"));
        lead.setId("migrateLead");
        lead.getStyleClass().add("sync-consent-what");
        lead.setWrapText(true);
        lead.setMaxWidth(CONTENT_WIDTH);

        GridPane facts = facts();
        VBox.setMargin(facts, new Insets(11, 0, 0, 0));

        Label commandLabel = new Label(i18n.t("sync.consent.commandLabel"));
        commandLabel.setId("migrateCommandLabel");
        commandLabel.getStyleClass().add("sync-command-label");

        Label commandValue = new Label(command);
        commandValue.setId("migrateCommand");
        commandValue.getStyleClass().addAll("mono", "sync-command");
        commandValue.setWrapText(true);
        commandValue.setMaxWidth(CONTENT_WIDTH);
        commandValue.setTooltip(new Tooltip(command));

        VBox commandCard = new VBox(commandLabel, commandValue);
        commandCard.setId("migrateCommandRow");
        commandCard.getStyleClass().add("sync-command-card");
        VBox.setMargin(commandCard, new Insets(11, 0, 0, 0));

        VBox content = new VBox(lead, facts, commandCard);
        content.setId("migrateContent");
        return content;
    }

    /** Three-row fact list: fixed 92 px labels that wrap, values wrap in the growing column (#117). */
    private GridPane facts() {
        GridPane facts = new GridPane();
        facts.setId("migrateFacts");
        facts.getStyleClass().add("sync-facts");
        ColumnConstraints labels = new ColumnConstraints(92);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        facts.getColumnConstraints().addAll(labels, values);
        addFact(facts, 0, "migrateFactAccess", i18n.t("sync.consent.fact.access"),
                i18n.t("dialog.migrate.fact.access"));
        addFact(facts, 1, "migrateFactTime", i18n.t("sync.consent.fact.time"),
                i18n.t("dialog.migrate.fact.time"));
        addFact(facts, 2, "migrateFactAfter", i18n.t("dialog.migrate.fact.afterLabel"),
                i18n.t("dialog.migrate.fact.after"));
        return facts;
    }

    private static void addFact(GridPane facts, int row, String idPrefix, String labelText,
                                String valueText) {
        Label label = new Label(labelText);
        label.setId(idPrefix);
        label.getStyleClass().add("sync-fact-label");
        label.setWrapText(true);
        label.setMinWidth(0);

        Label value = new Label(valueText);
        value.setId(idPrefix + "Value");
        value.getStyleClass().add("sync-fact-value");
        value.setWrapText(true);
        value.setPrefWidth(FACT_VALUE_WIDTH);
        value.setMaxWidth(Double.MAX_VALUE);
        value.setMinWidth(0);
        value.setMinHeight(Region.USE_PREF_SIZE);
        GridPane.setConstraints(value, 1, row);
        GridPane.setHgrow(value, Priority.ALWAYS);

        GridPane.setConstraints(label, 0, row);
        facts.getChildren().addAll(label, value);
    }

    private void accept() {
        accepted = true;
        shell.dismiss();
    }

    private void dismiss() {
        accepted = false;
        shell.dismiss();
    }

    /** {@code sudo /opt/local/bin/port -N migrate}; the path comes from the probed status. */
    static String commandText(String executable) {
        String path = executable == null ? "" : executable.strip();
        String argv = String.join(" ", MacPortsCommands.migrate());
        return "sudo " + (path.isEmpty() ? "port " + argv : path + " " + argv);
    }
}
