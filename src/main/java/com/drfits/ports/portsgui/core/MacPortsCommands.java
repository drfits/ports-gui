package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Argv builder for the MacPorts CLI. Every command the app runs is declared
 * here so tests can assert exact argument order; no command string is assembled
 * in the UI layer.
 */
public final class MacPortsCommands {

    private MacPortsCommands() {
    }

    /**
     * {@code port version} – prints one line such as {@code Version: 2.12.7}.
     * Quiet mode is deliberately not used: {@code -q} drops the {@code Version:}
     * prefix, which the parser needs.
     */
    public static List<String> version() {
        return List.of("version");
    }

    /** {@code port -q installed} – every installed version, active and inactive. */
    public static List<String> installed() {
        return List.of("-q", "installed");
    }

    /** {@code port -q installed requested} – installed versions of explicitly requested ports. */
    public static List<String> installedRequested() {
        return List.of("-q", "installed", "requested");
    }

    /** {@code port -q installed active} – only the active variant of each port. */
    public static List<String> installedActive() {
        return List.of("-q", "installed", "active");
    }

    /** {@code port -q installed <name>} – every installed build of one port, active and inactive. */
    public static List<String> installedFor(String name) {
        return List.of("-q", "installed", requireTerm(name));
    }

    /** {@code port -q outdated} – installed versions with a newer port available. */
    public static List<String> outdated() {
        return List.of("-q", "outdated");
    }

    /** {@code port -q echo leaves} – installed leaf ports nothing else depends on. */
    public static List<String> leaves() {
        return List.of("-q", "echo", "leaves");
    }

    /**
     * {@code port diagnose} – read-only detection of common MacPorts problems. Deliberately not
     * {@code -q}: quiet mode hides the successful checks the health summary counts.
     */
    public static List<String> diagnose() {
        return List.of("diagnose");
    }

    /** {@code port rev-upgrade} – repairs broken linked binaries; needs root unless writable. */
    public static List<String> revUpgrade() {
        return List.of("rev-upgrade");
    }

    /**
     * {@code port fetch outdated} – downloads archives and distfiles for outdated ports without
     * building them. Needs root for the shared distfiles directory; no confirmation phase, so no
     * {@code -N}/{@code -y}.
     */
    public static List<String> fetchOutdated() {
        return List.of("fetch", "outdated");
    }

    /** {@code port selfupdate} – refreshes the port tree; mutating, needs root. */
    public static List<String> selfupdate() {
        return List.of("selfupdate");
    }

    /** {@code port sync} – refreshes only the PortIndex; mutating, needs root. */
    public static List<String> sync() {
        return List.of("sync");
    }

    /** {@code port upgrade outdated} – upgrades every outdated port; needs root. */
    public static List<String> upgradeOutdated() {
        return List.of("upgrade", "outdated");
    }

    /** {@code port upgrade <name>} – upgrades one port; needs root. */
    public static List<String> upgrade(String name) {
        return List.of("upgrade", requireTerm(name));
    }

    /**
     * {@code port upgrade <name> [+added …] [-removed …]} – installs and activates the newer
     * version with an explicit variant selection; needs root.
     */
    public static List<String> upgradeWithVariants(String name, List<String> added,
                                                   List<String> removed) {
        List<String> argv = new ArrayList<>();
        argv.add("upgrade");
        argv.add(requireTerm(name));
        appendVariants(argv, added, '+');
        appendVariants(argv, removed, '-');
        return List.copyOf(argv);
    }

    /** {@code port activate <name> @<version>} – selects an installed version; needs root. */
    public static List<String> activate(String name, String version) {
        return List.of("activate", requireTerm(name), atVersion(version));
    }

    /** {@code port uninstall <name> @<version>} – removes one build only; needs root. */
    public static List<String> uninstallVersion(String name, String version) {
        return List.of("uninstall", requireTerm(name), atVersion(version));
    }

    /**
     * {@code port setrequested <name>} – marks the port as a My App (requested flag); needs root.
     * Mutating, so no {@code -q}.
     */
    public static List<String> setRequested(String name) {
        return List.of("setrequested", requireTerm(name));
    }

    /** {@code port unsetrequested <name>} – clears the requested flag; needs root. */
    public static List<String> unsetRequested(String name) {
        return List.of("unsetrequested", requireTerm(name));
    }

    /** {@code port -q select --summary} – every select group with its current default. */
    public static List<String> selectSummary() {
        return List.of("-q", "select", "--summary");
    }

