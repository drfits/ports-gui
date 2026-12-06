package com.drfits.ports.portsgui.ui.toast;

import java.util.Objects;

/**
 * Immutable toast request. {@code key} is the replacement identity: a second toast with the same
 * key replaces the first instead of growing the stack. Spinner toasts are always sticky.
 */
public record ToastSpec(ToastKind kind, String key, String text, boolean sticky) {

    /** Keeps a MacPorts failure tail from turning one toast into a paragraph. */
    public static final int MAX_TEXT = 300;

    public ToastSpec {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(key, "key");
        if (key.isBlank()) {
            throw new IllegalArgumentException("Toast key must not be blank");
        }
        text = normalize(text);
        sticky = sticky || kind == ToastKind.SPINNER;
        if (kind == ToastKind.SPINNER) {
            sticky = true;
        }
    }

    public static ToastSpec toast(ToastKind kind, String key, String text) {
        return new ToastSpec(kind, key, text, false);
    }

    /** Sticky, never auto-dismissing progress toast; complete it with the same key. */
    public static ToastSpec progress(String key, String text) {
        return new ToastSpec(ToastKind.SPINNER, key, text, true);
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String collapsed = value.replaceAll("\\s+", " ").strip();
        return collapsed.length() <= MAX_TEXT
                ? collapsed
                : collapsed.substring(0, MAX_TEXT - 1) + "…";
    }
}
