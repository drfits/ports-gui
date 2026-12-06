package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.MessageRef;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;

/**
 * FX-thread observable state of the single privileged operation. Owns no Stage: the footer,
 * the tray and the progress window all read the same properties. Hidden is only meaningful
 * while running, so the background indicator is {@code running && hidden}.
 */
public final class OperationState {

    public enum Phase {
        IDLE,
        RUNNING,
        SUCCEEDED,
        FAILED,
        CANCELED
    }

    private final ReadOnlyObjectWrapper<Phase> phase = new ReadOnlyObjectWrapper<>(Phase.IDLE);
    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyBooleanWrapper hidden = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyBooleanWrapper indicatorVisible = new ReadOnlyBooleanWrapper(false);
    private final ReadOnlyIntegerWrapper exitCode = new ReadOnlyIntegerWrapper(0);
    private final ReadOnlyStringWrapper detail = new ReadOnlyStringWrapper("");
    private final ObjectProperty<MessageRef> title = new SimpleObjectProperty<>(MessageRef.empty());

    public ReadOnlyObjectProperty<Phase> phase() {
        return phase.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty running() {
        return running.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty hidden() {
        return hidden.getReadOnlyProperty();
    }

    /** True only while the window is hidden and the operation still runs. */
    public ReadOnlyBooleanProperty indicatorVisible() {
        return indicatorVisible.getReadOnlyProperty();
    }

    /** Localizable title reference; the last operation title survives a dismiss. */
    public ObjectProperty<MessageRef> title() {
        return title;
    }

    public ReadOnlyIntegerProperty exitCode() {
        return exitCode.getReadOnlyProperty();
    }

    /** Failure detail; cleared on start, success, cancellation and dismiss. */
    public ReadOnlyStringProperty detail() {
        return detail.getReadOnlyProperty();
    }

    public void start(MessageRef operationTitle) {
        title.set(operationTitle == null ? MessageRef.empty() : operationTitle);
        detail.set("");
        exitCode.set(0);
        hidden.set(false);
        setPhase(Phase.RUNNING);
    }

    /** Hides a running operation; a finished operation cannot be hidden. */
    public void hide() {
        if (running.get()) {
            hidden.set(true);
            updateIndicator();
        }
    }

    public void show() {
        hidden.set(false);
        updateIndicator();
    }

    public void succeed() {
        exitCode.set(0);
        detail.set("");
        setPhase(Phase.SUCCEEDED);
        hidden.set(false);
        updateIndicator();
    }

    /** A failure always returns the window to the front: hidden is cleared. */
    public void fail(int code, String message) {
        exitCode.set(code);
        detail.set(message == null ? "" : message);
        setPhase(Phase.FAILED);
        hidden.set(false);
        updateIndicator();
    }

    public void cancel() {
        exitCode.set(0);
        detail.set("");
        setPhase(Phase.CANCELED);
        hidden.set(false);
        updateIndicator();
    }

    /** Returns to idle after the user closes the result; the title is kept. */
    public void dismiss() {
        detail.set("");
        exitCode.set(0);
        hidden.set(false);
        setPhase(Phase.IDLE);
        updateIndicator();
    }

    private void setPhase(Phase next) {
        phase.set(next);
        running.set(next == Phase.RUNNING);
        updateIndicator();
    }

    private void updateIndicator() {
        indicatorVisible.set(running.get() && hidden.get());
    }
}
