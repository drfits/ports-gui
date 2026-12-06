package com.drfits.ports.portsgui.ui.shortcuts;

import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * One scene-level key layer for the whole shell (#86). It runs as a capture filter, so it sees the
 * chord before the menu-bar accelerators; a consumed event can therefore never run twice.
 *
 * <p>Rules: while a {@link TextInputControl} owns the key destructive app chords stay inert, but
 * route and window chords still fire (native text-editing chords are not in the table and pass
 * through); Escape always reaches {@link OverlayDismissal}, and when no overlay is open the event
 * is left alone so the active view keeps its own Escape meaning. FX thread only; the table is
 * immutable and bounded.</p>
 */
public final class ShortcutLayer {

    private final Map<KeyCombination, Runnable> dispatchers;
    private final Runnable checkForUpdates;
    private final OverlayDismissal overlays;
    private final EventHandler<KeyEvent> handler = this::onKeyPressed;
    private final ChangeListener<Node> focusListener =
            (obs, previous, owner) -> updateEditing(owner);
    private Consumer<Boolean> editingListener = editing -> { };
    private Scene scene;
    private boolean editing;

    public ShortcutLayer(Map<KeyCombination, Runnable> dispatchers, Runnable checkForUpdates,
                         OverlayDismissal overlays) {
        Objects.requireNonNull(dispatchers, "dispatchers");
        this.checkForUpdates = Objects.requireNonNull(checkForUpdates, "checkForUpdates");
        this.overlays = Objects.requireNonNull(overlays, "overlays");
        if (dispatchers.size() > ShortcutMap.MAX_SHORTCUTS) {
            throw new IllegalArgumentException(
                    "at most " + ShortcutMap.MAX_SHORTCUTS + " shortcuts");
        }
        this.dispatchers = Map.copyOf(dispatchers);
    }

    /**
     * Focus guard hook: receives {@code true} when a text field takes the key and {@code false}
     * when it leaves. The shell uses it to drop the native menu key equivalents, so a text field
     * on macOS cannot be overridden by the system menu bar either.
     */
    public void setEditingListener(Consumer<Boolean> listener) {
        editingListener = listener == null ? editing -> { } : listener;
    }

    /** Attaches the filter to the shell scene, replacing any previous attachment. */
    public void attach(Scene target) {
        detach();
        scene = Objects.requireNonNull(target, "target");
        scene.addEventFilter(KeyEvent.KEY_PRESSED, handler);
        scene.focusOwnerProperty().addListener(focusListener);
        updateEditing(scene.getFocusOwner());
    }

    public void detach() {
        if (scene != null) {
            scene.removeEventFilter(KeyEvent.KEY_PRESSED, handler);
            scene.focusOwnerProperty().removeListener(focusListener);
            scene = null;
        }
        updateEditing(null);
    }

    void onKeyPressed(KeyEvent event) {
        if (event.getCode() == KeyCode.ESCAPE) {
            if (overlays.dismiss()) {
                event.consume();
            }
            return;
        }
        KeyCombination chord = ShortcutMap.match(event);
        if (chord == null) {
            return;
        }
        if (isEditing() && !ShortcutMap.allowedWhileEditing(chord)) {
            // Text editing keeps destructive table chords inert; route and window chords survive.
            event.consume();
            return;
        }
        Runnable action = ShortcutMap.CHECK_FOR_UPDATES.equals(chord)
                ? checkForUpdates
                : dispatchers.get(chord);
        if (action != null) {
            event.consume();
            action.run();
        }
    }

    /** True only while the shell focus owner can consume typed text. */
    private boolean isEditing() {
        return editing;
    }

    private void updateEditing(Node owner) {
        boolean next = owner instanceof TextInputControl;
        if (next == editing) {
            return;
        }
        editing = next;
        editingListener.accept(next);
    }
}
