package com.drfits.ports.portsgui.ui;

import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;

/** FontIcon factory. Icons are built in code, never in FXML (no reflection into ikonli). */
public final class Icons {

    public static final int SIZE = 15;

    private Icons() {
    }

    /**
     * Decorative glyph: never focusable and not a text node, so VoiceOver does not read the
     * private-use character. The owning control carries the name (#131).
     */
    public static FontIcon of(Ikon icon) {
        FontIcon glyph = FontIcon.of(icon, SIZE);
        glyph.setFocusTraversable(false);
        glyph.setAccessibleRole(AccessibleRole.NODE);
        return glyph;
    }

    /** Sets accessible text and a tooltip so icon-only affordances stay explainable. */
    public static <T extends Node> T accessible(T node, String text) {
        node.setAccessibleText(text);
        Tooltip.install(node, new Tooltip(text));
        return node;
    }
}
