package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.config.UpdateCheckMode;
import com.drfits.ports.portsgui.core.IndexSyncText;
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

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Explicit consent before a network-bound index refresh (#9), rebuilt on the shared modal shell
 * (#88, #106): one in-window card with a single title, a mono command card, a three-row facts list
 * and macOS footer order – neutral Cancel left, accent primary right and default. It still states
 * the exact privileged command, why administrator rights are needed, how long the run can take and
 * when the action last succeeded. Escape, a backdrop press and Cancel all dismiss
 * without running anything. FX thread only.
 */
final class SyncConsentDialog {

    /** 480 card − 2×24 padding − 92 label column − 14 hgap: the fact value wrap width. */
    private static final double FACT_VALUE_WIDTH = 326;

    private final ModalRelay modals;
    private final I18n i18n;
    private final UpdateCheckMode mode;
    private final String executable;
    private final Optional<Instant> lastRun;
    private final ModalShell shell;
    private boolean accepted;

    private SyncConsentDialog(ModalRelay modals, I18n i18n, UpdateCheckMode mode,
                              String executable, Optional<Instant> lastRun) {
        this.modals = Objects.requireNonNull(modals, "modals");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.mode = Objects.requireNonNull(mode, "mode");
        this.executable = executable;
        this.lastRun = lastRun == null ? Optional.empty() : lastRun;
        this.shell = buildShell();
    }

    /**
     * Mounts the consent card and calls {@code onConfirmed} only when the user pressed the run
     * action. A rejected mount (no host, or another modal already showing) runs nothing.
     */
    static void show(ModalRelay modals, I18n i18n, UpdateCheckMode mode, String executable,
                     Optional<Instant> lastRun, Runnable onConfirmed) {
        new SyncConsentDialog(modals, i18n, mode, executable, lastRun).show(onConfirmed);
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
        shell.initialFocus(shell.lookup("#syncConsentCancel"));
    }

    private ModalShell buildShell() {
        ModalShell built = new ModalShell("syncConsentModal",
                i18n.t(mode == UpdateCheckMode.SELFUPDATE
                        ? "sync.consent.title.selfupdate"
                        : "sync.consent.title.sync"));
        built.card().getStyleClass().add("sync-consent-card");
        built.card().setPrefWidth(480);
        built.card().setMaxWidth(480);
        built.content(body());
        built.actions(List.of(
                ModalShell.Action.secondary("syncConsentCancel", i18n.t("dialog.cancel"),
                        this::dismiss, false),
                new ModalShell.Action("syncConsentRun", runText(), this::accept, true, true)));
        return built;
    }

    private VBox body() {
        Label what = new Label(i18n.t(mode == UpdateCheckMode.SELFUPDATE
                ? "sync.consent.what.selfupdate"
                : "sync.consent.what.sync"));
        what.setId("syncConsentWhat");
        what.getStyleClass().add("sync-consent-what");
        what.setWrapText(true);
        what.setMaxWidth(460);

        String prefix = prefixOf(executable);

        Label commandLabel = new Label(i18n.t("sync.consent.commandLabel"));
        commandLabel.setId("syncConsentCommandLabel");
        commandLabel.getStyleClass().add("sync-command-label");

        Label command = new Label(commandText(mode, executable, prefix));
        command.setId("syncConsentCommand");
        command.getStyleClass().addAll("mono", "sync-command");
        command.setWrapText(true);
        command.setMaxWidth(460);
        command.setTooltip(new Tooltip(command.getText()));

        VBox commandCard = new VBox(commandLabel, command);
        commandCard.setId("syncConsentCommandRow");
        commandCard.getStyleClass().add("sync-command-card");

        String access = prefix.isEmpty()
                ? i18n.t("sync.consent.root.noPrefix")
                : i18n.t("sync.consent.root", prefix);
        GridPane facts = facts(access,
                i18n.t(mode == UpdateCheckMode.SELFUPDATE
                        ? "sync.consent.duration.selfupdate"
                        : "sync.consent.duration.sync"),
                lastRunText(i18n, lastRun));

        VBox content = new VBox(what, commandCard, facts);
        content.setId("syncConsentContent");
        VBox.setMargin(commandCard, new Insets(11, 0, 0, 0));
        VBox.setMargin(facts, new Insets(18, 0, 0, 0));
        return content;
    }

    /** Three-row fact list: fixed 92 px labels that wrap, values wrap in the growing column (#117). */
    private GridPane facts(String access, String duration, String lastRun) {
        GridPane facts = new GridPane();
        facts.setId("syncConsentFacts");
        facts.getStyleClass().add("sync-facts");
        ColumnConstraints labels = new ColumnConstraints(92);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        facts.getColumnConstraints().addAll(labels, values);
        addFact(facts, 0, "syncConsentFactAccess", i18n.t("sync.consent.fact.access"), access);
        addFact(facts, 1, "syncConsentFactTime", i18n.t("sync.consent.fact.time"), duration);
        addFact(facts, 2, "syncConsentFactLastRun", i18n.t("sync.consent.fact.lastRun"), lastRun);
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

    private String runText() {
        return i18n.t(mode == UpdateCheckMode.SELFUPDATE
                ? "sync.consent.run.selfupdate"
                : "sync.consent.run.sync");
    }

    private void accept() {
        accepted = true;
        shell.dismiss();
    }

    private void dismiss() {
        accepted = false;
        shell.dismiss();
    }

    /**
     * Base prefix of a probed executable: {@code /usr/local/bin/port} → {@code /usr/local}.
     * Blank or relative paths yield {@code ""}, which selects the no-prefix fallback sentence.
     */
    static String prefixOf(String executable) {
        if (executable == null) {
            return "";
        }
        String path = executable.strip();
        int bin = path.lastIndexOf('/');
        if (bin <= 0) {
            return "";
        }
        int prefix = path.lastIndexOf('/', bin - 1);
        return prefix <= 0 ? "" : path.substring(0, prefix);
    }

    /**
     * {@code sudo /opt/local/bin/port sync}; the path comes from the probed status, not a literal.
     * The same {@code prefix} feeds the Access fact so one card can never show two prefixes.
     */
    private static String commandText(UpdateCheckMode mode, String executable, String prefix) {
        String argv = mode.command();
        String action = argv.startsWith("port ") ? argv.substring("port".length()).strip() : argv;
        String path = executable == null ? "" : executable.strip();
        String resolved = path.isEmpty()
                ? (prefix.isEmpty() ? "port" : prefix + "/bin/port")
                : path;
        return "sudo " + resolved + " " + action;
    }

    private static String lastRunText(I18n i18n, Optional<Instant> lastRun) {
        return lastRun == null || lastRun.isEmpty()
                ? i18n.t("sync.consent.neverRun")
                : IndexSyncText.exactStamp(lastRun.get(), i18n.localeValue());
    }
}
