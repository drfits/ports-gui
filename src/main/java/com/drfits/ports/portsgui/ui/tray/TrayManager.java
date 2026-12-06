package com.drfits.ports.portsgui.ui.tray;

import com.drfits.ports.portsgui.ui.AppActions;
import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.I18n;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;

import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * Owns the tray lifecycle. State listeners live on the FX thread and publish immutable
 * models; a single coalesced drain task on the tray executor applies the latest one.
 * AWT-origin callbacks are marshalled back to FX before they touch application state.
 */
public final class TrayManager {

    private static final Logger LOG = Logger.getLogger(TrayManager.class.getName());

    private final AppState state;
    private final AppActions actions;
    private final TrayPort port;
    private final Consumer<Runnable> fxDispatch;
    private final ExecutorService trayExecutor;
    private final I18n i18n;
    private final InvalidationListener stateListener = observable -> publish();
    private final InvalidationListener localeListener = observable -> publish();
    private final AtomicReference<TrayModel> pending = new AtomicReference<>();
    private final AtomicBoolean drainScheduled = new AtomicBoolean();

    private volatile boolean active;
    private volatile boolean closed;

    public TrayManager(AppState state, AppActions actions, TrayPort port,
                       Consumer<Runnable> fxDispatch, ExecutorService trayExecutor) {
        this(state, actions, port, fxDispatch, trayExecutor, new I18n(Locale.ENGLISH));
    }

    public TrayManager(AppState state, AppActions actions, TrayPort port,
                       Consumer<Runnable> fxDispatch, ExecutorService trayExecutor, I18n i18n) {
        this.state = Objects.requireNonNull(state, "state");
        this.actions = Objects.requireNonNull(actions, "actions");
        this.port = Objects.requireNonNull(port, "port");
        this.fxDispatch = Objects.requireNonNull(fxDispatch, "fxDispatch");
        this.trayExecutor = Objects.requireNonNull(trayExecutor, "trayExecutor");
        this.i18n = Objects.requireNonNull(i18n, "i18n");
        state.prefetching().addListener(stateListener);
        state.loading().addListener(stateListener);
        state.macPortsStatus().addListener(stateListener);
        state.outdatedTotal().addListener(stateListener);
        state.installedTotal().addListener(stateListener);
        state.refreshedAt().addListener(stateListener);
        state.guardWarningCount().addListener(stateListener);
        state.updateCheckFailed().addListener(stateListener);
        state.operation().phase().addListener(stateListener);
        state.operation().indicatorVisible().addListener(stateListener);
        state.operation().title().addListener(stateListener);
        i18n.locale().addListener(localeListener);
        publish();
    }

    /**
     * Initialises AWT on the calling (main) thread. Call it before {@link #install} when the
     * app also touches AWT on the main thread (the Dock icon): concurrent first use from the
     * tray executor deadlocks on macOS and the window never paints. Never throws.
     */
    public static void warmUpAwt() {
        AwtTrayPort.warmUp();
    }

