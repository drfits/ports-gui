package com.drfits.ports.portsgui.ui.badges;

import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.Region;

import java.util.Locale;

/**
 * Label-based status pills shared by every Ports GUI screen (#52).
 *
 * <p>Text is caller-supplied data, never a localized literal: the caller resolves the string before
 * calling a factory. The factory only owns the styling contract – the {@code badge} base class, one
 * {@code badge-<tone>} class, an optional leading {@code status-dot} graphic and the mono variant used
 * for versions. Every colour comes from the looked-up tokens in {@code app.css}, so one stylesheet
 * serves Primer Dark and Primer Light.</p>
 */
public final class Badge {

    private static final double DOT_SIZE = 6;

    private Badge() {
    }

    /** Badge tones; the CSS class suffix is the enum name in lower case. */
    public enum Tone {
        SUCCESS,
        NEUTRAL,
        ACCENT,
        WARNING,
        DANGER,
        NEW;

        String styleClass() {
            return "badge-" + name().toLowerCase(Locale.ROOT);
        }
    }

    /** Builds a badge without a status dot. */
    public static Label of(String text, Tone tone) {
        return build(text, tone, false);
    }

    /**
     * Builds a badge with an optional leading status dot. The dot inherits the tone text colour.
     */
    public static Label of(String text, Tone tone, boolean dot) {
        return build(text, tone, dot);
    }

    /** Active build of a port: success tone, status dot. */
    public static Label active(String text) {
        return build(text, Tone.SUCCESS, true);
    }

    /** Installed but inactive build: neutral tone. */
    public static Label inactive(String text) {
        return build(text, Tone.NEUTRAL, false);
    }

    /** A newer version is available: warning tone, status dot. */
    public static Label updateAvailable(String text) {
        return build(text, Tone.WARNING, true);
    }

    /** Port is installed: success tone, status dot. */
    public static Label installed(String text) {
        return build(text, Tone.SUCCESS, true);
    }

    /** Port is not installed: neutral tone. */
    public static Label notInstalled(String text) {
        return build(text, Tone.NEUTRAL, false);
    }

    /** Port is part of the My Apps profile: accent tone. */
    public static Label myApp(String text) {
        return build(text, Tone.ACCENT, false);
    }

    /** Installed only as a dependency: neutral tone. */
    public static Label dependency(String text) {
        return build(text, Tone.NEUTRAL, false);
    }

    /** Also present under Homebrew: warning tone. */
    public static Label homebrew(String text) {
        return build(text, Tone.WARNING, false);
    }

    /** Binary shadowed by another installation: warning tone. */
    public static Label shadowed(String text) {
        return build(text, Tone.WARNING, false);
    }

    /** MacPorts wins the PATH precedence: success tone. */
    public static Label macPortsWins(String text) {
        return build(text, Tone.SUCCESS, false);
    }

    /** Newly available marker: the filled new tone. */
    public static Label newBadge(String text) {
        return build(text, Tone.NEW, false);
    }

    /** The recommended or default option: accent tone. */
    public static Label defaultMarker(String text) {
        return build(text, Tone.ACCENT, false);
    }

    /** Catalog or port category: accent tone. */
    public static Label category(String text) {
        return build(text, Tone.ACCENT, false);
    }

    /** A version string in the neutral mono style so versions align in a column. */
    public static Label version(String text) {
        Label label = build(text, Tone.NEUTRAL, false);
        label.getStyleClass().add("badge-mono");
        return label;
    }

    private static Label build(String text, Tone tone, boolean dot) {
        Label label = new Label(text == null ? "" : text);
        label.getStyleClass().addAll("badge", tone.styleClass());
        label.setAccessibleText(label.getText());
        label.setMinWidth(0);
        label.setMaxWidth(Double.MAX_VALUE);
        label.setTextOverrun(OverrunStyle.ELLIPSIS);
        label.setWrapText(false);
        if (dot) {
            label.setGraphic(statusDot());
        }
        return label;
    }

    private static Region statusDot() {
        Region dot = new Region();
        dot.getStyleClass().add("status-dot");
        dot.setMinSize(DOT_SIZE, DOT_SIZE);
        dot.setPrefSize(DOT_SIZE, DOT_SIZE);
        dot.setMaxSize(DOT_SIZE, DOT_SIZE);
        return dot;
    }
}
