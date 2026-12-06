package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.core.FontStack;
import javafx.scene.text.Font;

import java.util.List;

/**
 * Resolves the app's two font families once and caches the immutable pair. Runs on the FX thread
 * inside {@code PortsGuiApplication.start()}; probing never throws and never blocks startup – a
 * failed probe degrades to {@code System} / {@code Monospaced}.
 *
 * <p>Typography contract: the app ships Inter (UI) and JetBrains Mono (mono) under the SIL Open
 * Font License and registers them from the jar, so every machine renders the same faces with real
 * weights. Apple's SF is never bundled – its license forbids embedding – and JavaFX cannot select
 * the Text optical size of the system variable font anyway (it loads the Display cut, opsz 28,
 * ~14 % tighter), which is the second reason not to depend on it.
 */
public final class Typography {

    private static final double PROBE_SIZE = 13;
    private static final String[] BUNDLED =
            {"Inter-Regular.ttf", "Inter-Medium.ttf", "Inter-SemiBold.ttf", "Inter-Bold.ttf",
                    "JetBrainsMono-Regular.ttf", "JetBrainsMono-Medium.ttf", "JetBrainsMono-Bold.ttf"};
    private static final FontStack.Families SAFE = new FontStack.Families(null, null);

    /** One immutable record, as required by #103; replaced only by the single detection. */
    private static volatile FontStack.Families families;

    private Typography() {
    }

    /** FX thread first call probes the toolkit; later calls are a field read. Never null. */
    public static FontStack.Families families() {
        FontStack.Families current = families;
        if (current == null) {
            current = detect();
            families = current;
        }
        return current;
    }

    /** Package-visible for tests: the probe without the cache. */
    static FontStack.Families detect() {
        loadBundled();
        try {
            List<String> registered = List.copyOf(Font.getFamilies());
            return FontStack.resolve(registered::contains);
        } catch (RuntimeException | LinkageError failure) {
            return SAFE;
        }
    }

    /**
     * Registers the shipped faces before the probe. Both families are licensed under the SIL Open
     * Font License 1.1 ({@code Inter-OFL.txt}, {@code JetBrainsMono-OFL.txt} beside the files), so
     * bundling them is allowed – unlike Apple's SF, which the license forbids embedding.
     */
    private static void loadBundled() {
        for (String file : BUNDLED) {
            try (java.io.InputStream in =
                         Typography.class.getResourceAsStream("/com/drfits/ports/portsgui/fonts/" + file)) {
                if (in != null) {
                    Font.loadFont(in, PROBE_SIZE);
                }
            } catch (java.io.IOException ignored) {
                // a missing face just leaves the family unregistered
            }
        }
    }
}
