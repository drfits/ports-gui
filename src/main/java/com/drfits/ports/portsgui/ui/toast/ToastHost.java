package com.drfits.ports.portsgui.ui.toast;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bottom-left overlay that renders at most {@link ToastQueue#CAPACITY} toasts. Mounted by the
 * shell outside the route host, so navigation never loses a toast and the status bar keeps its
 * geometry. Non-sticky toasts auto-dismiss; hover pauses their timer, a click dismisses at once.
 * FX thread only; no static state and no collection larger than the queue cap.
 */
public final class ToastHost extends VBox implements ToastRelay.Sink {

    /** Prototype timing: long enough to read, short enough to leave the corner free. */
    static final Duration DEFAULT_AUTO_DISMISS = Duration.millis(3500);

    private static final double MAX_TOAST_WIDTH = 360;
    private static final double MAX_TEXT_WIDTH = 320;
    private static final double ICON_SIZE = 13;
    private static final double SPINNER_SIZE = 14;

    private final ToastQueue queue = new ToastQueue();
    private final Map<String, HBox> nodes = new LinkedHashMap<>(ToastQueue.CAPACITY);
    private final Map<String, PauseTransition> timers =
            new LinkedHashMap<>(ToastQueue.CAPACITY);
    private Duration autoDismiss = DEFAULT_AUTO_DISMISS;

    /** FXML entry point. */
    public ToastHost() {
        getStyleClass().add("toast-wrap");
        setAlignment(Pos.BOTTOM_LEFT);
        setSpacing(7);
        setPickOnBounds(false);
        setFillWidth(false);
        setFocusTraversable(false);
    }

    /** Test and future-settings seam: how long a non-sticky toast stays on screen. */
    public void setAutoDismiss(Duration duration) {
        if (duration == null || duration.lessThanOrEqualTo(Duration.ZERO)) {
            throw new IllegalArgumentException("autoDismiss must be positive");
        }
        autoDismiss = duration;
    }

    public Duration autoDismiss() {
        return autoDismiss;
    }

    @Override
    public void show(ToastSpec spec) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> show(spec));
            return;
        }
        Node previous = nodes.get(spec.key());
        ToastQueue.PushResult result = queue.push(spec);
        if (result.evictedAnything()) {
            discard(result.evicted().key());
        }
        HBox toast = build(spec);
        int index = previous == null ? -1 : getChildren().indexOf(previous);
        if (index >= 0) {
            getChildren().set(index, toast);
        } else {
            getChildren().add(toast);
        }
        nodes.put(spec.key(), toast);
        restartTimer(spec);
    }

    @Override
    public void dismiss(String key) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> dismiss(key));
            return;
        }
        discard(key);
    }

    public int toastCount() {
        return nodes.size();
    }

    /** Escape dismissal (#86): drops every visible toast and its timer; never above capacity. */
    public int dismissAll() {
        int removed = nodes.size();
        for (String key : Map.copyOf(nodes).keySet()) {
            discard(key);
        }
        return removed;
    }

    /** Test seam: distinguishes a sticky toast (no timer) from one that will auto-dismiss. */
    boolean hasPendingTimer(String key) {
        return timers.containsKey(key);
    }

    /** Stops every timer and drops every node; called when the shell closes. */
    public void dispose() {
        for (PauseTransition timer : timers.values()) {
            timer.stop();
        }
        timers.clear();
        nodes.clear();
        queue.clear();
        getChildren().clear();
    }

    private void discard(String key) {
        queue.remove(key);
        stopTimer(key);
        HBox node = nodes.remove(key);
        if (node != null) {
            getChildren().remove(node);
        }
    }

    private void restartTimer(ToastSpec spec) {
        stopTimer(spec.key());
        if (spec.sticky() || spec.kind() == ToastKind.SPINNER) {
            return;
        }
        PauseTransition timer = new PauseTransition(autoDismiss);
        timer.setOnFinished(event -> dismiss(spec.key()));
        timers.put(spec.key(), timer);
        timer.playFromStart();
    }

    private void stopTimer(String key) {
        PauseTransition timer = timers.remove(key);
        if (timer != null) {
            timer.stop();
        }
    }

    private void pauseTimer(String key) {
        PauseTransition timer = timers.get(key);
        if (timer != null) {
            timer.pause();
        }
    }

    private void resumeTimer(String key) {
        PauseTransition timer = timers.get(key);
        if (timer != null) {
            timer.play();
        }
    }

    private HBox build(ToastSpec spec) {
        HBox toast = new HBox(7);
        toast.getStyleClass().addAll("toast", spec.kind().styleClass());
        toast.setAlignment(Pos.CENTER_LEFT);
        toast.setMaxWidth(MAX_TOAST_WIDTH);
        toast.setPickOnBounds(true);
        toast.setId("toast-" + spec.key().replaceAll("[^A-Za-z0-9_-]", "-"));
        toast.setAccessibleText(spec.text());

        Label label = new Label(spec.text());
        label.getStyleClass().add("toast-text");
        label.setWrapText(true);
        label.setMaxWidth(MAX_TEXT_WIDTH);
        toast.getChildren().addAll(graphic(spec.kind()), label);

        toast.setOnMouseEntered(event -> pauseTimer(spec.key()));
        toast.setOnMouseExited(event -> resumeTimer(spec.key()));
        toast.setOnMouseClicked(event -> dismiss(spec.key()));
        return toast;
    }

    private Node graphic(ToastKind kind) {
        if (kind == ToastKind.SPINNER) {
            ProgressIndicator spinner = new ProgressIndicator();
            spinner.getStyleClass().add("toast-spinner");
            spinner.setPrefSize(SPINNER_SIZE, SPINNER_SIZE);
            spinner.setMinSize(SPINNER_SIZE, SPINNER_SIZE);
            spinner.setMaxSize(SPINNER_SIZE, SPINNER_SIZE);
            spinner.setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
            spinner.setMouseTransparent(true);
            return spinner;
        }
        FontIcon icon = FontIcon.of(feather(kind), (int) ICON_SIZE);
        icon.getStyleClass().add("toast-icon");
        icon.setMouseTransparent(true);
        return icon;
    }

    private static Feather feather(ToastKind kind) {
        return switch (kind) {
            case SUCCESS -> Feather.CHECK;
            case WARNING -> Feather.ALERT_TRIANGLE;
            case ERROR -> Feather.ALERT_CIRCLE;
            case INFO, SPINNER -> Feather.INFO;
        };
    }
}
