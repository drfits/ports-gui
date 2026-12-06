package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.components.ModalShell;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;

import java.net.URL;
import java.util.List;
import java.util.Objects;

/**
 * Code-built About card (#116): compact 420 px sheet with the hero owning the only title, three
 * fact rows, a plain credit, a quiet copyright and a labelled repository link. One instance per
 * controller: a second {@link #show} updates and re-focuses the open card, and closing releases it
 * so the next open starts clean. FX thread only; nothing here starts a process.
 */
public final class AboutDialog {

    private static final String ICON_RESOURCE =
            "/com/drfits/ports/portsgui/icons/app-icon-256.png";
    private static final double ICON_SIZE = 64;
    private static final double CARD_WIDTH = 420;

    private final ModalRelay modals;
    private final UrlOpener urlOpener;
    private ModalShell shell;
    private Label nameLabel;
    private Label versionLabel;
    private Label macPortsLabel;
    private Label systemLabel;
    private Label themeLabel;
    private Label macPortsValue;
    private Label macPortsPrefix;
    private Label macPortsTail;
    private Label systemValue;
    private Label themeValue;
    private Label noteLabel;
    private Label copyrightLabel;
    private Hyperlink repositoryLink;
    private VBox body;

    public AboutDialog(ModalRelay modals, UrlOpener urlOpener) {
        this.modals = Objects.requireNonNull(modals, "modals");
        this.urlOpener = Objects.requireNonNull(urlOpener, "urlOpener");
    }

    /** Shows the card or updates and re-focuses the already-open one. */
    public void show(AboutModel.Info info) {
        Objects.requireNonNull(info, "info");
        if (isShowing()) {
            update(info);
            shell.requestFocus();
            return;
        }
        ModalShell created = build(info);
        if (!modals.show(created)) {
            return;
        }
        shell = created;
        created.requestFocus();
    }

    /** Re-applies localized copy to the open card; a closed dialog stays untouched. */
    public void update(AboutModel.Info info) {
        Objects.requireNonNull(info, "info");
        if (!isShowing()) {
            return;
        }
        apply(shell, info);
    }

    private void apply(ModalShell target, AboutModel.Info info) {
        target.title(info.title());
        nameLabel.setText(info.name());
        versionLabel.setText(info.versionLine());
        AboutModel.Row macPorts = info.rows().get(0);
        AboutModel.Row system = info.rows().get(1);
        AboutModel.Row theme = info.rows().get(2);
        macPortsLabel.setText(macPorts.label());
        macPortsValue.setText(macPorts.value());
        segment(macPortsPrefix, macPorts.mono());
        segment(macPortsTail, macPorts.tail());
        systemLabel.setText(system.label());
        systemValue.setText(system.text());
        themeLabel.setText(theme.label());
        themeValue.setText(theme.text());
        noteLabel.setText(info.note());
        copyrightLabel.setText(info.copyright());
        repositoryLink.setText(info.repositoryLabel());
        repositoryLink.setAccessibleText(info.repositoryLabel());
        target.actionText("aboutClose", info.closeLabel());
        fitBodyHeight(body);
    }

    public boolean isShowing() {
        return shell != null && !shell.isDismissed() && shell.getParent() != null;
    }

    public void hide() {
        ModalShell current = shell;
        if (current != null) {
            current.dismiss();
        }
    }

