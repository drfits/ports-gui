package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.PrivilegeOutcome;

/**
 * Shared hand-off from any FX controller to the one mounted {@link OperationSheet}, mirroring
 * {@code ToastRelay} / {@code ModalRelay}. With no sink attached (unit tests, single-view
 * fixtures) {@code open} succeeds silently and the streaming calls are no-ops, so a headless
 * controller keeps running. The relay keeps no state beyond the sink reference. FX thread only.
 */
public final class OperationSheetRelay {

    /** The mount point; implemented by {@link OperationSheet}. */
    public interface Sink {

        /** Starts a run; {@code false} when a run is already open or the sheet is disposed. */
        boolean open(OperationRun run);

        void append(String line);

        void complete(PrivilegeOutcome outcome, int exitCode, String detail);
    }

    private volatile Sink sink;

    /** FX thread only; called by the sheet once it is mounted. */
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

    /** Opens {@code run}; {@code true} when accepted or when no sink is mounted yet. */
    public boolean open(OperationRun run) {
        Sink current = sink;
        return current == null || current.open(run);
    }

    public void append(String line) {
        Sink current = sink;
        if (current != null) {
            current.append(line);
        }
    }

    public void complete(PrivilegeOutcome outcome, int exitCode, String detail) {
        Sink current = sink;
        if (current != null) {
            current.complete(outcome, exitCode, detail);
        }
    }
}
