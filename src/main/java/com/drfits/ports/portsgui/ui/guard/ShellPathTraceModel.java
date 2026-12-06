package com.drfits.ports.portsgui.ui.guard;

import com.drfits.ports.portsgui.core.HomebrewConflicts;
import com.drfits.ports.portsgui.core.ShellPathAnalyzer;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * JavaFX-free view model behind the Guard {@code Why this happens} panel (#78).
 *
 * <p>It consumes the #79 {@link ShellPathAnalyzer.Report} that the #44 detector already ran and
 * turns it into display data: the checked startup files, the MacPorts/Homebrew precedence entries
 * with their source file and 1-based line, the bounded runtime {@code $PATH} order and a safe edit
 * snippet for the detected shell. No filesystem access, no process and no JavaFX node: the
 * controller renders exactly what this model exposes, so honest no-match and unknown-line rules
 * stay unit-testable. A line below 1 is carried as {@code 0} (unknown) and must never be printed.
 */
public final class ShellPathTraceModel {

    /** Trace lines rendered at most; the analyzer already de-duplicates directories. */
    public static final int MAX_ENTRIES = 4;
    /** Checked files named in the summary/body. */
    public static final int MAX_CHECKED_FILES = 6;
    /** Runtime {@code $PATH} entries shown before the ellipsis. */
    public static final int MAX_PATH_ENTRIES = 6;
    /** Files named inside the collapsed toggle before the ellipsis. */
    public static final int SUMMARY_FILES = 3;

    private static final List<String> PRECEDENCE_DIRECTORIES = List.of(
            "/opt/local/bin", "/opt/homebrew/bin", "/usr/local/bin");

    /** One precedence entry: directory, display file and 1-based line ({@code 0} when unknown). */
    public record Entry(String directory, String file, int line) {

        public Entry {
            directory = directory == null ? "" : directory;
            file = file == null ? "" : file;
            line = Math.max(line, 0);
        }

        /** True only when a real 1-based line is known; the UI omits the line fragment otherwise. */
        public boolean hasLine() {
            return line >= 1;
        }

        /** True when the source file can be named; an entry without a file is not traceable. */
        public boolean hasFile() {
            return !file.isBlank();
        }
    }

    private final boolean available;
    private final String shell;
    private final List<String> checkedFiles;
    private final List<Entry> entries;
    private final List<String> runtimePath;
    private final boolean runtimeTruncated;
    private final boolean checkedTruncated;

    private ShellPathTraceModel(boolean available,
                                String shell,
                                List<String> checkedFiles,
                                List<Entry> entries,
                                List<String> runtimePath,
                                boolean runtimeTruncated,
                                boolean checkedTruncated) {
        this.available = available;
        this.shell = shell;
        this.checkedFiles = List.copyOf(checkedFiles);
        this.entries = List.copyOf(entries);
        this.runtimePath = List.copyOf(runtimePath);
        this.runtimeTruncated = runtimeTruncated;
        this.checkedTruncated = checkedTruncated;
    }

    /** Panel hidden: no analysis traveled with the conflict snapshot. */
    public static ShellPathTraceModel none() {
        return new ShellPathTraceModel(false, "", List.of(), List.of(), List.of(), false, false);
    }

    /** Derives display data; {@code home} only shortens paths to {@code ~}, nothing is read. */
    public static ShellPathTraceModel of(HomebrewConflicts conflicts, Path home) {
        if (conflicts == null || conflicts.shellPath() == null) {
            return none();
        }
        ShellPathAnalyzer.Report report = conflicts.shellPath();

        List<String> files = new ArrayList<>(MAX_CHECKED_FILES);
        boolean filesTruncated = false;
        for (ShellPathAnalyzer.StartupFile file : report.files()) {
            if (files.size() >= MAX_CHECKED_FILES) {
                filesTruncated = true;
                break;
            }
            if (file == null || file.path() == null
                    || file.status() == ShellPathAnalyzer.FileStatus.MISSING) {
                continue;
            }
            String display = display(file.path(), home);
            if (!display.isBlank()) {
                files.add(display);
            }
        }

        List<Entry> entries = new ArrayList<>(MAX_ENTRIES);
        for (ShellPathAnalyzer.EffectiveEntry effective : report.effectivePath()) {
            if (entries.size() >= MAX_ENTRIES) {
                break;
            }
            if (effective == null || !PRECEDENCE_DIRECTORIES.contains(effective.directory())) {
                continue;
            }
            Entry entry = new Entry(effective.directory(), display(effective.file(), home),
                    effective.line());
            if (entry.hasFile()) {
                entries.add(entry);
            }
        }

        List<String> runtime = new ArrayList<>(MAX_PATH_ENTRIES);
        boolean truncated = false;
        for (String part : report.runtimePath()) {
            if (runtime.size() >= MAX_PATH_ENTRIES) {
                truncated = true;
                break;
            }
            if (part == null || part.isBlank()) {
                continue;
            }
            runtime.add(part);
        }

        return new ShellPathTraceModel(true, shellName(report.shell()), files, entries, runtime,
                truncated, filesTruncated);
    }

    /** False when the panel must stay hidden; true from the first analysis onward. */
    public boolean isAvailable() {
        return available;
    }

    /** Lower-case shell name shown as data, e.g. {@code zsh}; empty when unavailable. */
    public String shell() {
        return shell;
    }

    public List<String> checkedFiles() {
        return checkedFiles;
    }

    /** First {@link #SUMMARY_FILES} checked files for the collapsed toggle. */
    public List<String> summaryFiles() {
        if (checkedFiles.size() <= SUMMARY_FILES) {
            return checkedFiles;
        }
        return checkedFiles.subList(0, SUMMARY_FILES);
    }

    /** True when the toggle names fewer files than were checked, so the body carries the rest. */
    public boolean hasMoreFiles() {
        return checkedFiles.size() > SUMMARY_FILES;
    }

    /** True when the checked-file list was cut at {@link #MAX_CHECKED_FILES}. */
    public boolean isCheckedTruncated() {
        return checkedTruncated;
    }

    /** Precedence entries, highest precedence first; the first one is the winner. */
    public List<Entry> entries() {
        return entries;
    }

    public Optional<Entry> winner() {
        return entries.isEmpty() ? Optional.empty() : Optional.of(entries.get(0));
    }

    /** Entries after the winner, in precedence order. */
    public List<Entry> related() {
        if (entries.size() <= 1) {
            return List.of();
        }
        return entries.subList(1, entries.size());
    }

    /** True when at least one startup file prepends a MacPorts/Homebrew directory. */
    public boolean hasMatch() {
        return !entries.isEmpty();
    }

    /** Bounded active {@code $PATH} entries in order. */
    public List<String> runtimePath() {
        return runtimePath;
    }

    /** True when the runtime path was cut at {@link #MAX_PATH_ENTRIES}. */
    public boolean isRuntimeTruncated() {
        return runtimeTruncated;
    }

    /** Read-only example edit for the detected shell; never executed. */
    public String snippet() {
        return switch (shell) {
            case "fish" -> "set -gx PATH /opt/local/bin /opt/homebrew/bin $PATH";
            default -> "export PATH=\"/opt/local/bin:/opt/homebrew/bin:$PATH\"";
        };
    }

    private static String shellName(ShellPathAnalyzer.Shell shell) {
        if (shell == null) {
            return "";
        }
        return shell.name().toLowerCase(Locale.ROOT);
    }

    /** Home-relative display form; other paths stay absolute and raw. */
    private static String display(Path path, Path home) {
        if (path == null) {
            return "";
        }
        String raw = path.toString();
        if (raw.isBlank()) {
            return "";
        }
        if (home == null) {
            return raw;
        }
        String homeText = home.toString();
        if (homeText.isBlank()) {
            return raw;
        }
        if (raw.equals(homeText)) {
            return "~";
        }
        if (raw.startsWith(homeText + File.separator)) {
            return "~" + raw.substring(homeText.length());
        }
        return raw;
    }
}