    /**
     * {@code port select --set <group> <choice>} – sets the system default for one group; needs
     * root. {@code none} is a valid choice and clears the group's selection.
     */
    public static List<String> selectSet(String group, String choice) {
        return List.of("select", "--set", requireToken(group), requireToken(choice));
    }

    /**
     * {@code port -N reclaim} – non-interactive reclaim of inactive builds and unneeded distfiles.
     * Mutating, needs root; still routed through the privileged operation path.
     */
    public static List<String> reclaim() {
        return List.of("-N", "reclaim");
    }

    /**
     * {@code port -N uninstall leaves} – non-interactive removal of every installed leaf port.
     * The Clean dialog only adds it after the user checks the leaf card and confirms.
     */
    public static List<String> uninstallLeaves() {
        return List.of("-N", "uninstall", "leaves");
    }

    /**
     * Ordered Clean command chain: {@code -N reclaim} at most once (it is atomic and needs both
     * reclaim cards' targets) and {@code -N uninstall leaves} after it only when requested. An
     * empty selection yields an empty chain so the caller never runs a privilege prompt for nothing.
     */
    public static List<List<String>> cleanCommands(boolean reclaim, boolean uninstallLeaves) {
        List<List<String>> commands = new ArrayList<>(2);
        if (reclaim) {
            commands.add(reclaim());
        }
        if (uninstallLeaves) {
            commands.add(uninstallLeaves());
        }
        return List.copyOf(commands);
    }

    /**
     * {@code port -N migrate} – non-interactive migration after a macOS upgrade or architecture
     * move. Mutating, needs root; only runs from the explicit migration button.
     */
    public static List<String> migrate() {
        return List.of("-N", "migrate");
    }

    /** {@code port uninstall --follow-dependencies <name>} – needs root. */
    public static List<String> uninstall(String name) {
        return List.of("uninstall", "--follow-dependencies", requireTerm(name));
    }

    /** {@code port -q search --name --exact <term>} – exact name match, no descriptions. */
    public static List<String> searchExact(String term) {
        String value = requireTerm(term);
        return List.of("-q", "search", "--name", "--exact", value);
    }

    /**
     * {@code port search --name --description --line <term>} – detailed search used by the search
     * screen. Deliberately not {@code -q}: quiet mode collapses {@code --line} output to bare port
     * names and would drop the categories and description the ranking and category filter need.
     */
    public static List<String> searchDetailed(String term) {
        return List.of("search", "--name", "--description", "--line", requireTerm(term));
    }

    /**
     * {@code port search --category C1 --category C2 … --name --description --line} – one live
     * category browse. The flag repeats because MacPorts does not accept a comma list; the form is
     * non-quiet so categories and descriptions stay in the line output.
     */
    public static List<String> categoryBrowse(List<String> categories) {
        if (categories == null || categories.isEmpty()) {
            throw new IllegalArgumentException("At least one category is required");
        }
        List<String> argv = new ArrayList<>(4 + categories.size() * 2);
        argv.add("search");
        for (String category : categories) {
            argv.add("--category");
            argv.add(requireToken(category));
        }
        argv.add("--name");
        argv.add("--description");
        argv.add("--line");
        return List.copyOf(argv);
    }

    /**
     * {@code port search --name --line --regex <expression>} – one bounded batch lookup used only
     * for installed-row descriptions. Deliberately not {@code -q}: quiet mode drops the
     * tab-separated description column.
     */
    public static List<String> searchNames(String expression) {
        return List.of("search", "--name", "--line", "--regex", requireTerm(expression));
    }

    /** {@code port -q info <name>} – metadata for one port. */
    public static List<String> info(String name) {
        String value = requireTerm(name);
        return List.of("-q", "info", value);
    }

    /**
     * {@code port -q info --index --line <fields> all} – the whole catalogue in one process, one
     * tab-separated line per port. Used only by the cache prewarm, never by a user action.
     */
    public static List<String> bulkInfo() {
        List<String> argv = new ArrayList<>(bulkInfoFields());
        argv.add("all");
        return List.copyOf(argv);
    }

