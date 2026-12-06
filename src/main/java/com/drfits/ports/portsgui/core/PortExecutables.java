package com.drfits.ports.portsgui.core;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * The user-chosen {@code port} executable from Settings (#8). Filesystem checks are cheap and
 * read-only; only {@link #validate(Path, VersionProbe)} runs the executable, and the probe is
 * injected so tests never start a process. A missing, relative or non-runnable path is a normal
 * value, never an exception.
 */
public final class PortExecutables {

    /** Result of inspecting one candidate. {@code version} is empty unless the state is VALID. */
    public enum State {
        VALID,
        MISSING,
        NOT_EXECUTABLE,
        NOT_A_PORT
    }

    public record Validation(Path path, State state, String version) {

        public Validation {
            state = state == null ? State.MISSING : state;
            version = version == null ? "" : version;
        }

        public boolean valid() {
            return state == State.VALID;
        }
    }

    /** Runs {@code port -q version}; empty means "did not answer like a port executable". */
    @FunctionalInterface
    public interface VersionProbe {
        Optional<String> version(Path executable);
    }

    private PortExecutables() {
    }

    /** Blank clears the override; a relative or malformed path is rejected as empty. */
    public static Optional<Path> configured(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            Path path = Path.of(raw.strip());
            return path.isAbsolute() ? Optional.of(path.normalize()) : Optional.empty();
        } catch (InvalidPathException invalid) {
            return Optional.empty();
        }
    }

    /** Startup gate: a directory, a broken symlink or a non-executable file is not usable. */
    public static boolean isRunnableFile(Path path) {
        if (path == null) {
            return false;
        }
        try {
            return Files.isRegularFile(path) && Files.isExecutable(path);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /**
     * Filesystem states short-circuit before the probe, so an obviously wrong path never spawns a
     * process. A probe result is required for {@link State#VALID}; a failed probe means the file is
     * executable but not MacPorts.
     */
    public static Validation validate(Path executable, VersionProbe probe) {
        if (executable == null) {
            return new Validation(null, State.MISSING, "");
        }
        try {
            if (!Files.isRegularFile(executable)) {
                return new Validation(executable, State.MISSING, "");
            }
            if (!Files.isExecutable(executable)) {
                return new Validation(executable, State.NOT_EXECUTABLE, "");
            }
        } catch (RuntimeException unavailable) {
            return new Validation(executable, State.MISSING, "");
        }
        Optional<String> version = probe == null ? Optional.empty() : probe.version(executable);
        return version
                .filter(value -> !value.isBlank())
                .map(value -> new Validation(executable, State.VALID, value.strip()))
                .orElseGet(() -> new Validation(executable, State.NOT_A_PORT, ""));
    }
}
