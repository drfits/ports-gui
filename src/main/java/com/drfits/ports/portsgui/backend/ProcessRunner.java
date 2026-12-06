package com.drfits.ports.portsgui.backend;

import java.io.IOException;

/**
 * Process port. Implementation runs on virtual threads; callers never invoke it
 * on the FX thread.
 */
public interface ProcessRunner {

    ProcessOutput run(ProcessRequest request) throws IOException, InterruptedException;

    RunningProcess startStreaming(ProcessRequest request) throws IOException;
}
