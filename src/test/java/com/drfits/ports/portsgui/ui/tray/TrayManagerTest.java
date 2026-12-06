package com.drfits.ports.portsgui.ui.tray;

import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.MessageRef;
import com.drfits.ports.portsgui.ui.AppActions;
import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.I18n;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lifecycle, coalescing and thread-boundary rules with a fake port and manual executor. */
class TrayManagerTest {

    private static final MacPortsStatus AVAILABLE =
            new MacPortsStatus.Available("2.9.2", Path.of("/opt/local/bin/port"));

    private final AppState state = new AppState();
    private final AppActions actions = new AppActions();
    private final FakeTrayPort port = new FakeTrayPort();
    private final ManualExecutor executor = new ManualExecutor();
    private final List<Runnable> dispatched = new ArrayList<>();
    private final TrayManager manager =
            new TrayManager(state, actions, port, dispatched::add, executor);

    @Test
    void installRunsOnTheExecutorNotTheCaller() {
        manager.install(() -> { }, () -> { });

        assertEquals(0, port.installs);
        executor.runAll();
        assertEquals(1, port.installs);
        assertTrue(manager.isActive());
    }

    @Test
    void menuActionsReachFxOnlyThroughTheDispatcher() {
        int[] checked = {0};
        actions.bind(() -> checked[0]++, () -> { });
        manager.install(() -> { }, () -> { });
        executor.runAll();

        port.callbacks.checkForUpdates().run();

        assertEquals(0, checked[0]);
        assertEquals(1, dispatched.size());
        dispatched.get(0).run();
        assertEquals(1, checked[0]);
    }

    @Test
    void openCallbackIsAlsoMarshalled() {
        int[] opened = {0};
        manager.install(() -> opened[0]++, () -> { });
        executor.runAll();

        port.callbacks.open().run();

        assertEquals(0, opened[0]);
        dispatched.get(0).run();
        assertEquals(1, opened[0]);
    }

    @Test
    void failedUpdateCheckIsPublishedAsUnknown() {
        manager.install(() -> { }, () -> { });
        executor.runAll();

        state.macPortsStatus().set(new MacPortsStatus.Available("2.9.2",
                Path.of("/opt/local/bin/port")));
        state.updateCheckFailed().set(true);

        executor.runAll();
        assertEquals(TrayStatus.UNKNOWN, port.lastUpdate.status());
        assertEquals("Update check failed", port.lastUpdate.text());
    }

    @Test
    void rapidStateChangesProduceOneUpdateWithTheLatestModel() {
        manager.install(() -> { }, () -> { });
        executor.runAll();

        state.prefetching().set(true);
        state.outdatedTotal().set(4);

        assertEquals(1, executor.pending());
        executor.runAll();
        assertEquals(1, port.updates);
        assertEquals(TrayStatus.DOWNLOADING, port.lastUpdate.status());
    }

    @Test
    void noUpdateIsAppliedAfterClose() {
        manager.install(() -> { }, () -> { });
        executor.runAll();
        manager.close();
        executor.runAll();
        int updatesBefore = port.updates;

        state.loading().set(true);
        executor.runAll();

        assertEquals(updatesBefore, port.updates);
        assertEquals(0, executor.pending());
    }

    @Test
    void disposeRunsExactlyOnceForRepeatedClose() {
        manager.install(() -> { }, () -> { });
        executor.runAll();

        manager.close();
        manager.close();
        executor.runAll();

        assertEquals(1, port.disposes);
        assertFalse(manager.isActive());
    }

    @Test
    void closeCancelsAnInstallThatHasNotRunYet() {
        manager.install(() -> { }, () -> { });

        manager.close();
        executor.runAll();

        assertEquals(0, port.installs);
        assertEquals(1, port.disposes);
        assertFalse(manager.isActive());
    }

    @Test
    void installFailureLeavesTheManagerInactive() {
        port.failInstall = true;
        manager.install(() -> { }, () -> { });

        executor.runAll();

        assertFalse(manager.isActive());
    }

