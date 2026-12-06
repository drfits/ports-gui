package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Human-readable transfer format for the {@code My Apps} selection: requested ports with the
 * variants of their active build, one {@code name +variant} line each. Parsing, serialization and
 * the installed/uninstalled split are pure so the format is unit tested without a display, JavaFX
 * or a process.
 *
 * <p>Every input is bounded: a file is read only below {@link #MAX_BYTES}, at most
 * {@link #MAX_LINES} lines are parsed, and a profile holds at most {@link #MAX_ENTRIES} ports with
 * {@link #MAX_VARIANTS} variants each. A malformed line rejects the whole file instead of a partial
 * import; the caller installs nothing until the user confirms.
 */
public final class MyAppsProfile {

    public static final String DEFAULT_FILE_NAME = "ports-gui-my-apps.txt";
    public static final int MAX_BYTES = 128 * 1024;
    public static final int MAX_LINES = 2_000;
    public static final int MAX_ENTRIES = 500;
    public static final int MAX_VARIANTS = 16;
    public static final int MAX_NAME_LENGTH = 64;

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");
    private static final Pattern VARIANT = Pattern.compile("\\+[A-Za-z0-9][A-Za-z0-9._+-]{0,63}");
    private static final String BOM = "\uFEFF";

    private MyAppsProfile() {
    }

    /** One port line: the name and its added variants, each keeping the leading {@code +}. */
    public record Entry(String name, List<String> variants) {

        public Entry {
            name = name == null ? "" : name.strip();
            if (!NAME.matcher(name).matches()) {
                throw new IllegalArgumentException("invalid port name: " + name);
            }
            List<String> safe = new ArrayList<>(MAX_VARIANTS);
            if (variants != null) {
                for (String variant : variants) {
                    if (safe.size() >= MAX_VARIANTS) {
                        break;
                    }
                    if (variant != null && VARIANT.matcher(variant).matches()
                            && !safe.contains(variant)) {
                        safe.add(variant);
                    }
                }
            }
            variants = List.copyOf(safe);
        }

        /** One profile line exactly as it is written to and read from the file. */
        public String line() {
            return variants.isEmpty() ? name : name + " " + String.join(" ", variants);
        }
    }

    /** Why a file could not become a profile; the UI owns the localized text for each. */
    public enum Problem {
        NONE, UNREADABLE, TOO_LARGE, EMPTY, MALFORMED
    }

    /** A parse outcome: either entries with {@link Problem#NONE}, or one problem and no entries. */
    public record Result(List<Entry> entries, Problem problem) {

        public Result {
            entries = entries == null ? List.of() : List.copyOf(entries);
            problem = problem == null ? Problem.NONE : problem;
        }

        public boolean loaded() {
            return problem == Problem.NONE;
        }
    }

    /** Parsed entries split against the local install; found = installable + already installed. */
    public record Plan(List<Entry> installable, List<String> alreadyInstalled) {

        public Plan {
            installable = installable == null ? List.of() : List.copyOf(installable);
            alreadyInstalled = alreadyInstalled == null
                    ? List.of() : List.copyOf(alreadyInstalled);
        }

        public int found() {
            return installable.size() + alreadyInstalled.size();
        }
    }

    /** Requested ports, active builds only, with their active variants, sorted by name. */
    public static List<Entry> fromInstalled(List<PortEntry> requested) {
        if (requested == null || requested.isEmpty()) {
            return List.of();
        }
        Map<String, Entry> byName = new LinkedHashMap<>();
        for (PortEntry port : requested) {
            if (port == null || !port.active()) {
                continue;
            }
            List<String> variants = splitVariants(port.variants());
            Entry existing = byName.get(port.name());
            if (existing == null) {
                byName.put(port.name(), new Entry(port.name(), variants));
            } else {
                List<String> merged = new ArrayList<>(existing.variants());
                for (String variant : variants) {
                    if (merged.size() >= MAX_VARIANTS) {
                        break;
                    }
                    if (!merged.contains(variant)) {
                        merged.add(variant);
                    }
                }
                byName.put(port.name(), new Entry(port.name(), merged));
            }
            if (byName.size() >= MAX_ENTRIES) {
                break;
            }
        }
        List<Entry> sorted = new ArrayList<>(byName.values());
        sorted.sort(Comparator.comparing(Entry::name));
        return List.copyOf(sorted);
    }

    /** Deterministic export text: header comment, then one line per port sorted by name. */
    public static String serialize(List<Entry> entries, LocalDate date) {
        LocalDate day = date == null ? LocalDate.now() : date;
        StringBuilder out = new StringBuilder(64);
        out.append("# Ports GUI – My Apps\n");
        out.append("# Generated ").append(day).append('\n');
        out.append("#\n");
        if (entries != null) {
            List<Entry> sorted = new ArrayList<>(entries.size());
            for (Entry entry : entries) {
                if (entry != null) {
                    sorted.add(entry);
                }
            }
            sorted.sort(Comparator.comparing(Entry::name));
            for (Entry entry : sorted) {
                out.append(entry.line()).append('\n');
            }
        }
        return out.toString();
    }

    /** Parses a profile from text already in memory. Never throws for malformed input. */
    public static Result parse(String text) {
        if (text == null) {
            return problem(Problem.EMPTY);
        }
        String body = text.startsWith(BOM) ? text.substring(BOM.length()) : text;
        String[] lines = body.split("\\R", -1);
        if (lines.length > MAX_LINES) {
            return problem(Problem.TOO_LARGE);
        }
        Map<String, Entry> entries = new LinkedHashMap<>();
        boolean malformed = false;
        for (String raw : lines) {
            String line = raw == null ? "" : raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            Entry parsed = parseLine(line);
            if (parsed == null) {
                malformed = true;
                continue;
            }
            Entry existing = entries.get(parsed.name());
            entries.put(parsed.name(), existing == null ? parsed : merge(existing, parsed));
            if (entries.size() > MAX_ENTRIES) {
                return problem(Problem.TOO_LARGE);
            }
        }
        if (malformed) {
            return problem(Problem.MALFORMED);
        }
        if (entries.isEmpty()) {
            return problem(Problem.EMPTY);
        }
        return new Result(List.copyOf(entries.values()), Problem.NONE);
    }

    /**
     * Reads and parses a profile file. Size is checked before reading, so a huge or binary file is
     * rejected without loading it; IO failures become {@link Problem#UNREADABLE}.
     */
    public static Result read(Path file) {
        Objects.requireNonNull(file, "file");
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES) {
                return problem(Files.isRegularFile(file)
                        ? Problem.TOO_LARGE : Problem.UNREADABLE);
            }
            return parse(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException failure) {
            return problem(Problem.UNREADABLE);
        }
    }

    /** Splits parsed entries into ports to install and names already present on this Mac. */
    public static Plan plan(List<Entry> entries, Collection<String> installedNames) {
        Set<String> installed = new LinkedHashSet<>();
        if (installedNames != null) {
            for (String name : installedNames) {
                if (name != null && !name.isBlank()) {
                    installed.add(name.strip());
                }
            }
        }
        List<Entry> installable = new ArrayList<>();
        List<String> alreadyInstalled = new ArrayList<>();
        if (entries != null) {
            for (Entry entry : entries) {
                if (entry == null) {
                    continue;
                }
                if (installed.contains(entry.name())) {
                    alreadyInstalled.add(entry.name());
                } else {
                    installable.add(entry);
                }
            }
        }
        return new Plan(installable, alreadyInstalled);
    }

    private static Entry parseLine(String line) {
        String[] tokens = line.split("\\s+");
        if (tokens.length < 1 || tokens.length > MAX_VARIANTS + 1
                || !NAME.matcher(tokens[0]).matches()) {
            return null;
        }
        List<String> variants = new ArrayList<>(Math.min(tokens.length - 1, MAX_VARIANTS));
        for (int index = 1; index < tokens.length; index++) {
            if (!VARIANT.matcher(tokens[index]).matches()) {
                return null;
            }
            if (!variants.contains(tokens[index])) {
                variants.add(tokens[index]);
            }
        }
        return new Entry(tokens[0], variants);
    }

    private static Entry merge(Entry first, Entry second) {
        List<String> variants = new ArrayList<>(first.variants());
        for (String variant : second.variants()) {
            if (variants.size() >= MAX_VARIANTS) {
                break;
            }
            if (!variants.contains(variant)) {
                variants.add(variant);
            }
        }
        return new Entry(first.name(), variants);
    }

    private static List<String> splitVariants(String labelled) {
        if (labelled == null || labelled.isBlank()) {
            return List.of();
        }
        List<String> variants = new ArrayList<>(MAX_VARIANTS);
        for (String part : labelled.split("\\+")) {
            if (variants.size() >= MAX_VARIANTS) {
                break;
            }
            String token = "+" + part.strip();
            if (token.length() > 1 && VARIANT.matcher(token).matches()) {
                variants.add(token);
            }
        }
        return variants;
    }

    private static Result problem(Problem problem) {
        return new Result(List.of(), problem);
    }
}