    /** Production wiring: AWT port, {@code Platform::runLater} dispatch, one daemon thread. */
    public static TrayManager system(AppState state, AppActions actions, I18n i18n) {
        return new TrayManager(state, actions, new AwtTrayPort(), Platform::runLater,
                Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "portsgui-tray");
                    thread.setDaemon(true);
                    return thread;
                }), i18n);
    }

    /** Probes and installs off the FX thread; a closed manager cancels the install. */
    public void install(Runnable showWindow, Runnable quit) {
        Objects.requireNonNull(showWindow, "showWindow");
        Objects.requireNonNull(quit, "quit");
        if (closed) {
            return;
        }
        try {
            trayExecutor.execute(() -> installNow(showWindow, quit));
        } catch (RejectedExecutionException stopped) {
            LOG.info("Tray executor already stopped; no menu-bar icon");
        }
    }

    public boolean isActive() {
        return active;
    }

    /**
     * Removes the menu-bar icon but keeps the manager usable: the next {@link #install} puts it
     * back. Used by the Settings switch, which must apply without a restart; {@link #close} stays
     * terminal for application shutdown.
     */
    public void uninstall() {
        if (closed) {
            return;
        }
        active = false;
        pending.set(null);
        try {
            trayExecutor.execute(() -> {
                try {
                    port.dispose();
                } catch (Throwable failure) {
                    LOG.info("Tray dispose failed: " + failure.getMessage());
                }
            });
        } catch (RejectedExecutionException stopped) {
            // Executor already stopped: nothing left to remove.
        }
    }

    /** Removes listeners, disposes off-thread and stops the executor; never blocks FX. */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        active = false;
        state.prefetching().removeListener(stateListener);
        state.loading().removeListener(stateListener);
        state.macPortsStatus().removeListener(stateListener);
        state.outdatedTotal().removeListener(stateListener);
        state.installedTotal().removeListener(stateListener);
        state.refreshedAt().removeListener(stateListener);
        state.guardWarningCount().removeListener(stateListener);
        state.updateCheckFailed().removeListener(stateListener);
        state.operation().phase().removeListener(stateListener);
        state.operation().indicatorVisible().removeListener(stateListener);
        state.operation().title().removeListener(stateListener);
        i18n.locale().removeListener(localeListener);
        pending.set(null);
        try {
            trayExecutor.execute(() -> {
                try {
                    port.dispose();
                } catch (Throwable failure) {
                    LOG.info("Tray dispose failed: " + failure.getMessage());
                }
            });
        } catch (RejectedExecutionException stopped) {
            // Executor already stopped: nothing left to dispose.
        }
        trayExecutor.shutdown();
    }

    private void installNow(Runnable showWindow, Runnable quit) {
        if (closed) {
            return;
        }
        try {
            if (!port.available()) {
                LOG.info("System tray unavailable; closing the window keeps quitting");
                return;
            }
            TrayModel model = pending.get();
            if (model == null) {
                model = new TrayModel(TrayModel.TITLE, "", TrayStatus.UNAVAILABLE,
                        TrayModel.Labels.of(i18n.messages()), false);
            }
            Runnable open = onFx(showWindow);
            port.install(model, new TrayCallbacks(
                    open,
                    onFx(actions::checkForUpdates),
                    onFx(actions::prefetchUpdates),
                    onFx(quit),
                    onFx(actions::showOperationLog),
                    onFx(() -> {
                        showWindow.run();
                        actions.navigateSearch();
                        actions.searchFocus();
                    }),
                    onFx(actions::updateAll)));
            if (closed) {
                port.dispose();
                return;
            }
            active = true;
            if (pending.compareAndSet(model, null)) {
                return;
            }
            scheduleDrain();
        } catch (Throwable failure) {
            active = false;
            LOG.info("Could not install the menu-bar icon: " + failure.getMessage());
        }
    }

    private void publish() {
        if (closed) {
            return;
        }
        String operationTitle = state.operation().title().get().format(i18n.messages());
        int conflicts = Math.max(0, state.guardWarningCount().get());
        pending.set(TrayModel.of(
                state.prefetching().get(),
                state.loading().get(),
                state.macPortsStatus().get(),
                state.updateCheckFailed().get(),
                state.outdatedTotal().get(),
                state.installedTotal().get(),
                conflicts,
                state.refreshedAt().get() != null,
                state.operation().indicatorVisible().get(),
                operationTitle,
                i18n.messages()));
        scheduleDrain();
    }

    private void scheduleDrain() {
        if (closed || !active || !drainScheduled.compareAndSet(false, true)) {
            return;
        }
        try {
            trayExecutor.execute(this::drain);
        } catch (RejectedExecutionException stopped) {
            drainScheduled.set(false);
        }
    }

    private void drain() {
        drainScheduled.set(false);
        if (closed || !active) {
            return;
        }
        TrayModel model = pending.getAndSet(null);
        if (model != null) {
            try {
                port.update(model);
            } catch (Throwable failure) {
                LOG.info("Tray update failed: " + failure.getMessage());
            }
        }
        if (!closed && active && pending.get() != null) {
            scheduleDrain();
        }
    }

    private Runnable onFx(Runnable action) {
        return () -> fxDispatch.accept(action);
    }
}
