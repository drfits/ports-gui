package com.drfits.ports.portsgui.ui.toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Bounded toast policy, independent of JavaFX: at most {@link #CAPACITY} distinct keys, insertion
 * order, replacement in place by key, oldest spec dropped when a new key arrives at capacity.
 * FX thread only; the host calls it from the FX thread and tests call it directly.
 */
public final class ToastQueue {

    public static final int CAPACITY = 3;

    private final List<ToastSpec> items = new ArrayList<>(CAPACITY);

    /** {@code replaced} keeps the position; {@code evicted} is the spec dropped to make room. */
    public record PushResult(boolean replaced, ToastSpec evicted) {

        public boolean evictedAnything() {
            return evicted != null;
        }
    }

    public PushResult push(ToastSpec spec) {
        Objects.requireNonNull(spec, "spec");
        int existing = indexOf(spec.key());
        if (existing >= 0) {
            items.set(existing, spec);
            return new PushResult(true, null);
        }
        ToastSpec evicted = null;
        if (items.size() >= CAPACITY) {
            evicted = items.remove(0);
        }
        items.add(spec);
        return new PushResult(false, evicted);
    }

    /** Removes one key; empty when absent. */
    public Optional<ToastSpec> remove(String key) {
        int index = indexOf(key);
        return index < 0 ? Optional.empty() : Optional.of(items.remove(index));
    }

    public Optional<ToastSpec> find(String key) {
        int index = indexOf(key);
        return index < 0 ? Optional.empty() : Optional.of(items.get(index));
    }

    public int size() {
        return items.size();
    }

    public List<ToastSpec> specs() {
        return List.copyOf(items);
    }

    public void clear() {
        items.clear();
    }

    private int indexOf(String key) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).key().equals(key)) {
                return i;
            }
        }
        return -1;
    }
}