    @Test
    void unsupportedTrayLeavesTheManagerInactive() {
        port.available = false;
        manager.install(() -> { }, () -> { });

        executor.runAll();

        assertEquals(0, port.installs);
        assertFalse(manager.isActive());
    }

    @Test
    void noopPortLeavesTheManagerInactive() {
        ManualExecutor noopExecutor = new ManualExecutor();
        TrayManager noop = new TrayManager(state, actions, new NoopTrayPort(),
                dispatched::add, noopExecutor);

        noop.install(() -> { }, () -> { });
        noopExecutor.runAll();

        assertFalse(noop.isActive());
        noop.close();
    }

    @Test
    void menuLabelsAndTooltipFollowTheLocale() {        I18n i18n = new I18n(Locale.GERMAN);
        TrayManager localized = new TrayManager(state, actions, port, dispatched::add,
                executor, i18n);
        localized.install(() -> { }, () -> { });
        executor.runAll();

        state.macPortsStatus().set(new MacPortsStatus.Available("2.9.2",
                Path.of("/opt/local/bin/port")));
        state.outdatedTotal().set(2);
        executor.runAll();

        assertEquals("Ports GUI öffnen", port.lastUpdate.labels().open());
        assertEquals("Nach Updates suchen", port.lastUpdate.labels().check());
        assertEquals("Ports durchsuchen…", port.lastUpdate.labels().search());
        assertEquals("Verfügbare Updates: 2", port.lastUpdate.text());

        i18n.setLocale(Locale.ENGLISH);
        executor.runAll();

        assertEquals("Open Ports GUI", port.lastUpdate.labels().open());
        assertEquals("Check for Updates", port.lastUpdate.labels().check());
        assertEquals("Updates available: 2", port.lastUpdate.text());
        localized.close();
    }

    @Test
    void hiddenOperationPublishesShowLogAndFinishClearsIt() {
        manager.install(() -> { }, () -> { });
        executor.runAll();
        state.macPortsStatus().set(new MacPortsStatus.Available("2.9.2",
                Path.of("/opt/local/bin/port")));

        state.operation().start(MessageRef.of("operation.upgrade", "zlib"));
        state.operation().hide();
        executor.runAll();

        assertTrue(port.lastUpdate.showLog());
        assertEquals("⚙ Upgrade zlib…", port.lastUpdate.text());
        assertEquals("Show Log", port.lastUpdate.labels().showLog());

        state.operation().succeed();
        executor.runAll();

        assertFalse(port.lastUpdate.showLog());
        assertEquals("Up to date", port.lastUpdate.text());
    }

    @Test
    void showLogCallbackIsAlsoMarshalled() {
        int[] shown = {0};
        actions.bind(null, null, () -> shown[0]++);
        manager.install(() -> { }, () -> { });
        executor.runAll();

        port.callbacks.showLog().run();

        assertEquals(0, shown[0]);
        dispatched.get(dispatched.size() - 1).run();
        assertEquals(1, shown[0]);
    }

    @Test
    void closeRemovesTheOperationListeners() {
        manager.install(() -> { }, () -> { });
        executor.runAll();
        manager.close();
        executor.runAll();
        int updatesBefore = port.updates;

        state.operation().start(MessageRef.of("operation.clean"));
        state.operation().hide();
        executor.runAll();

        assertEquals(updatesBefore, port.updates);
    }

    @Test
    void liveCountsAndConflictsReachTheMenu() {
        manager.install(() -> { }, () -> { });
        executor.runAll();

        state.macPortsStatus().set(AVAILABLE);
        state.refreshedAt().set(Instant.now());
        state.installedTotal().set(42);
        state.outdatedTotal().set(2);
        state.guardWarningCount().set(1);
        executor.runAll();

        TrayModel.Summary summary = port.lastUpdate.summary();
        assertEquals("Ports installed: 42 • Updates available: 2", summary.statusLine());
        assertEquals("PATH conflicts: 1", summary.conflictLine());
        assertTrue(summary.statusVisible());
        assertTrue(summary.updateAllEnabled());
        assertEquals("Update All (2)", summary.updateAllLine());
    }

