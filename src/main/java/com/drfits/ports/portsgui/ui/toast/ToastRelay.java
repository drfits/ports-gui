package com.drfits.ports.portsgui.ui.toast;

import javafx.application.Platform;

/**
 * Shared, bounded hand-off from any FX controller to the one mounted {@link ToastHost}. With no
 * host attached (unit tests, single-view fixtures) every call is a silent no-op. Calls from a
 * worker thread are marshalled to the FX thread; the relay itself keeps no collection.
 */
public final class ToastRelay {

    /** The mount point; implemented by {@link ToastHost}. */
    public interface Sink {

        void show(ToastSpec spec);

        void dismiss(String key);
    }

    private volatile Sink sink;

    /** FX thread only; called by the shell once the toast layer is mounted. */
    public void attach(Sink next) {
        sink = next;
    }

    /** Detaches only when {@code current} is still the mounted sink. */
    public void detach(Sink current) {
        if (sink == current) {
            sink = null;
        }
    }

    public boolean attached() {
        return sink != null;
    }

    public void success(String key, String text) {
        post(ToastSpec.toast(ToastKind.SUCCESS, key, text));
    }

    public void info(String key, String text) {
        post(ToastSpec.toast(ToastKind.INFO, key, text));
    }

    public void warning(String key, String text) {
        post(ToastSpec.toast(ToastKind.WARNING, key, text));
    }

    public void error(String key, String text) {
        post(ToastSpec.toast(ToastKind.ERROR, key, text));
    }

    /** Sticky spinner; replace it with {@link #complete} using the same key. */
    public void progress(String key, String text) {
        post(ToastSpec.progress(key, text));
    }

    /** Replaces a progress toast (or any toast with the key) with a settled result. */
    public void complete(String key, ToastKind kind, String text) {
        post(ToastSpec.toast(kind, key, text));
    }

    public void dismiss(String key) {
        Sink current = sink;
        if (current == null) {
            return;
        }
        onFxThread(() -> current.dismiss(key));
    }

    private void post(ToastSpec spec) {
        Sink current = sink;
        if (current == null) {
            return;
        }
        onFxThread(() -> current.show(spec));
    }

    private static void onFxThread(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }
}
