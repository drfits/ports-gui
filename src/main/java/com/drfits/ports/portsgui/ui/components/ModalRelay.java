package com.drfits.ports.portsgui.ui.components;

/**
 * Shared hand-off from any FX controller to the one mounted {@link ModalHost}. With no host
 * attached (unit tests, single-view fixtures) every call is a silent no-op. The relay keeps no
 * state of its own beyond the sink reference. FX thread only.
 */
public final class ModalRelay {

    /** The mount point; implemented by {@link ModalHost}. */
    public interface Sink {

        /** Mounts the shell; returns {@code false} when a dialog is already showing. */
        boolean show(ModalShell shell);

        void dismiss();

        boolean showing();
    }

    private volatile Sink sink;

    /** FX thread only; called by the shell once the modal layer is mounted. */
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

    /** Mounts {@code shell}; {@code false} when no host is mounted or one is already showing. */
    public boolean show(ModalShell shell) {
        Sink current = sink;
        return current != null && current.show(shell);
    }

    /** Closes the open dialog; {@code false} when none is showing. */
    public boolean dismiss() {
        Sink current = sink;
        if (current == null || !current.showing()) {
            return false;
        }
        current.dismiss();
        return true;
    }

    public boolean showing() {
        Sink current = sink;
        return current != null && current.showing();
    }
}
