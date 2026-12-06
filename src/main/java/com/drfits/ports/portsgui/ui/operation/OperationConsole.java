package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.ui.I18n;
import javafx.animation.KeyFrame;
import javafx.animation.Animation;
import javafx.animation.Timeline;
import javafx.beans.InvalidationListener;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Reusable operation log card: a 28 px header with the {@code Output} caption, the
 * {@code Follow output} checkbox and Copy/Clear above a fixed 168 px virtualized list. Output
 * arrives on any thread and is rendered on the FX thread in 250 ms batches; the retained ring
 * buffer never exceeds {@link OperationLog#CAPACITY} lines and nothing blocks.
 */
public final class OperationConsole extends VBox implements AutoCloseable {

    static final int BATCH_MAX = 100;
    static final int FLUSH_MILLIS = 250;
    /** Prototype log height (operation-sheet-prototype.html:505-516). */
    static final double LOG_HEIGHT = 168;

    private final I18n i18n;
    private final OperationLog log = new OperationLog();
    private final ObservableList<String> lines = FXCollections.observableArrayList();
    private final ArrayDeque<String> pending = new ArrayDeque<>();
    private final ListView<String> logView = new ListView<>(lines);
    private final Label caption = new Label();
    private final CheckBox followButton = new CheckBox();
    private final Button copyButton = new Button();
    private final Button clearButton = new Button();
    private final Timeline flushTimer = new Timeline(
            new KeyFrame(Duration.millis(FLUSH_MILLIS), event -> flush()));
    private final InvalidationListener localeListener = observable -> render();

    private Consumer<String> lineConsumer = line -> { };
    private boolean closed;
    private boolean started;

    public OperationConsole(I18n i18n) {
        this.i18n = i18n;
        build();
        i18n.locale().addListener(localeListener);
        render();
    }

    private void build() {
        setId("operationLogCard");
        getStyleClass().add("operation-logcard");
        setSpacing(0);
        setMinHeight(0);

        logView.setId("operationLog");
        logView.getStyleClass().add("operation-log");
        // ListCell is the renderer (the default factory, not ListCell itself, sets the text) and
        // prefWidth 0 keeps a long line from widening VirtualFlow's horizontal range.
        logView.setCellFactory(view -> new ListCell<>() {
            {
                setWrapText(true);
                setPrefWidth(0);
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item);
            }
        });
        logView.setMinHeight(LOG_HEIGHT);
        logView.setPrefHeight(LOG_HEIGHT);
        logView.setMaxHeight(LOG_HEIGHT);
        logView.setMaxWidth(Double.MAX_VALUE);

        caption.setId("operationLogCaption");
        caption.getStyleClass().add("operation-log-caption");
        caption.setMnemonicParsing(false);
        followButton.setId("operationFollow");
        followButton.setMnemonicParsing(false);
        followButton.setSelected(true);
        followButton.setOnAction(event -> onFollowChanged());
        copyButton.setId("operationCopy");
        copyButton.setMnemonicParsing(false);
        copyButton.setOnAction(event -> copyLog());
        clearButton.setId("operationClear");
        clearButton.setMnemonicParsing(false);
        clearButton.setOnAction(event -> clear());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(8, caption, spacer, followButton, copyButton, clearButton);
        header.setId("operationLogBar");
        header.getStyleClass().add("operation-logbar");
        header.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(header, logView);
        flushTimer.setCycleCount(Timeline.INDEFINITE);
    }

    /** Clears earlier output, re-arms follow and starts the 250 ms flush timer. */
    public void start() {
        if (closed) {
            return;
        }
        clear();
        followButton.setSelected(true);
        render();
        started = true;
        flushTimer.playFromStart();
    }

    /** Accepts one output line; safe from any thread and never touches the scene graph. */
    public void append(String line) {
        if (closed || line == null) {
            return;
        }
        log.append(line);
        synchronized (pending) {
            pending.addLast(line);
            while (pending.size() > OperationLog.CAPACITY) {
                pending.removeFirst();
            }
        }
    }

    /** Drains every buffered line and stops the timer; called once a run has finished. */
    public void flushNow() {
        started = false;
        flushTimer.stop();
        flush();
    }

    /** Window hidden: stop painting batches, keep accepting lines into the bounded buffer. */
    public void pause() {
        if (!closed && started) {
            flushTimer.pause();
        }
    }

    /** Window visible again: resume the batches and flush whatever arrived while hidden. */
    public void resume() {
        if (!closed && started && flushTimer.getStatus() != Animation.Status.RUNNING) {
            flushTimer.play();
        }
    }

    /** Empties the view and the retained buffer without closing the console. */
    public void clear() {
        log.clear();
        synchronized (pending) {
            pending.clear();
        }
        lines.clear();
    }

    /** Receives each flushed line on the FX thread before it is rendered. */
    public void setLineConsumer(Consumer<String> consumer) {
        this.lineConsumer = consumer == null ? line -> { } : consumer;
    }

    public boolean isFollowing() {
        return followButton.isSelected();
    }

    public void setFollowing(boolean following) {
        followButton.setSelected(following);
        if (following) {
            scrollToBottom();
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        flushTimer.stop();
        i18n.locale().removeListener(localeListener);
        clear();
    }

    private void flush() {
        List<String> drained = new ArrayList<>();
        synchronized (pending) {
            while (!pending.isEmpty()) {
                drained.add(pending.removeFirst());
            }
        }
        for (String line : drained) {
            lineConsumer.accept(line);
        }
        if (drained.isEmpty() || closed) {
            return;
        }
        int start = Math.max(0, drained.size() - BATCH_MAX);
        for (int i = start; i < drained.size(); i++) {
            lines.add(drained.get(i));
        }
        int overflow = lines.size() - OperationLog.CAPACITY;
        if (overflow > 0) {
            lines.remove(0, overflow);
        }
        if (isFollowing()) {
            scrollToBottom();
        }
    }

    private void onFollowChanged() {
        render();
        if (followButton.isSelected()) {
            scrollToBottom();
        }
    }

    /** Lays out first so the scrollbar maximum is current, then pins the thumb to the tail. */
    private void scrollToBottom() {
        if (lines.isEmpty()) {
            return;
        }
        logView.applyCss();
        logView.layout();
        logView.scrollTo(lines.size() - 1);
        ScrollBar bar = verticalBar();
        if (bar != null) {
            bar.setValue(bar.getMax());
        }
    }

    private ScrollBar verticalBar() {
        for (Node node : logView.lookupAll(".scroll-bar")) {
            if (node instanceof ScrollBar bar && bar.getOrientation() == Orientation.VERTICAL) {
                return bar;
            }
        }
        return null;
    }

    private void copyLog() {
        String text = log.text();
        if (text.isEmpty()) {
            return;
        }
        try {
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
        } catch (RuntimeException unavailable) {
            // Best effort: a headless or locked clipboard must not break the console.
        }
    }

    private void render() {
        caption.setText(i18n.t("operation.output"));
        followButton.setText(i18n.t("operation.followOutput"));
        copyButton.setText(i18n.t("operation.copyLog"));
        clearButton.setText(i18n.t("operation.clearLog"));
    }
}
