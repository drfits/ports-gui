package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.MacPortsVersion;
import com.drfits.ports.portsgui.core.PortExecutables;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Bounded {@code port -q version} probe behind the Settings path validation (#8). MacPorts has no
 * {@code --version} global flag, so the canonical read action is used. Missing binary, non-zero
 * exit, timeout and interrupt all yield empty; stdout is capped at 4 KB and the child runs with
 * {@code LC_ALL=C}/{@code LANG=C} like every other read command.
 */
public final class MacPortsVersionProbe implements PortExecutables.VersionProbe {

    private static final Duration TIMEOUT = Duration.ofSeconds(3);
    private static final int OUTPUT_LIMIT = 4 * 1024;
    private static final Map<String, String> CHILD_ENV = Map.of("LC_ALL", "C", "LANG", "C");

    private final ProcessRunner runner;

    public MacPortsVersionProbe(ProcessRunner runner) {
        this.runner = Objects.requireNonNull(runner, "runner");
    }

    @Override
    public Optional<String> version(Path executable) {
        if (executable == null) {
            return Optional.empty();
        }
        try {
            ProcessOutput output = runner.run(ProcessRequest.capture(executable.toString(),
                            List.of("-q", "version"), TIMEOUT, OUTPUT_LIMIT, OUTPUT_LIMIT)
                    .withEnvironment(CHILD_ENV));
            if (output.timedOut() || output.exitCode() != 0) {
                return Optional.empty();
            }
            return MacPortsVersion.parse(output.stdout());
        } catch (IOException missing) {
            return Optional.empty();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }
}
