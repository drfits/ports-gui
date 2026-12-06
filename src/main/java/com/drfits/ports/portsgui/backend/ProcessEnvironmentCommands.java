package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.EnvironmentProbe;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Adapter from the core environment-probe port to the shared process port: bounded capture,
 * {@code LC_ALL=C}/{@code LANG=C} child environment and the caller's timeout. A missing binary,
 * non-zero exit and timeout all become a non-ok result instead of an exception.
 */
public final class ProcessEnvironmentCommands implements EnvironmentProbe.Commands {

    private static final int OUTPUT_LIMIT = 16 * 1024;
    private static final Map<String, String> CHILD_ENV = Map.of("LC_ALL", "C", "LANG", "C");

    private final ProcessRunner runner;

    public ProcessEnvironmentCommands(ProcessRunner runner) {
        this.runner = Objects.requireNonNull(runner, "runner");
    }

    @Override
    public EnvironmentProbe.CommandResult run(String executable, List<String> args,
                                              Duration timeout) {
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(executable,
                            args == null ? List.of() : args, timeout, OUTPUT_LIMIT, OUTPUT_LIMIT)
                    .withEnvironment(CHILD_ENV));
            return new EnvironmentProbe.CommandResult(output.exitCode(), output.stdout(),
                    output.timedOut());
        } catch (IOException missing) {
            return new EnvironmentProbe.CommandResult(-1, "", false);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new EnvironmentProbe.CommandResult(-1, "", false);
        }
    }
}
