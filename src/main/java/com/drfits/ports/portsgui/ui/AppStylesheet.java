package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.core.FontStack;
import javafx.scene.Scene;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Objects;

/**
 * The single stylesheet seam: {@code app.css} names no font family, only {@value #UI_TOKEN} and
 * {@value #MONO_TOKEN}. The resolved families are substituted once and installed as a data URI, so
 * every surface that copies {@code scene.getStylesheets()} (popups, dialogs, the operation console)
 * inherits the same values. FX thread only.
 */
public final class AppStylesheet {

    public static final String RESOURCE = "/com/drfits/ports/portsgui/styles/app.css";
    public static final String UI_TOKEN = "__ui_font__";
    public static final String MONO_TOKEN = "__mono_font__";

    private static volatile String renderedUrl;

    private AppStylesheet() {
    }

    /** Adds the rendered project stylesheet to a scene. FX thread. */
    public static void install(Scene scene) {
        Objects.requireNonNull(scene, "scene").getStylesheets().add(url());
    }

    /** The rendered sheet as a data URI, built on first use and reused. FX thread. */
    public static String url() {
        String current = renderedUrl;
        if (current == null) {
            current = dataUri(render(source(), Typography.families()));
            renderedUrl = current;
        }
        return current;
    }

    /** Pure token substitution; the only place a family name becomes CSS. */
    public static String render(String css, FontStack.Families families) {
        Objects.requireNonNull(css, "css");
        Objects.requireNonNull(families, "families");
        return css.replace(UI_TOKEN, cssFamily(families.ui()))
                .replace(MONO_TOKEN, cssFamily(families.mono()));
    }

    static String cssFamily(String family) {
        return '"' + family.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    static String source() {
        try (InputStream stream = AppStylesheet.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("missing stylesheet " + RESOURCE);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new UncheckedIOException("cannot read " + RESOURCE, failure);
        }
    }

    static String dataUri(String css) {
        return "data:text/css;base64,"
                + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8));
    }
}
