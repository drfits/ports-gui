package com.drfits.ports.portsgui.core;

import java.util.Locale;

/**
 * Compact port avatar text: a 1-2 character monogram and a deterministic palette index.
 *
 * <p>Pure Java, stateless, no JavaFX. Safe to call from a {@code TableView} cell update.
 *
 * <p>Monogram rules:
 * <ul>
 *   <li>{@code git} → {@code G} – a plain single-segment name keeps one letter;</li>
 *   <li>{@code python312} → {@code PY} – a single segment carrying a version digit keeps two
 *       letters;</li>
 *   <li>{@code xorg-libXdmcp} → {@code XL} – multi-segment names use the first letter of the first
 *       two segments.</li>
 * </ul>
 * Separators are any run of non-alphanumeric characters; the result is upper-cased with
 * {@link Locale#ROOT}. Empty, blank or separator-only input returns {@code "?"}.
 *
 * <p>Tint: {@link #tintIndex(String)} maps a name to {@code [0, paletteSize())} using FNV-1a
 * 32-bit over the lower-cased name. FNV-1a is fixed arithmetic, so the index is identical across
 * JVMs and sessions; it deliberately does not rely on {@link String#hashCode()}.
 */
public final class PortMonogram {

    /** Maximum number of characters in a monogram. */
    public static final int MONOGRAM_LIMIT = 2;

    /** Number of tint slots available to the UI layer. */
    public static final int PALETTE_SIZE = 8;

    private static final String FALLBACK = "?";
    private static final String SEPARATOR = "[^A-Za-z0-9]+";
    private static final long FNV_OFFSET = 0x811C9DC5L;
    private static final long FNV_PRIME = 0x01000193L;
    private static final long UNSIGNED_MASK = 0xFFFF_FFFFL;

    private PortMonogram() {
    }

    /** Monogram for {@code name}; never {@code null}, never longer than {@link #MONOGRAM_LIMIT}. */
    public static String monogram(String name) {
        if (name == null) {
            return FALLBACK;
        }
        String trimmed = name.strip();
        if (trimmed.isEmpty()) {
            return FALLBACK;
        }
        String[] parts = trimmed.split(SEPARATOR);
        StringBuilder initials = new StringBuilder(MONOGRAM_LIMIT);
        if (parts.length == 1) {
            String only = parts[0];
            String letters = lettersOf(only);
            int take = hasDigit(only) ? MONOGRAM_LIMIT : 1;
            if (letters.isEmpty()) {
                return upper(only.substring(0, Math.min(MONOGRAM_LIMIT, only.length())));
            }
            return upper(letters.substring(0, Math.min(take, letters.length())));
        }
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            String letters = lettersOf(part);
            initials.append(letters.isEmpty() ? part.charAt(0) : letters.charAt(0));
            if (initials.length() == MONOGRAM_LIMIT) {
                break;
            }
        }
        return initials.isEmpty() ? FALLBACK : upper(initials.toString());
    }

    /** Palette slot for {@code name}; always in {@code [0, paletteSize())}. */
    public static int tintIndex(String name) {
        if (name == null || name.isBlank()) {
            return 0;
        }
        String folded = name.toLowerCase(Locale.ROOT);
        long hash = FNV_OFFSET;
        for (int i = 0; i < folded.length(); i++) {
            hash ^= folded.charAt(i);
            hash = (hash * FNV_PRIME) & UNSIGNED_MASK;
        }
        return (int) (hash % PALETTE_SIZE);
    }

    /** Size of the tint palette; the UI maps indices to CSS tokens. */
    public static int paletteSize() {
        return PALETTE_SIZE;
    }

    private static String lettersOf(String value) {
        StringBuilder letters = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isLetter(c)) {
                letters.append(c);
            }
        }
        return letters.toString();
    }

    private static boolean hasDigit(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isDigit(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static String upper(String value) {
        return value.toUpperCase(Locale.ROOT);
    }
}
