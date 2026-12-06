package com.drfits.ports.portsgui.ui.components;

import javafx.geometry.Pos;
import javafx.scene.layout.StackPane;

/**
 * One full-window layer that renders at most one {@link ModalShell}. Mounted by the shell outside
 * the route host, above the status bar, so navigation never leaves a dialog behind. An empty host
 * is transparent to picking; a second {@link #show} while one is open is rejected. FX thread only.
 */
public final class ModalHost extends StackPane implements ModalRelay.Sink {

    private ModalShell active;

    /** FXML entry point. */
    public ModalHost() {
        setId("modalHost");
        getStyleClass().add("modal-host");
        setAlignment(Pos.CENTER);
        setPickOnBounds(false);
        setMouseTransparent(true);
        setFocusTraversable(false);
    }

    @Override
    public boolean show(ModalShell shell) {
        if (shell == null || active != null) {
            return false;
        }
        active = shell;
        shell.setOnDismissed(() -> {
            if (active == shell) {
                active = null;
                setMouseTransparent(true);
            }
        });
        setMouseTransparent(false);
        getChildren().add(shell);
        return true;
    }

    @Override
    public void dismiss() {
        if (active != null) {
            active.dismiss();
        }
    }

    @Override
    public boolean showing() {
        return active != null;
    }

    /** Test seam: the mounted shell, or {@code null}. */
    public ModalShell active() {
        return active;
    }

    /** Closes the open dialog and drops the reference; called when the shell stops. */
    public void dispose() {
        ModalShell current = active;
        active = null;
        setMouseTransparent(true);
        if (current != null) {
            current.dismiss();
        }
        getChildren().clear();
    }
}
