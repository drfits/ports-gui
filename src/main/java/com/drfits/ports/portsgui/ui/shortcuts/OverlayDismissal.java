package com.drfits.ports.portsgui.ui.shortcuts;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Escape dismissal order (#86): dialogs, then menus, then the context menu, then toasts. Each
 * layer is a predicate that closes its overlay and reports whether it was open. Pure and bounded,
 * so ordering is unit-testable without a toolkit. FX thread only.
 */
public final class OverlayDismissal {

    /** Overlay order; the shell supplies exactly one closer per layer. */
    public static final int LAYERS = 5;

    private final List<BooleanSupplier> closers;

    public OverlayDismissal(List<BooleanSupplier> closers) {
        Objects.requireNonNull(closers, "closers");
        if (closers.size() > LAYERS) {
            throw new IllegalArgumentException("at most " + LAYERS + " overlay layers");
        }
        this.closers = List.copyOf(closers);
    }

    /** Closes the topmost open layer only; {@code false} when every layer was already closed. */
    public boolean dismiss() {
        for (BooleanSupplier closer : closers) {
            if (closer.getAsBoolean()) {
                return true;
            }
        }
        return false;
    }
}