    private ModalShell build(AboutModel.Info info) {
        nameLabel = new Label(info.name());
        nameLabel.setId("aboutName");
        nameLabel.getStyleClass().add("about-hero-name");
        nameLabel.setMnemonicParsing(false);

        versionLabel = new Label(info.versionLine());
        versionLabel.setId("aboutVersion");
        versionLabel.getStyleClass().add("about-hero-version");

        HBox hero = new HBox(14, icon(), new VBox(3, nameLabel, versionLabel));
        hero.getStyleClass().add("about-hero");
        hero.setAlignment(Pos.CENTER_LEFT);

        GridPane facts = facts();

        noteLabel = new Label();
        noteLabel.setId("aboutNote");
        noteLabel.getStyleClass().add("about-credit");
        noteLabel.setWrapText(true);
        noteLabel.setMaxWidth(Double.MAX_VALUE);

        copyrightLabel = new Label();
        copyrightLabel.setId("aboutCopyright");
        copyrightLabel.getStyleClass().add("about-credit-quiet");
        copyrightLabel.setWrapText(true);
        copyrightLabel.setMaxWidth(Double.MAX_VALUE);

        repositoryLink = new Hyperlink();
        repositoryLink.setId("aboutLink");
        repositoryLink.setMnemonicParsing(false);
        repositoryLink.getStyleClass().add("about-link");
        Node glyph = Icons.of(Feather.EXTERNAL_LINK);
        glyph.setId("aboutLinkGlyph");
        repositoryLink.setGraphic(glyph);
        repositoryLink.setOnAction(event -> urlOpener.open(AboutModel.REPOSITORY));

        VBox body = new VBox(hero, facts, noteLabel, copyrightLabel, repositoryLink);
        body.setId("aboutRoot");
        body.getStyleClass().add("about-body");
        VBox.setMargin(facts, new Insets(20, 0, 0, 0));
        VBox.setMargin(noteLabel, new Insets(16, 0, 0, 0));
        VBox.setMargin(copyrightLabel, new Insets(10, 0, 0, 0));
        VBox.setMargin(repositoryLink, new Insets(14, 0, 0, 0));
        body.widthProperty().addListener((obs, old, width) -> fitBodyHeight(body));
        this.body = body;

        ModalShell built = new ModalShell("aboutShell", info.title());
        built.card().setPrefWidth(CARD_WIDTH);
        built.card().setMaxWidth(CARD_WIDTH);
        built.card().getStyleClass().add("about-card");
        Node header = Objects.requireNonNull(built.card().lookup("#aboutShellTitle"),
                "the shell header title must exist");
        header.setVisible(false);
        header.setManaged(false);
        built.content(body);
        built.actions(List.of(
                ModalShell.Action.secondary("aboutClose", info.closeLabel(), built::dismiss, true)));
        built.onClose(() -> {
            if (shell == built) {
                shell = null;
            }
        });
        apply(built, info);
        return built;
    }

    private GridPane facts() {
        macPortsLabel = rowLabel("aboutMacPortsLabel");
        systemLabel = rowLabel("aboutSystemLabel");
        themeLabel = rowLabel("aboutThemeLabel");
        macPortsValue = valueLabel("aboutMacPortsValue");
        macPortsPrefix = valueLabel("aboutMacPortsPrefix");
        macPortsPrefix.getStyleClass().add("mono");
        macPortsTail = valueLabel("aboutMacPortsTail");
        systemValue = valueLabel("aboutSystemValue");
        themeValue = valueLabel("aboutThemeValue");

        GridPane facts = new GridPane();
        facts.setId("aboutFacts");
        facts.getStyleClass().add("about-facts");
        facts.setHgap(12);
        facts.setVgap(6);
        ColumnConstraints labels = new ColumnConstraints(88);
        labels.setMinWidth(88);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        facts.getColumnConstraints().addAll(labels, values);
        facts.add(macPortsLabel, 0, 0);
        facts.add(valueBox("aboutMacPorts", macPortsValue, macPortsPrefix, macPortsTail), 1, 0);
        facts.add(systemLabel, 0, 1);
        facts.add(valueBox("aboutSystem", systemValue), 1, 1);
        facts.add(themeLabel, 0, 2);
        facts.add(valueBox("aboutTheme", themeValue), 1, 2);
        return facts;
    }

    private static Label rowLabel(String id) {
        Label label = new Label();
        label.setId(id);
        label.getStyleClass().add("about-row-label");
        return label;
    }

    private static Label valueLabel(String id) {
        Label label = new Label();
        label.setId(id);
        label.getStyleClass().add("about-row-value");
        label.setWrapText(true);
        label.setMinWidth(0);
        return label;
    }

    private static HBox valueBox(String id, Label... labels) {
        HBox box = new HBox(labels);
        box.setId(id);
        box.getStyleClass().add("about-row-value-box");
        box.setAlignment(Pos.BASELINE_LEFT);
        box.setSpacing(0);
        box.setMinWidth(0);
        return box;
    }

    /** A blank segment takes no room, so only the present part of the template renders. */
    private static void segment(Label label, String text) {
        boolean show = text != null && !text.isBlank();
        label.setText(show ? text : "");
        label.setVisible(show);
        label.setManaged(show);
    }

    /**
     * The shell sizes the card from the body's preferred height measured at an unbounded width, so
     * wrapped lines would fall outside the viewport. Pin the height measured at the real width
     * instead; an unchanged requirement keeps the card content-sized without a scrollbar.
     */
    private static void fitBodyHeight(VBox body) {
        double width = body.getWidth();
        if (width > 0) {
            body.setPrefHeight(body.prefHeight(width));
        }
    }

    private static ImageView icon() {
        ImageView view = new ImageView();
        view.setId("aboutIcon");
        view.getStyleClass().add("about-icon");
        view.setFitWidth(ICON_SIZE);
        view.setFitHeight(ICON_SIZE);
        view.setPreserveRatio(true);
        URL url = AboutDialog.class.getResource(ICON_RESOURCE);
        if (url != null) {
            view.setImage(new Image(url.toExternalForm(), ICON_SIZE, ICON_SIZE, true, true));
        }
        return view;
    }
}
