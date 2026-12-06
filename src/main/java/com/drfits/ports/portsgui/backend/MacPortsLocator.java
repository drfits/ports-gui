package com.drfits.ports.portsgui.backend;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Finds the {@code port} executable. Candidate order is fixed: explicit
 * well-known install prefixes first, then every directory on {@code PATH}.
 * Missing files are normal, not an error.
 */
public final class MacPortsLocator {

    public static final List<Path> FIXED_CANDIDATES = List.of(
            Path.of("/opt/local/bin/port"),
            Path.of("/usr/local/bin/port"),
            Path.of("/opt/homebrew/bin/port"));

    private final Map<String, String> env;
    private final List<Path> fixedCandidates;

    public MacPortsLocator(Map<String, String> env) {
        this(env, FIXED_CANDIDATES);
    }

    /** Test seam: an explicit fixed-candidate list keeps the host install out of the way. */
    MacPortsLocator(Map<String, String> env, List<Path> fixedCandidates) {
        this.env = env == null ? Map.of() : Map.copyOf(env);
        this.fixedCandidates = List.copyOf(fixedCandidates);
    }

    public Optional<Path> locate() {
        return find(env, fixedCandidates);
    }

    static Optional<Path> find(Map<String, String> env, List<Path> fixedCandidates) {
        List<Path> candidates = new ArrayList<>(fixedCandidates);
        String path = env.get("PATH");
        if (path != null && !path.isBlank()) {
            for (String directory : path.split(File.pathSeparator)) {
                if (!directory.isBlank()) {
                    candidates.add(Path.of(directory).resolve("port"));
                }
            }
        }
        return candidates.stream()
                .filter(Objects::nonNull)
                .filter(Files::isRegularFile)
                .filter(Files::isExecutable)
                .findFirst();
    }
}
