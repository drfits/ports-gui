package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.BuildLine;
import com.drfits.ports.portsgui.core.InstallRequest;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.badges.Badge;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.beans.InvalidationListener;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;

/**
 * One confirmation for install, apply-variants and per-build uninstall (#119), rebuilt on the
 * shared modal shell (#88, #106, #107). The title is the verb and the port, the build appears once
 * as a mono fact, variants show a {@code Changed} row of {@code +}/{@code −} chips and the exact
 * {@code sudo …} command sits on an inset card. Uninstall states that other builds stay installed
 * and shows no command. Escape, the backdrop and Cancel all dismiss without running anything, and
 * the accent action is the default on the right. FX thread only.
 */
public final class PortOperationDialog {

    /** 480 card − 2×24 padding − 92 label column − 14 hgap: the fact value wrap width. */
    private static final double FACT_VALUE_WIDTH = 326;
    private static final double FACT_LABEL_WIDTH = 92;
    private static final double CARD_WIDTH = 480;
    private static final double CARD_PADDING = 24;
    private static final double CONTENT_WIDTH = CARD_WIDTH - 2 * CARD_PADDING;
    /** Card content width minus the command card's horizontal inset: 480 − 2×24 − 2×20. */
    private static final double COMMAND_WIDTH = CONTENT_WIDTH - 2 * 20;
    /** The real minus sign: the sign glyph, not colour, carries the removed-variant meaning. */
    private static final String MINUS = "\u2212";

    private enum Flow {
        INSTALL,
        VARIANTS,
        UNINSTALL
    }

    private final ModalRelay modals;
    private final I18n i18n;
    private final ModalShell shell;
    private final Flow flow;
    private final InstallRequest request;
    private final String name;
    private final String version;
    private final String executable;
    private final Label buildLabel = new Label();
    private final Label buildValue = new Label();
    private final Label changedLabel = new Label();
    private final FlowPane badges = new FlowPane(6, 6);
    private final Label accessLabel = new Label();
    private final Label accessValue = new Label();
    private final Label otherBuilds = new Label();
    private final Label commandLabel = new Label();
    private final Label command = new Label();
    private final Tooltip commandTooltip = new Tooltip();
    private final InvalidationListener localeListener = observable -> render();

    private VBox content;
    private boolean accepted;

    private PortOperationDialog(ModalRelay modals, I18n i18n, InstallRequest request, Flow flow,
                                String name, String version, String executable) {
        this.modals = Objects.requireNonNull(modals, "modals");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.request = request;
        this.flow = Objects.requireNonNull(flow, "flow");
        this.name = name == null ? "" : name;
        this.version = version == null ? "" : version;
        this.executable = executable == null ? "" : executable;
        this.shell = buildShell();
        render();
    }

    /**
     * Mounts the install or apply-variants confirmation and calls {@code onConfirmed} only when the
     * user pressed the accent action. A rejected mount (no host, or another modal already showing)
     * runs nothing.
     */
    public static void showInstall(ModalRelay modals, I18n i18n, InstallRequest request,
                                   String executable, Runnable onConfirmed) {
        Objects.requireNonNull(request, "request");
        new PortOperationDialog(modals, i18n, request,
                request.variantChange() ? Flow.VARIANTS : Flow.INSTALL,
                request.name(), request.version(), executable).show(onConfirmed);
    }

    /**
     * Mounts the per-build uninstall confirmation: the same facts grid with the build and access,
     * the {@code Other builds stay installed.} sentence, and the accent {@code Uninstall} verb.
     */
    public static void showUninstall(ModalRelay modals, I18n i18n, String name, String version,
                                     Runnable onConfirmed) {
        new PortOperationDialog(modals, i18n, null, Flow.UNINSTALL, name, version, "")
                .show(onConfirmed);
    }

    private void show(Runnable onConfirmed) {
        Runnable callback = Objects.requireNonNull(onConfirmed, "onConfirmed");
        shell.onClose(() -> {
            i18n.locale().removeListener(localeListener);
            if (accepted) {
                callback.run();
            }
        });
        if (!modals.show(shell)) {
            return;
        }
        i18n.locale().addListener(localeListener);
        shell.applyCss();
        shell.layout();
        fitContent();
        shell.initialFocus(shell.lookup("#operationCancel"));
    }

    private ModalShell buildShell() {
        ModalShell built = new ModalShell("operationDialog", titleText());
        built.card().getStyleClass().add("operation-card");
        built.card().setPrefWidth(CARD_WIDTH);
        built.card().setMaxWidth(CARD_WIDTH);
        built.content(body());
        built.actions(List.of(
                ModalShell.Action.secondary("operationCancel", i18n.t("dialog.cancel"),
                        this::dismiss, false),
                new ModalShell.Action("operationApply", primaryText(), this::accept, true, true)));
        return built;
    }