    @Test
    void unknownGuardCountHidesTheConflictLine() {
        manager.install(() -> { }, () -> { });
        executor.runAll();

        state.macPortsStatus().set(AVAILABLE);
        state.refreshedAt().set(Instant.now());
        state.guardWarningCount().set(AppState.GUARD_UNKNOWN);
        executor.runAll();

        assertFalse(port.lastUpdate.summary().conflictVisible());
        assertEquals("", port.lastUpdate.summary().conflictLine());
    }

    @Test
    void updateAllIsDisabledAtZeroAndEnabledWithUpdates() {
        manager.install(() -> { }, () -> { });
        executor.runAll();

        state.macPortsStatus().set(AVAILABLE);
        state.refreshedAt().set(Instant.now());
        state.outdatedTotal().set(0);
        executor.runAll();
        assertFalse(port.lastUpdate.summary().updateAllEnabled());
        assertEquals("Update All (0)", port.lastUpdate.summary().updateAllLine());

        state.outdatedTotal().set(3);
        executor.runAll();
        assertTrue(port.lastUpdate.summary().updateAllEnabled());
    }

    @Test
    void searchRestoresTheWindowThenNavigatesAndFocuses() {
        List<String> calls = new ArrayList<>();
        actions.bindNavigation(() -> calls.add("installed"), () -> calls.add("navigate"));
        actions.bindSearchFocus(() -> calls.add("focus"));
        manager.install(() -> calls.add("open"), () -> { });
        executor.runAll();

        port.callbacks.search().run();

        assertTrue(calls.isEmpty());
        dispatched.get(dispatched.size() - 1).run();
        assertEquals(List.of("open", "navigate", "focus"), calls);
    }

    @Test
    void updateAllCallbackIsAlsoMarshalled() {
        int[] ran = {0};
        actions.bindPorts(null, () -> ran[0]++, null, null, null, null);
        manager.install(() -> { }, () -> { });
        executor.runAll();

        port.callbacks.updateAll().run();

        assertEquals(0, ran[0]);
        dispatched.get(dispatched.size() - 1).run();
        assertEquals(1, ran[0]);
    }

    private static final class FakeTrayPort implements TrayPort {

        boolean available = true;
        boolean failInstall;
        int installs;
        int updates;
        int disposes;
        TrayModel installedModel;
        TrayModel lastUpdate;
        TrayCallbacks callbacks;

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public void install(TrayModel model, TrayCallbacks callbacks) {
            if (failInstall) {
                throw new IllegalStateException("tray refused the icon");
            }
            installs++;
            installedModel = model;
            this.callbacks = callbacks;
        }

        @Override
        public void update(TrayModel model) {
            updates++;
            lastUpdate = model;
        }

        @Override
        public void dispose() {
            disposes++;
        }
    }

    /** Deterministic stand-in for the single tray thread. */
    private static final class ManualExecutor extends AbstractExecutorService {

        private final Deque<Runnable> tasks = new ArrayDeque<>();
        private boolean shutdown;

        @Override
        public void execute(Runnable command) {
            if (shutdown) {
                throw new RejectedExecutionException();
            }
            tasks.add(command);
        }

        int pending() {
            return tasks.size();
        }

        void runAll() {
            Runnable task;
            while ((task = tasks.poll()) != null) {
                task.run();
            }
        }

        @Override
        public void shutdown() {
            shutdown = true;
        }

        @Override
        public List<Runnable> shutdownNow() {
            shutdown = true;
            List<Runnable> left = new ArrayList<>(tasks);
            tasks.clear();
            return left;
        }

        @Override
        public boolean isShutdown() {
            return shutdown;
        }

        @Override
        public boolean isTerminated() {
            return shutdown && tasks.isEmpty();
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) {
            return isTerminated();
        }
    }
}
