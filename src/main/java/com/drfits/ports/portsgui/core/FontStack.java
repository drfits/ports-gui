package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Pure font-family chain resolution. JavaFX CSS cannot express a comma fallback, so the app picks
 * one family per purpose here and injects it into the stylesheet. No JavaFX, no I/O: the caller
 * supplies the "is this family usable" probe.
 *
 * <p>Two faces only: Inter for UI and JetBrains Mono for mono, both shipped with the app. When a
 * face is missing, the platform default takes over – {@code System} and {@code Monospaced}.
 */
public final class FontStack {

    public static final String UI_FAMILY = "Inter";
    public static final String MONO_FAMILY = "JetBrains Mono";
    public static final String UI_FALLBACK = "System";
    public static final String MONO_FALLBACK = "Monospaced";

    private static final List<String> UI_CHAIN = List.of(UI_FAMILY);
    private static final List<String> MONO_CHAIN = List.of(MONO_FAMILY);

    /** The one immutable pair the app renders with. Blank input degrades to the safe fallback. */
    public record Families(String ui, String mono) {

        public Families {
            ui = blank(ui) ? UI_FALLBACK : ui;
            mono = blank(mono) ? MONO_FALLBACK : mono;
        }

        private static boolean blank(String value) {
            return value == null || value.isBlank();
        }
    }

    private FontStack() {
    }

    /**
     * First candidate the probe accepts wins; the terminal fallbacks are unconditional, so even an
     * all-rejecting probe yields a usable sans/mono pair.
     */
    public static Families resolve(Predicate<String> usable) {
        Objects.requireNonNull(usable, "usable");
        return new Families(first(UI_CHAIN, usable, UI_FALLBACK),
                first(MONO_CHAIN, usable, MONO_FALLBACK));
    }

    private static String first(List<String> chain, Predicate<String> usable, String fallback) {
        for (String candidate : chain) {
            if (usable.test(candidate)) {
                return candidate;
            }
        }
        return fallback;
    }
}
