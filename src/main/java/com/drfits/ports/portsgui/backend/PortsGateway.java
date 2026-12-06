package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.CategoryBrowse;
import com.drfits.ports.portsgui.core.HomebrewConflicts;
import com.drfits.ports.portsgui.core.InstallPreview;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.PortDetails;
import com.drfits.ports.portsgui.core.PortEntry;
import com.drfits.ports.portsgui.core.PortSearchHit;
import com.drfits.ports.portsgui.core.SelectGroup;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Port for everything the app asks MacPorts. Implementations run the CLI off
 * the FX thread; tests substitute a fake without touching the machine.
 */
public interface PortsGateway {

    CompletableFuture<MacPortsStatus> status();

    /** Installed entries; {@code requestedOnly} runs {@code port installed requested}. */
    CompletableFuture<List<PortEntry>> installed(boolean requestedOnly);

    /** Outdated ports keyed by {@code name@installedVersion}. */
    CompletableFuture<Map<String, String>> outdated();

    /**
     * Inspector metadata for one port. Fails when the port itself cannot be read; optional
     * sections (dependencies, variants, dependents) come back empty instead of failing.
     */
    CompletableFuture<PortDetails> details(String name);

    /**
     * Install-preview snapshot for one port: the info row plus variants, dependencies and installed
     * builds. Fails only when the info row itself cannot be read; optional sections degrade to
     * empty values.
     */
    CompletableFuture<InstallPreview> preview(String name);

    /**
     * Current {@code port select} defaults, one entry per group. Fails when the summary cannot be
     * read; the inspector then hides the select section instead of failing the whole pane.
     */
    CompletableFuture<List<SelectGroup>> selectGroups();

    /**
     * Bounded {@code port search --name --description --line <term>} search with version,
     * categories and description. Fails with a human message when MacPorts cannot run; callers
     * must show that error instead of an empty result list.
     */
    CompletableFuture<List<PortSearchHit>> search(String term);

    /**
     * One read-only live browse of the given MacPorts categories: the first bounded hits, the exact
     * distinct port total and every distinct name. The default fails honestly so stub gateways stay
     * compatible; callers render the existing unavailable state.
     */
    default CompletableFuture<CategoryBrowse> categoryBrowse(List<String> macPortsCategories) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException(
                "Category browse is not available on this host"));
    }

    /**
     * Batched short descriptions for installed port names, keyed by name. Best effort: one bounded
     * CLI call, never per-row; the default returns an empty map so stub gateways stay compatible.
     */
    default CompletableFuture<Map<String, String>> descriptions(Set<String> names) {
        return CompletableFuture.completedFuture(Map.of());
    }

    /**
     * Binary names present in both MacPorts and a qualifying Homebrew prefix. Detected lazily and
     * at most once per screen; the default reports no Homebrew so stub gateways need no fixture.
     */
    default CompletableFuture<Set<String>> homebrewConflicts() {
        return CompletableFuture.completedFuture(Set.of());
    }

    /**
     * Full bounded Homebrew conflict snapshot: binary names plus the winning path and precedence
     * the inspector hero note needs (#63). One detection per screen; the default reports nothing.
     */
    default CompletableFuture<HomebrewConflicts> homebrewDetails() {
        return CompletableFuture.completedFuture(HomebrewConflicts.empty());
    }

    /**
     * Starts the read-only {@code port diagnose} stream off the FX thread. The default reports an
     * honest failure so stub gateways need no diagnostic fixture; {@link MacPortsService} streams
     * the real command.
     */
    default CompletableFuture<RunningProcess> startDiagnose(Consumer<String> sink) {
        return CompletableFuture.failedFuture(
                new UnsupportedOperationException("Diagnostics are not available on this host"));
    }

    /**
     * Whether the MacPorts install prefix is writable by the current user. Checked before a repair
     * so a custom user-owned prefix runs without an authorization prompt. The default is
     * conservative: an unknown prefix is elevated.
     */
    default CompletableFuture<Boolean> installPrefixWritable() {
        return CompletableFuture.completedFuture(false);
    }

    /**
     * Starts one unprivileged streaming command off the FX thread, used only when the install
     * prefix is writable. The default fails honestly so stub gateways stay compatible.
     */
    default CompletableFuture<RunningProcess> startUnprivileged(List<String> args,
                                                                Consumer<String> sink) {
        return CompletableFuture.failedFuture(
                new UnsupportedOperationException("Unprivileged runs are not available on this host"));
    }

    /**
     * Starts a privileged command chain off the FX thread. The returned future yields the running
     * process once the privilege adapter is chosen; output lines stream into {@code sink}.
     */
    CompletableFuture<RunningProcess> startPrivileged(List<List<String>> commands, Consumer<String> sink);

    /**
     * Leaf ports from {@code port echo leaves}: installed ports nothing else depends on. Read-only
     * and bounded by the capture limit; used only by the Clean preview.
     */
    CompletableFuture<Set<String>> leaves();
}