    /** Facts grid, the uninstall sentence or the inset command card; no lead paragraph (#119). */
    private VBox body() {
        GridPane facts = new GridPane();
        facts.setId("operationFacts");
        facts.getStyleClass().add("sync-facts");
        ColumnConstraints labels = new ColumnConstraints(FACT_LABEL_WIDTH);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        facts.getColumnConstraints().addAll(labels, values);

        buildLabel.setId("operationFactBuild");
        buildLabel.getStyleClass().add("sync-fact-label");
        buildLabel.setWrapText(true);
        buildLabel.setMinWidth(0);
        configureValue(buildValue, "operationFactBuildValue");
        buildValue.getStyleClass().add("mono");
        addFact(facts, 0, buildLabel, buildValue);

        int row = 1;
        if (flow != Flow.UNINSTALL && !request.variants().isEmpty()) {
            changedLabel.setId("operationFactChanged");
            changedLabel.getStyleClass().add("sync-fact-label");
            changedLabel.setWrapText(true);
            changedLabel.setMinWidth(0);
            badges.setId("operationVariantBadges");
            badges.getStyleClass().add("variant-badges");
            badges.setMaxWidth(Double.MAX_VALUE);
            addBadges();
            GridPane.setConstraints(changedLabel, 0, row);
            GridPane.setConstraints(badges, 1, row);
            GridPane.setHgrow(badges, Priority.ALWAYS);
            facts.getChildren().addAll(changedLabel, badges);
            row++;
        }

        accessLabel.setId("operationFactAccess");
        accessLabel.getStyleClass().add("sync-fact-label");
        accessLabel.setWrapText(true);
        accessLabel.setMinWidth(0);
        configureValue(accessValue, "operationFactAccessValue");
        addFact(facts, row, accessLabel, accessValue);

        VBox content = new VBox(12);
        content.setId("operationDialogContent");
        content.getChildren().add(facts);
        if (flow == Flow.UNINSTALL) {
            otherBuilds.setId("operationOtherBuilds");
            otherBuilds.getStyleClass().add("operation-other-builds");
            otherBuilds.setWrapText(true);
            otherBuilds.setMaxWidth(Double.MAX_VALUE);
            otherBuilds.setMinWidth(0);
            content.getChildren().add(otherBuilds);
        } else {
            content.getChildren().add(commandCard());
        }
        this.content = content;
        return content;
    }

    private static void configureValue(Label value, String id) {
        value.setId(id);
        value.getStyleClass().add("sync-fact-value");
        value.setWrapText(true);
        value.setPrefWidth(FACT_VALUE_WIDTH);
        value.setMaxWidth(Double.MAX_VALUE);
        value.setMinWidth(0);
        value.setMinHeight(Region.USE_PREF_SIZE);
    }

    private static void addFact(GridPane facts, int row, Label label, Label value) {
        GridPane.setConstraints(label, 0, row);
        GridPane.setConstraints(value, 1, row);
        GridPane.setHgrow(value, Priority.ALWAYS);
        facts.getChildren().addAll(label, value);
    }

    /** The variant delta as sign chips; the full selection stays in the command line. */
    private void addBadges() {
        for (String variant : request.variants().added()) {
            badges.getChildren().add(chip("+" + variant, Badge.Tone.SUCCESS));
        }
        for (String variant : request.variants().removed()) {
            badges.getChildren().add(chip(MINUS + variant, Badge.Tone.NEUTRAL));
        }
    }

    private static Label chip(String text, Badge.Tone tone) {
        Label chip = Badge.of(text, tone);
        chip.getStyleClass().add("mono");
        return chip;
    }

    private VBox commandCard() {
        commandLabel.setId("operationCommandLabel");
        commandLabel.getStyleClass().add("sync-command-label");

        command.setId("operationCommand");
        command.getStyleClass().addAll("mono", "operation-command");
        command.setWrapText(true);
        command.setPrefWidth(COMMAND_WIDTH);
        command.setMaxWidth(COMMAND_WIDTH);
        command.setMinWidth(0);
        command.setTooltip(commandTooltip);

        VBox card = new VBox(3, commandLabel, command);
        card.setId("operationCommandRow");
        card.getStyleClass().add("operation-command-card");
        return card;
    }

    /** Re-renders every localized string; the build, variants and argv are data and do not change. */
    private void render() {
        shell.title(titleText());
        shell.actionText("operationApply", primaryText());
        buildLabel.setText(i18n.t("dialog.operation.build"));
        buildValue.setText(BuildLine.of(name, version));
        if (flow != Flow.UNINSTALL && !request.variants().isEmpty()) {
            changedLabel.setText(i18n.t("dialog.operation.changed"));
        }
        accessLabel.setText(i18n.t("dialog.operation.access"));
        accessValue.setText(i18n.t("dialog.install.body"));
        if (flow == Flow.UNINSTALL) {
            otherBuilds.setText(i18n.t("dialog.operation.otherBuilds"));
        } else {
            commandLabel.setText(i18n.t("dialog.operation.command"));
            String text = request.commandLine(executable);
            command.setText(text);
            commandTooltip.setText(text);
        }
        fitContent();
    }

    /**
     * The body scroll's preferred height follows the content's unbounded pref height, which can
     * under-count a wrapped line. Pin the content to its height at the real card width so the card
     * grows instead of showing a scrollbar (119-002); re-run on every locale render.
     */
    private void fitContent() {
        if (content != null) {
            content.setPrefHeight(Region.USE_COMPUTED_SIZE);
            content.setPrefHeight(content.prefHeight(CONTENT_WIDTH));
        }
    }

    private String titleText() {
        return flow == Flow.UNINSTALL
                ? i18n.t("dialog.operation.uninstall.title", name)
                : i18n.messages().format(request.dialogTitleRef());
    }

    private String primaryText() {
        return switch (flow) {
            case UNINSTALL -> i18n.t("ports.uninstall");
            case VARIANTS -> i18n.t("inspector.applyVariants");
            case INSTALL -> i18n.t("inspector.install");
        };
    }

    private void accept() {
        accepted = true;
        shell.dismiss();
    }

    private void dismiss() {
        accepted = false;
        shell.dismiss();
    }
}
