package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.MessageRef;
import com.drfits.ports.portsgui.core.PrivilegeOutcome;
import com.drfits.ports.portsgui.ui.I18n;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.control.OverrunStyle;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * One in-window operation sheet (#112): a dimmed layer, a 660 px elevated card with a single
 * header, the exact argv, one progress line, the bounded log card, the inline stop question and
 * the footer verbs. It owns no {@code Stage} or {@code Window}; while collapsed it flips
 * visible/managed/mouse-transparent only, so the log, its scroll position and the follow state
 * survive. FX thread only, except {@link #append(String)} which the streaming sink may call from
 * any thread.
 */
public final class OperationSheet extends StackPane
        implements OperationSheetRelay.Sink, AutoCloseable {

    /** Prototype card width (operation-sheet-prototype.html:442). */
    private static final double CARD_WIDTH = 660;
    /** Room reserved for the layer padding and the top offset (prototype max-height). */
    private static final double CARD_HEIGHT_RESERVE = 96;
    /** `.operation-layer` horizontal padding per side (prototype 442 / plan §G). */
    private static final double LAYER_SIDE_PADDING = 32;
    private static final int DETAIL_MAX = 300;

    private final Pane mount;
    private final I18n i18n;
    private final OperationState state;
    private final BooleanSupplier autoCloseOnSuccess;
    private final OperationConsole console;
    private final ScrollPane card = new ScrollPane();
    private final VBox body = new VBox();
    private final Label titleLabel = new Label();
    private final Label statusLabel = new Label();
    private final Label badge = new Label();
    private final Label commandLabel = new Label();
    private final ProgressBar progress = new ProgressBar();
    private final Label elapsedLabel = new Label();
    private final HBox stopConfirm = new HBox();
    private final Label stopConfirmTitle = new Label();
    private final Label stopConfirmBody = new Label();
    private final Button keepRunning = new Button();
    private final Button confirmStop = new Button();
    private final HBox foot = new HBox();
    private final Button hideButton = new Button();
    private final Label hintLabel = new Label();
    private final Button stopButton = new Button();
    private final Button primaryButton = new Button();
    private HBox head;
    private HBox progressRow;
    private final ReadOnlyStringWrapper elapsed = new ReadOnlyStringWrapper("");
    private final Timeline clock = new Timeline(
            new KeyFrame(Duration.seconds(1), event -> tick()));
    private final InvalidationListener localeListener = observable -> render();
    private final InvalidationListener hiddenListener = observable -> onHiddenChanged();
    private final InvalidationListener mountHeightListener = observable -> sizeCard();
    private final InvalidationListener mountWidthListener = observable -> sizeCard();
    private final EventHandler<KeyEvent> keyFilter = this::onKeyPressed;

    private MessageRef actionRef = MessageRef.empty();
    private MessageRef targetRef = MessageRef.empty();
    private Consumer<String> observer = line -> { };
    private IntConsumer onExit = code -> { };
    private Runnable onDismissed = () -> { };
    private Runnable cancelAction;
    private String commandText = "";
    private String detail = "";
    private PrivilegeOutcome outcome;
    private long startedNanos;
    private int exitCode;
    private Node previousFocus;
    private boolean filterAttached;
    private boolean stopRequested;
    private boolean confirming;
    private boolean opened;
    private boolean completed;
    private boolean disposed;

    public OperationSheet(Pane mount, I18n i18n, OperationState state,
                          BooleanSupplier autoCloseOnSuccess) {
        this.mount = Objects.requireNonNull(mount, "mount");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        this.state = Objects.requireNonNull(state, "state");
        this.autoCloseOnSuccess = autoCloseOnSuccess == null ? () -> false : autoCloseOnSuccess;
        this.console = new OperationConsole(i18n);
        setId("operationSheet");
        getStyleClass().add("operation-sheet-layer");
        setAccessibleRole(AccessibleRole.DIALOG);
        setFocusTraversable(false);
        setVisible(false);
        setManaged(false);
        setMouseTransparent(true);
        build();
        clock.setCycleCount(Timeline.INDEFINITE);
        i18n.locale().addListener(localeListener);
        state.hidden().addListener(hiddenListener);
        mount.heightProperty().addListener(mountHeightListener);
        mount.widthProperty().addListener(mountWidthListener);
    }

    /** Tray or Dock minimised: freeze the elapsed clock and the log batches for a running job. */
    public void windowHidden() {
        if (opened && !completed) {
            clock.pause();
            console.pause();
        }
    }

    /** Window visible again: the job kept running, so the clock and the log pick up where they were. */
    public void windowShown() {
        if (opened && !completed) {
            clock.play();
            console.resume();
        }
    }

    private void build() {
        Region backdrop = new Region();
        backdrop.setId("operationSheetBackdrop");
        backdrop.getStyleClass().add("operation-sheet-backdrop");
        backdrop.setFocusTraversable(false);
        backdrop.setOnMousePressed(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                event.consume();
                onEscape();
            }
        });

        StackPane holder = new StackPane(card);
        holder.getStyleClass().add("operation-layer");
        holder.setAlignment(Pos.TOP_CENTER);
        holder.setPickOnBounds(false);
        holder.setFocusTraversable(false);
        holder.setMinSize(0, 0);

        card.setId("operationSheetCard");
        card.getStyleClass().add("operation-sheet-card");
        card.setFitToWidth(true);
        card.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        card.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        card.setMinWidth(0);
        card.setMinHeight(0);
        card.setPrefWidth(CARD_WIDTH);
        card.setMaxWidth(CARD_WIDTH);
        card.setFocusTraversable(false);
        // Size to content: the viewport pref follows the body and is only clamped when the
        // window is too short for the card (AC-10 / prototype max-height).
        card.setMaxHeight(Region.USE_PREF_SIZE);

        body.setId("operationSheetBody");
        body.getStyleClass().add("operation-sheet-body");
        body.setSpacing(12);
        body.setPadding(new Insets(18, 20, 18, 20));
        body.setMinSize(0, 0);
        card.setContent(body);
        buildHead();
        buildCommand();
        buildProgress();
        buildStopConfirm();
        buildFoot();
        body.getChildren().addAll(head, commandLabel, progressRow, console, stopConfirm, foot);

        getChildren().addAll(backdrop, holder);
    }

    private void buildHead() {
        titleLabel.setId("operationTitle");
        titleLabel.getStyleClass().add("operation-title");
        titleLabel.setMnemonicParsing(false);
        titleLabel.setMinWidth(0);
        titleLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        statusLabel.setId("operationStatus");
        statusLabel.getStyleClass().add("operation-subtitle");
        statusLabel.setMnemonicParsing(false);
        statusLabel.setMinWidth(0);
        statusLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        statusLabel.setVisible(false);
        statusLabel.setManaged(false);
        VBox titleWrap = new VBox(3, titleLabel, statusLabel);
        titleWrap.setMinWidth(0);
        HBox.setHgrow(titleWrap, Priority.ALWAYS);
        badge.setId("operationBadge");
        badge.getStyleClass().add("badge");
        badge.setMnemonicParsing(false);
        badge.setMinWidth(Region.USE_PREF_SIZE);
        badge.setContentDisplay(ContentDisplay.TEXT_ONLY);
        head = new HBox(10, titleWrap, badge);
        head.setId("operationSheetHead");
        head.getStyleClass().add("operation-sheet-head");
        head.setAlignment(Pos.TOP_LEFT);
    }

    private void buildCommand() {
        commandLabel.setId("operationCommand");
        commandLabel.getStyleClass().add("operation-command");
        commandLabel.setMnemonicParsing(false);
        commandLabel.setWrapText(false);
        commandLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        commandLabel.setMinWidth(0);
        commandLabel.setMaxWidth(Double.MAX_VALUE);
        commandLabel.setTooltip(new Tooltip());
    }

    private void buildProgress() {
        progress.setId("operationProgress");
        progress.getStyleClass().add("operation-progress");
        progress.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
        progress.setMaxWidth(Double.MAX_VALUE);
        progress.setMinWidth(0);
        HBox.setHgrow(progress, Priority.ALWAYS);
        elapsedLabel.setId("operationElapsed");
        elapsedLabel.getStyleClass().add("operation-elapsed");
        elapsedLabel.setMinWidth(34);
        elapsedLabel.setAlignment(Pos.CENTER_RIGHT);
        elapsedLabel.textProperty().bind(elapsed);
        progressRow = new HBox(9, progress, elapsedLabel);
        progressRow.setId("operationProgressRow");
        progressRow.getStyleClass().add("operation-progress-row");
        progressRow.setAlignment(Pos.CENTER_LEFT);
    }

    private void buildStopConfirm() {
        stopConfirmTitle.setId("operationStopConfirmTitle");
        stopConfirmTitle.getStyleClass().add("operation-stop-title");
        stopConfirmTitle.setMnemonicParsing(false);
        stopConfirmTitle.setMinWidth(Region.USE_PREF_SIZE);
        stopConfirmBody.setId("operationStopConfirmBody");
        stopConfirmBody.getStyleClass().add("muted");
        stopConfirmBody.setMnemonicParsing(false);
        stopConfirmBody.setWrapText(true);
        stopConfirmBody.setMinWidth(0);
        HBox.setHgrow(stopConfirmBody, Priority.ALWAYS);
        keepRunning.setId("operationKeepRunning");
        keepRunning.setMnemonicParsing(false);
        keepRunning.getStyleClass().add("ghost");
        keepRunning.setDefaultButton(true);
        keepRunning.setMinWidth(Region.USE_PREF_SIZE);
        keepRunning.setOnAction(event -> cancelStopConfirmation());
        confirmStop.setId("operationStopConfirmStop");
        confirmStop.getStyleClass().add("accent");
        confirmStop.setMnemonicParsing(false);
        confirmStop.setDefaultButton(false);
        confirmStop.setMinWidth(Region.USE_PREF_SIZE);
        confirmStop.setOnAction(event -> confirmStop());
        stopConfirm.setId("operationStopConfirm");
        stopConfirm.getStyleClass().add("operation-stop-confirm");
        stopConfirm.setAlignment(Pos.CENTER_LEFT);
        stopConfirm.getChildren().addAll(stopConfirmTitle, stopConfirmBody, keepRunning, confirmStop);
        stopConfirm.setVisible(false);
        stopConfirm.setManaged(false);
    }

    private void buildFoot() {
        hideButton.setId("operationHide");
        hideButton.setMnemonicParsing(false);
        hideButton.getStyleClass().add("ghost");
        hideButton.setOnAction(event -> collapse());
        hintLabel.setId("operationHint");
        hintLabel.getStyleClass().add("operation-hint");
        hintLabel.setMnemonicParsing(false);
        hintLabel.setMinWidth(0);
        hintLabel.setTextOverrun(OverrunStyle.ELLIPSIS);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        stopButton.setId("operationStop");
        stopButton.setMnemonicParsing(false);
        stopButton.getStyleClass().add("ghost");
        stopButton.setOnAction(event -> requestStopConfirmation());
        primaryButton.setId("operationPrimary");
        primaryButton.getStyleClass().add("accent");
        primaryButton.setMnemonicParsing(false);
        primaryButton.setOnAction(event -> dismiss());
        foot.setId("operationFoot");
        foot.getStyleClass().add("operation-foot");
        foot.setAlignment(Pos.CENTER_RIGHT);
        foot.getChildren().addAll(hideButton, spacer, hintLabel, stopButton, primaryButton);
    }

    /** Starts a run; {@code false} while another run is live or the sheet is disposed (AC-25). */
    @Override
    public boolean open(OperationRun run) {
        if (disposed || run == null) {
            return false;
        }
        if (opened && outcome == null) {
            return false;
        }
        actionRef = run.action();
        targetRef = run.target();
        observer = run.observer();
        onExit = run.onExit();
        onDismissed = run.onDismissed() == null ? () -> { } : run.onDismissed();
        cancelAction = run.cancel();
        commandText = OperationCommandText.format(run.executable(), run.commands());
        stopRequested = false;
        confirming = false;
        completed = false;
        outcome = null;
        detail = "";
        exitCode = 0;
        startedNanos = System.nanoTime();
        opened = true;
        console.setLineConsumer(observer);
        elapsed.set(OperationSheetFormat.running(0L));
        render();
        mountIntoLayer();
        console.start();
        clock.playFromStart();
        revealNode();
        return true;
    }

    /** One streamed output line; safe from any thread, rendered in 250 ms batches. */
    @Override
    public void append(String line) {
        if (!opened || line == null) {
            return;
        }
        console.append(line);
    }

    /**
     * Stops the feed, delivers every buffered line and the exit hook, freezes the clock and
     * renders the result. Auto-close on a clean exit wins and dismisses without success chrome.
     */
    @Override
    public void complete(PrivilegeOutcome result, int code, String message) {
        if (!opened || completed) {
            return;
        }
        completed = true;
        console.flushNow();
        onExit.accept(code);
        outcome = result == null ? PrivilegeOutcome.FAILED : result;
        exitCode = code;
        detail = message == null ? "" : message;
        clock.stop();
        elapsed.set(OperationSheetFormat.finished(System.nanoTime() - startedNanos));
        if (outcome == PrivilegeOutcome.SUCCEEDED && exitCode == 0
                && autoCloseOnSuccess.getAsBoolean()) {
            dismiss();
            return;
        }
        render();
        if (state.hidden().get()) {
            state.show();
        }
    }

    /** Hide to Background, Escape and a backdrop press while running all collapse here. */
    public void collapse() {
        if (!opened || outcome != null) {
            return;
        }
        state.hide();
    }

    /** Status-bar {@code Show} and a completion while collapsed reopen the same mounted node. */
    public void expand() {
        if (!opened) {
            return;
        }
        if (state.hidden().get()) {
            state.show();
        } else {
            revealNode();
        }
    }

    /**
     * Overlay Escape layer: {@code false} when the sheet is collapsed or absent, so a toast keeps
     * its turn; {@code true} when Escape collapsed the run or dismissed the result/confirm.
     */
    public boolean handleEscape() {
        if (!opened || disposed || !isVisible()) {
            return false;
        }
        onEscape();
        return true;
    }    /** Ticking {@code m:ss} while running, the frozen {@code 18.4s} after completion. */
    public ReadOnlyStringProperty elapsedText() {
        return elapsed.getReadOnlyProperty();
    }

    @Override
    public void close() {
        if (disposed) {
            return;
        }
        disposed = true;
        opened = false;
        completed = true;
        clock.stop();
        i18n.locale().removeListener(localeListener);
        state.hidden().removeListener(hiddenListener);
        mount.heightProperty().removeListener(mountHeightListener);
        mount.widthProperty().removeListener(mountWidthListener);
        detachKeyFilter();
        console.close();
        unmount();
        state.dismiss();
    }

    /** Same as {@link #close()}; marshals to the FX thread when teardown calls it elsewhere. */
    public void dispose() {
        if (Platform.isFxApplicationThread()) {
            close();
        } else {
            Platform.runLater(this::close);
        }
    }

    private void tick() {
        if (!opened || outcome != null) {
            return;
        }
        elapsed.set(OperationSheetFormat.running(System.nanoTime() - startedNanos));
    }

    private void requestStopConfirmation() {
        if (!opened || outcome != null || cancelAction == null || stopRequested) {
            return;
        }
        confirming = true;
        render();
        Platform.runLater(keepRunning::requestFocus);
    }

    private void cancelStopConfirmation() {
        if (!confirming) {
            return;
        }
        confirming = false;
        render();
        Platform.runLater(() -> {
            if (stopButton.isVisible()) {
                stopButton.requestFocus();
            }
        });
    }

    /** One-shot user stop; the process result owns the final canceled chrome. */
    private void confirmStop() {
        if (!confirming || stopRequested || outcome != null) {
            return;
        }
        stopRequested = true;
        confirming = false;
        render();
        Runnable hook = cancelAction;
        if (hook != null) {
            hook.run();
        }
    }

    private void dismiss() {
        if (!opened) {
            return;
        }
        opened = false;
        completed = true;
        confirming = false;
        clock.stop();
        console.flushNow();
        detachKeyFilter();
        unmount();
        state.dismiss();
        onDismissed.run();
        restoreFocus();
    }

    private void onHiddenChanged() {
        if (!opened || disposed) {
            return;
        }
        if (state.hidden().get()) {
            hideNode();
        } else {
            revealNode();
        }
    }

    private void hideNode() {
        detachKeyFilter();
        setVisible(false);
        setManaged(false);
        setMouseTransparent(true);
        restoreFocus();
    }

    private void revealNode() {
        setVisible(true);
        setManaged(true);
        setMouseTransparent(false);
        attachKeyFilter();
        if (previousFocus == null) {
            captureFocus();
        }
        // Force the card's skin before the first pulse, so the scroll viewport is reachable by a
        // selector lookup on the very frame the sheet opens.
        applyCss();
        layout();
        sizeCard();
        Platform.runLater(this::requestInitialFocus);
    }

    private void mountIntoLayer() {
        if (getParent() != mount) {
            mount.getChildren().setAll(this);
        }
    }

    private void unmount() {
        if (getParent() instanceof Pane parent) {
            parent.getChildren().remove(this);
        }
        setVisible(false);
        setManaged(false);
        setMouseTransparent(true);
    }

    private void attachKeyFilter() {
        if (!filterAttached) {
            addEventFilter(KeyEvent.KEY_PRESSED, keyFilter);
            filterAttached = true;
        }
    }

    private void detachKeyFilter() {
        if (filterAttached) {
            removeEventFilter(KeyEvent.KEY_PRESSED, keyFilter);
            filterAttached = false;
        }
    }

    private void captureFocus() {
        Scene scene = getScene();
        previousFocus = scene == null ? null : scene.getFocusOwner();
    }

    private void restoreFocus() {
        Node node = previousFocus;
        previousFocus = null;
        if (node != null && node.getScene() != null) {
            node.requestFocus();
        }
    }

    private void requestInitialFocus() {
        if (!opened || getScene() == null) {
            return;
        }
        if (confirming) {
            keepRunning.requestFocus();
        } else if (hideButton.isVisible()) {
            hideButton.requestFocus();
        } else if (primaryButton.isVisible()) {
            primaryButton.requestFocus();
        }
    }

    private void onKeyPressed(KeyEvent event) {
        if (event.isConsumed()) {
            // The scene-level overlay layer already answered Escape for this sheet.
            return;
        }
        if (event.getCode() == KeyCode.ESCAPE) {
            event.consume();
            onEscape();
            return;
        }
        if (event.getCode() == KeyCode.TAB) {
            cycleFocus(event.isShiftDown());
            event.consume();
        }
    }

    private void onEscape() {
        if (confirming) {
            cancelStopConfirmation();
        } else if (outcome == null) {
            collapse();
        } else {
            dismiss();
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
        Node content = card.getContent();
        if (content != null) {
            collect(content, collected);
        }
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

    private void render() {
        String title = textOf(actionRef);
        if (title.isBlank()) {
            title = textOf(targetRef);
        }
        titleLabel.setText(title);
        setAccessibleText(title);

        boolean running = outcome == null;
        String statusText = running
                ? i18n.t(stopRequested ? "operation.status.stopping" : "status.runningOperation")
                : outcome == PrivilegeOutcome.FAILED ? firstLine(detail) : "";
        boolean showStatus = !statusText.isBlank();
        statusLabel.setText(showStatus ? statusText : "");
        statusLabel.setVisible(showStatus);
        statusLabel.setManaged(showStatus);

        badge.getStyleClass().removeAll("badge-neutral", "badge-success", "badge-danger");
        if (running) {
            badge.setText(i18n.t("operation.status.running"));
            badge.getStyleClass().add("badge-neutral");
        } else {
            switch (outcome) {
                case SUCCEEDED -> {
                    badge.setText(i18n.t("operation.status.succeeded"));
                    badge.getStyleClass().add("badge-success");
                }
                case FAILED -> {
                    badge.setText(i18n.t("operation.status.failed"));
                    badge.getStyleClass().add("badge-danger");
                }
                case CANCELED -> {
                    badge.setText(i18n.t("operation.status.canceled"));
                    badge.getStyleClass().add("badge-neutral");
                }
            }
        }

        boolean hasCommand = !commandText.isBlank();
        String commandLine = hasCommand ? "$ " + commandText : "";
        commandLabel.setText(commandLine);
        commandLabel.setAccessibleText(commandLine);
        if (commandLabel.getTooltip() != null) {
            commandLabel.getTooltip().setText(commandText);
        }
        commandLabel.setVisible(hasCommand);
        commandLabel.setManaged(hasCommand);

        progress.getStyleClass().removeAll("operation-progress-success",
                "operation-progress-danger", "operation-progress-neutral");
        progress.setProgress(running
                ? ProgressBar.INDETERMINATE_PROGRESS
                : outcome == PrivilegeOutcome.SUCCEEDED ? 1.0 : 0.0);
        if (!running) {
            if (outcome == PrivilegeOutcome.SUCCEEDED) {
                progress.getStyleClass().add("operation-progress-success");
            } else if (outcome == PrivilegeOutcome.FAILED) {
                progress.getStyleClass().add("operation-progress-danger");
            } else {
                progress.getStyleClass().add("operation-progress-neutral");
            }
        }
        elapsedLabel.getStyleClass().removeAll("operation-elapsed-success",
                "operation-elapsed-danger");
        if (!running && outcome == PrivilegeOutcome.SUCCEEDED) {
            elapsedLabel.getStyleClass().add("operation-elapsed-success");
        } else if (!running && outcome == PrivilegeOutcome.FAILED) {
            elapsedLabel.getStyleClass().add("operation-elapsed-danger");
        }

        hideButton.setText(i18n.t("operation.hideToBackground"));
        hideButton.setVisible(running);
        hideButton.setManaged(running);
        hintLabel.setText(i18n.t("operation.hintRunning"));
        hintLabel.setVisible(running);
        hintLabel.setManaged(running);
        boolean stopOffered = running && cancelAction != null && !confirming;
        stopButton.setText(i18n.t(stopRequested ? "operation.stopping" : "operation.stop"));
        stopButton.setDisable(stopRequested);
        stopButton.setVisible(stopOffered);
        stopButton.setManaged(stopOffered);
        boolean finished = !running;
        primaryButton.setText(i18n.t(outcome == PrivilegeOutcome.SUCCEEDED
                ? "operation.done"
                : "operation.close"));
        primaryButton.setVisible(finished);
        primaryButton.setManaged(finished);
        primaryButton.setDefaultButton(finished);

        stopConfirmTitle.setText(i18n.t("operation.stopConfirmTitle"));
        stopConfirmBody.setText(i18n.t("operation.stopConfirmBody"));
        keepRunning.setText(i18n.t("operation.keepRunning"));
        confirmStop.setText(i18n.t("operation.stop"));
        stopConfirm.setVisible(confirming);
        stopConfirm.setManaged(confirming);
        foot.setVisible(!confirming);
        foot.setManaged(!confirming);
        sizeCard();
    }

    /** Clamps the card viewport to the body's pref height, measured at the real content width. */
    private void sizeCard() {
        if (!opened) {
            return;
        }
        double available = mount.getHeight() - CARD_HEIGHT_RESERVE;
        double contentWidth = Math.min(CARD_WIDTH, mount.getWidth() - LAYER_SIDE_PADDING * 2);
        if (contentWidth <= 0) {
            contentWidth = CARD_WIDTH;
        }
        double content = body.prefHeight(contentWidth - 2);
        card.setPrefViewportHeight(available > 0 ? Math.min(content, available) : content);
    }

    private String firstLine(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        for (String line : text.split("\n")) {
            String stripped = line.strip();
            if (!stripped.isEmpty()) {
                return stripped.length() <= DETAIL_MAX
                        ? stripped
                        : stripped.substring(0, DETAIL_MAX - 1) + "…";
            }
        }
        return "";
    }

    private String textOf(MessageRef ref) {
        MessageRef safe = ref == null ? MessageRef.empty() : ref;
        return safe.format(i18n.messages());
    }
}
