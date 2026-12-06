package com.drfits.ports.portsgui.backend;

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

/** Honest state when no {@code port} executable exists on this host. */
public final class UnavailablePortsGateway implements PortsGateway {

    @Override
    public CompletableFuture<MacPortsStatus> status() {
        return CompletableFuture.completedFuture(new MacPortsStatus.NotFound());
    }

    @Override
    public CompletableFuture<List<PortEntry>> installed(boolean requestedOnly) {
        return CompletableFuture.completedFuture(List.of());
    }

    @Override
    public CompletableFuture<Map<String, String>> outdated() {
        return CompletableFuture.completedFuture(Map.of());
    }

    @Override
    public CompletableFuture<PortDetails> details(String name) {
        return CompletableFuture.failedFuture(
                new IllegalStateException("MacPorts is not available on this host"));
    }

    @Override
    public CompletableFuture<InstallPreview> preview(String name) {
        return CompletableFuture.failedFuture(
                new IllegalStateException("MacPorts is not available on this host"));
    }

    @Override
    public CompletableFuture<List<SelectGroup>> selectGroups() {
        return CompletableFuture.failedFuture(
                new IllegalStateException("MacPorts is not available on this host"));
    }

    @Override
    public CompletableFuture<List<PortSearchHit>> search(String term) {
        return CompletableFuture.failedFuture(
                new IllegalStateException("MacPorts is not available on this host"));
    }

    @Override
    public CompletableFuture<RunningProcess> startPrivileged(List<List<String>> commands,
                                                             Consumer<String> sink) {
        return CompletableFuture.failedFuture(
                new IllegalStateException("MacPorts is not available on this host"));
    }

    @Override
    public CompletableFuture<Set<String>> leaves() {
        return CompletableFuture.failedFuture(
                new IllegalStateException("MacPorts is not available on this host"));
    }
}
