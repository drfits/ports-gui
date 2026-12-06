package com.drfits.ports.portsgui.backend;

/** Terminal result of a streaming process. */
public record RunResult(int exitCode, boolean timedOut, boolean cancelled) {
}
