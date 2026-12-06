package com.drfits.ports.portsgui.backend;

/** One-shot process result with bounded streams. */
public record ProcessOutput(int exitCode, String stdout, String stderr, boolean timedOut) {

    public ProcessOutput {
        stdout = stdout == null ? "" : stdout;
        stderr = stderr == null ? "" : stderr;
    }
}