    /**
     * {@code port -q info --index --line <fields> <names…>} – one batch of named ports in a single
     * process. Used to warm installed and Popular rows before the full catalogue run.
     */
    public static List<String> bulkInfo(List<String> names) {
        if (names == null || names.isEmpty()) {
            throw new IllegalArgumentException("At least one port name is required");
        }
        List<String> argv = new ArrayList<>(bulkInfoFields().size() + names.size());
        argv.addAll(bulkInfoFields());
        for (String name : names) {
            argv.add(requireTerm(name));
        }
        return List.copyOf(argv);
    }

    private static List<String> bulkInfoFields() {
        return List.of("-q", "info", "--index", "--line", "--name", "--version", "--revision",
                "--categories", "--platforms", "--homepage", "--license", "--maintainers",
                "--description", "--long_description", "--variants", "--depends");
    }

    /** {@code port -q info --homepage --description <name>} – positional homepage and summary. */
    public static List<String> infoFields(String name) {
        return List.of("-q", "info", "--homepage", "--description", requireTerm(name));
    }

    /** {@code port -q info --license <name>} – one license value printed as a bare line. */
    public static List<String> infoLicense(String name) {
        return List.of("-q", "info", "--license", requireTerm(name));
    }

    /** {@code port -q info --maintainers <name>} – handles printed as one comma-separated line. */
    public static List<String> infoMaintainers(String name) {
        return List.of("-q", "info", "--maintainers", requireTerm(name));
    }

    /**
     * {@code port -q info --long_description <name>} – the full text, printed as multiple lines.
     * Deliberately one field per read: quiet output is positional, so the multi-line value cannot
     * be mixed with the homepage and summary without becoming ambiguous.
     */
    public static List<String> infoLongDescription(String name) {
        return List.of("-q", "info", "--long_description", requireTerm(name));
    }

    /**
     * {@code port -q info --index --line …} – one tab-separated row with the install-preview
     * fields. {@code --index} avoids reading the Portfile and keeps the preview fast.
     */
    public static List<String> infoPreview(String name) {
        return List.of("-q", "info", "--index", "--line", "--version", "--categories",
                "--maintainers", "--platforms", "--homepage", "--license", "--description",
                requireTerm(name));
    }

    /** {@code port -q contents --size --units B <name>} – per-file byte sizes, installed only. */
    public static List<String> contentsSize(String name) {
        return List.of("-q", "contents", "--size", "--units", "B", requireTerm(name));
    }

    /** {@code port -q deps <name>} – dependencies grouped by build/runtime role. */
    public static List<String> deps(String name) {
        return List.of("-q", "deps", requireTerm(name));
    }

    /** {@code port -q variants <name>} – available variants and the default marker. */
    public static List<String> variants(String name) {
        return List.of("-q", "variants", requireTerm(name));
    }

    /** {@code port -q dependents <name>} – ports that depend on the named port. */
    public static List<String> dependents(String name) {
        return List.of("-q", "dependents", requireTerm(name));
    }

    /**
     * {@code port install <name> [+added …] [-removed …]} – added variants are placed before
     * removed ones. Variants are trimmed, blank entries are ignored, and a leading {@code +} or
     * {@code -} is added only when the caller did not supply one.
     */
    public static List<String> installWithVariants(String name, List<String> added,
                                                   List<String> removed) {
        List<String> argv = new ArrayList<>();
        argv.add("install");
        argv.add(requireTerm(name));
        appendVariants(argv, added, '+');
        appendVariants(argv, removed, '-');
        return List.copyOf(argv);
    }

    private static void appendVariants(List<String> argv, List<String> variants, char sign) {
        if (variants == null) {
            return;
        }
        for (String variant : variants) {
            if (variant == null || variant.isBlank()) {
                continue;
            }
            String value = variant.strip();
            char first = value.charAt(0);
            if (first == '+' || first == '-') {
                argv.add(value);
            } else {
                argv.add(sign + value);
            }
        }
    }

    private static String atVersion(String version) {
        String value = requireTerm(version);
        if (value.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("version must not contain whitespace");
        }
        return value.startsWith("@") ? value : "@" + value;
    }

    /** Rejects blank, embedded whitespace and a leading dash that {@code port} would read as a flag. */
    private static String requireToken(String token) {
        String value = token == null ? "" : token.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("select token must not be blank");
        }
        if (value.startsWith("-")) {
            throw new IllegalArgumentException("select token must not start with '-'");
        }
        if (value.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("select token must not contain whitespace");
        }
        return value;
    }

    private static String requireTerm(String term) {
        if (term == null || term.isBlank()) {
            throw new IllegalArgumentException("port name must not be blank");
        }
        return term.trim();
    }
}
