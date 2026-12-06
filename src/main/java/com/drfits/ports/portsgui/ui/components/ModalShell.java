package com.drfits.ports.portsgui.ui.components;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Shared modal card (#88): dimmed backdrop, rounded elevated card, header with title and optional
 * subtitle, scrollable body and a footer with macOS button order. Escape, a backdrop press and the
 * footer dismiss verb dismiss it once; Tab stays inside the card; closing returns focus to the
 * control that opened it. Callers supply localized text, ids and actions. FX thread only.
 */
public final class ModalShell extends StackPane {

    /** Overlay gutter around the card; the card may grow to the window minus twice this. */
    private static final double HOLDER_PADDING = 40;
    private static final double CARD_MAX_WIDTH = 560;
    private static final double CARD_PREF_WIDTH = 520;
    /** Room reserved for the holder padding, header, footer and card spacing. */
    private static final double BODY_CHROME = 240;
    private static final double MIN_BODY_HEIGHT = 120;

    /** One footer action. {@code primary} adds the accent style; order is secondary then primary. */
    public record Action(String id, String text, Runnable onAction, boolean primary,
                         boolean defaultButton) {

        public static Action secondary(String id, String text, Runnable onAction,
                                       boolean defaultButton) {
            return new Action(id, text, onAction, false, defaultButton);
        }

        public static Action primary(String id, String text, Runnable onAction) {
            return new Action(id, text, onAction, true, false);
        }
    }

    private final String shellId;
    private final VBox card = new VBox();
    private final VBox headings = new VBox(3);
    private final Label titleLabel = new Label();
    private final Label subtitleLabel = new Label();
    private final ScrollPane bodyScroll = new BodyScrollPane();
    private final HBox footer = new HBox(8);
    private final Region footerSpacer = new Region();
    private final List<Action> actions = new ArrayList<>(3);

    private Node footerLeading;
    private Node initialFocus;
    private Runnable onClose;
    private Runnable onDismissed;
    private Node previousFocus;
    private Scene attachedScene;
    private EventHandler<KeyEvent> keyFilter;
    private boolean dismissed;

    public ModalShell(String shellId, String title) {
        this.shellId = Objects.requireNonNull(shellId, "shellId");
        setId(shellId);
        getStyleClass().add("modal-layer");
        setAlignment(Pos.CENTER);
        setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        setFocusTraversable(false);
        setAccessibleRole(AccessibleRole.DIALOG);
        setAccessibleText(Objects.requireNonNull(title, "title"));

        Region backdrop = new Region();
        backdrop.setId(shellId + "Backdrop");
        backdrop.getStyleClass().add("modal-backdrop");
        backdrop.setFocusTraversable(false);
        backdrop.setOnMousePressed(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                event.consume();
                dismiss();
            }
        });

        StackPane holder = new StackPane(card);
        holder.getStyleClass().add("modal-holder");
        holder.setPadding(new Insets(HOLDER_PADDING));
        holder.setAlignment(Pos.CENTER);
        holder.setPickOnBounds(false);
        holder.setFocusTraversable(false);

        getChildren().addAll(backdrop, holder);
        buildCard(title);
    }

    private void buildCard(String title) {
        card.setId(shellId + "Card");
        card.getStyleClass().add("modal-card");
        card.setMaxWidth(CARD_MAX_WIDTH);
        card.setPrefWidth(CARD_PREF_WIDTH);
        card.setMaxHeight(Region.USE_PREF_SIZE);

        titleLabel.setId(shellId + "Title");
        titleLabel.getStyleClass().add("modal-title");
        titleLabel.setText(title);
        titleLabel.setWrapText(true);
        titleLabel.setMnemonicParsing(false);

        subtitleLabel.setId(shellId + "Subtitle");
        subtitleLabel.getStyleClass().add("modal-subtitle");
        subtitleLabel.setWrapText(true);
        subtitleLabel.setMnemonicParsing(false);
        subtitleLabel.setVisible(false);
        subtitleLabel.setManaged(false);
        headings.getChildren().addAll(titleLabel, subtitleLabel);
        headings.setId(shellId + "Head");
        headings.getStyleClass().add("modal-head");

        bodyScroll.setId(shellId + "Body");
        bodyScroll.getStyleClass().add("modal-body");
        bodyScroll.setFitToWidth(true);
        bodyScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        bodyScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        bodyScroll.setMinHeight(0);
        bodyScroll.setMaxWidth(Double.MAX_VALUE);
        bodyScroll.setFocusTraversable(false);
        bodyScroll.maxHeightProperty().bind(Bindings.max(MIN_BODY_HEIGHT,
                heightProperty().subtract(BODY_CHROME)));
        // A wrapped body measured at -1 width reports a shorter pref height than the same body
        // measured at the real viewport width, so the card used to be sized one line short and
        // opened with a scrollbar. Bind the pref height to the content's height at the width it
        // will actually get; the max binding above still caps tall sheets and keeps the bar.
        bodyScroll.prefHeightProperty().bind(Bindings.createDoubleBinding(() -> {
            Node content = bodyScroll.getContent();
            double width = bodyScroll.getViewportBounds().getWidth();
            return content == null ? 0 : content.prefHeight(width > 0 ? width : -1);
        }, bodyScroll.viewportBoundsProperty(), bodyScroll.contentProperty()));
        VBox.setVgrow(bodyScroll, Priority.ALWAYS);

        footer.setId(shellId + "Foot");
        footer.getStyleClass().add("modal-foot");
        footer.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);

        card.getChildren().addAll(headings, bodyScroll, footer);
        rebuildFooter();

        sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null) {
                attachTo(scene);
            }
        });
    }

    /** Title shown in the header; the accessible name follows it. */
    public ModalShell title(String text) {
        titleLabel.setText(text);
        setAccessibleText(text);
        return this;
    }

    /** Optional supporting line under the title; {@code null} or blank hides it. */
    public ModalShell subtitle(String text) {
        boolean show = text != null && !text.isBlank();
        subtitleLabel.setText(show ? text : "");
        subtitleLabel.setVisible(show);
        subtitleLabel.setManaged(show);
        return this;
    }

    /** Replaces the label of an already-added footer action (live locale switch). */
    public ModalShell actionText(String id, String text) {
        for (Node node : footer.getChildren()) {
            if (node instanceof Button button && id.equals(button.getId())) {
                button.setText(text);
            }
        }
        return this;
    }

    /** Replaces the scrollable body. The caller owns the node id and content. */
    public ModalShell content(Node body) {
        bodyScroll.setContent(body);
        return this;
    }

    /** Optional node at the leading edge of the footer, before the actions. */
    public ModalShell footerLeading(Node node) {
        footerLeading = node;
        rebuildFooter();
        return this;
    }

    /** Footer actions; secondaries keep their order, primaries follow, macOS style. */
    public ModalShell actions(List<Action> next) {
        actions.clear();
        if (next != null) {
            actions.addAll(next);
        }
        rebuildFooter();
        return this;
    }

    /** Receives focus when the shell opens; defaults to the first footer control. */
    public ModalShell initialFocus(Node node) {
        initialFocus = node;
        return this;
    }

    /** Runs once after the shell is unmounted; used for the caller's result. */
    public ModalShell onClose(Runnable callback) {
        onClose = callback;
        return this;
    }

    /** Host bookkeeping; at most one caller. */
    void setOnDismissed(Runnable callback) {
        onDismissed = callback;
    }

    public boolean isDismissed() {
        return dismissed;
    }

    /** Unmounts the shell, restores focus and fires {@code onClose} exactly once. */
    public void dismiss() {
        if (dismissed) {
            return;
        }
        dismissed = true;
        Node restore = previousFocus;
        previousFocus = null;
        if (attachedScene != null && keyFilter != null) {
            attachedScene.removeEventFilter(KeyEvent.KEY_PRESSED, keyFilter);
            keyFilter = null;
            attachedScene = null;
        }
        if (getParent() instanceof Pane pane) {
            pane.getChildren().remove(this);
        }
        if (restore != null && restore.getScene() != null) {
            restore.requestFocus();
        }
        if (onDismissed != null) {
            onDismissed.run();
        }
        if (onClose != null) {
            onClose.run();
        }
    }

    /** Test seam: the card root. */
    public Region card() {
        return card;
    }

    private void rebuildFooter() {
        footer.getChildren().clear();
        if (footerLeading != null) {
            footer.getChildren().add(footerLeading);
        }
        footer.getChildren().add(footerSpacer);
        for (Action action : actions) {
            if (!action.primary()) {
                footer.getChildren().add(button(action));
            }
        }
        for (Action action : actions) {
            if (action.primary()) {
                footer.getChildren().add(button(action));
            }
        }
    }

    private static Button button(Action action) {
        Button button = new Button(action.text());
        button.setId(action.id());
        button.setMnemonicParsing(false);
        button.setDefaultButton(action.defaultButton());
        if (action.primary()) {
            button.getStyleClass().add("accent");
        }
        button.setOnAction(event -> {
            if (action.onAction() != null) {
                action.onAction().run();
            }
        });
        return button;
    }

    private void attachTo(Scene scene) {
        if (attachedScene == scene || dismissed) {
            return;
        }
        attachedScene = scene;
        previousFocus = scene.getFocusOwner();
        keyFilter = this::onKeyPressed;
        addEventFilter(KeyEvent.KEY_PRESSED, keyFilter);
        Platform.runLater(this::requestInitialFocus);
    }

    private void requestInitialFocus() {
        if (dismissed || getScene() == null) {
            return;
        }
        Node target = initialFocus != null && viable(initialFocus)
                ? initialFocus
                : firstFooterFocus();
        if (target == null) {
            List<Node> focusables = focusables();
            target = focusables.isEmpty() ? null : focusables.get(0);
        }
        if (target != null) {
            target.requestFocus();
        }
    }

    private Node firstFooterFocus() {
        for (Node node : footer.getChildren()) {
            if (viable(node)) {
                return node;
            }
        }
        return null;
    }

    private void onKeyPressed(KeyEvent event) {
        if (event.getCode() == KeyCode.ESCAPE) {
            event.consume();
            dismiss();
            return;
        }
        if (event.getCode() == KeyCode.TAB) {
            cycleFocus(event.isShiftDown());
            event.consume();
        }
    }

    private void cycleFocus(boolean backward) {
        List<Node> focusables = focusables();
        if (focusables.isEmpty()) {
            return;
        }
        Node owner = getScene() == null ? null : getScene().getFocusOwner();
        int index = owner == null ? -1 : focusables.indexOf(owner);
        int next;
        if (index < 0) {
            next = backward ? focusables.size() - 1 : 0;
        } else {
            int size = focusables.size();
            next = ((index + (backward ? -1 : 1)) % size + size) % size;
        }
        focusables.get(next).requestFocus();
    }

    private List<Node> focusables() {
        List<Node> collected = new ArrayList<>(8);
        collect(card, collected);
        return collected;
    }

    private static void collect(Node node, List<Node> into) {
        if (!node.isVisible() || !node.isManaged()) {
            return;
        }
        if (node.isFocusTraversable() && !node.isDisabled() && !into.contains(node)) {
            into.add(node);
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collect(child, into);
            }
        }
        if (node instanceof ScrollPane scroll && scroll.getContent() != null) {
            collect(scroll.getContent(), into);
        }
    }

    private static boolean viable(Node node) {
        return node != null && node.getScene() != null && node.isVisible()
                && node.isFocusTraversable() && !node.isDisabled();
    }

    /**
     * Body viewport whose preferred height is measured at the width it will really get. A plain
     * {@code ScrollPane} asks the content for its pref height at {@code -1}, where wrapped labels
     * assume one line; the card then opened one line short and showed a scrollbar. The override
     * keeps the normal {@code maxHeight} cap, so a genuinely tall sheet still scrolls.
     */
    private static final class BodyScrollPane extends ScrollPane {

        private double measuredContentHeight = -1;

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            Node content = getContent();
            if (content == null) {
                return;
            }
            double width = getViewportBounds().getWidth();
            if (width <= 0) {
                return;
            }
            double pref = content.prefHeight(width);
            if (measuredContentHeight >= 0 && Math.abs(pref - measuredContentHeight) > 0.5) {
                // The content's children changed size without changing the viewport, and a
                // ScrollPane does not forward that to the card's pref height. Ask the card to
                // measure again so it grows or shrinks with the body instead of clipping it.
                requestParentLayout();
            }
            measuredContentHeight = pref;
        }

        @Override
        protected double computePrefHeight(double width) {
            Node content = getContent();
            if (content == null) {
                return super.computePrefHeight(width);
            }
            Insets insets = getInsets();
            double available = width - insets.getLeft() - insets.getRight();
            if (available <= 0) {
                available = getViewportBounds().getWidth();
            }
            if (available <= 0) {
                return super.computePrefHeight(width);
            }
            return content.prefHeight(available) + insets.getTop() + insets.getBottom();
        }
    }
}
