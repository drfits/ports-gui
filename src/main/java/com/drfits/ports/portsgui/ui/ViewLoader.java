package com.drfits.ports.portsgui.ui;

import javafx.scene.Parent;

/** Loads an FXML view with the application's controller factory. FX thread only. */
@FunctionalInterface
public interface ViewLoader {

    Parent loadView(String resource);

    /**
     * Closes the controller that owns a cached view and forgets the view, so a later visit loads a
     * fresh one. The default keeps the view: test loaders that do not model controllers are
     * unaffected. FX thread only.
     */
    default void releaseView(Parent view) {
    }
}
