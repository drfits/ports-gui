package com.drfits.ports.portsgui.backend;

import java.util.concurrent.CompletableFuture;

/** Handle for a streaming process: completion plus cancellation. */
public interface RunningProcess {

    CompletableFuture<RunResult> completion();

    void cancel();
}
