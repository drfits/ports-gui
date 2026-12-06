package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.backend.CacheAdminPort;
import com.drfits.ports.portsgui.backend.DiskUsagePort;
import com.drfits.ports.portsgui.backend.EnvironmentSnapshotPort;
import com.drfits.ports.portsgui.backend.MacPortsDiskUsage;
import com.drfits.ports.portsgui.backend.MacPortsLocator;
import com.drfits.ports.portsgui.backend.MacPortsPortIndex;
import com.drfits.ports.portsgui.backend.MacPortsService;
import com.drfits.ports.portsgui.backend.PortCacheAdmin;
import com.drfits.ports.portsgui.backend.PortCacheLoader;
import com.drfits.ports.portsgui.backend.MacPortsSourcesReader;
import com.drfits.ports.portsgui.backend.MacPortsVersionProbe;
import com.drfits.ports.portsgui.backend.MacUrlOpener;
import com.drfits.ports.portsgui.backend.MockPortsGateway;
import com.drfits.ports.portsgui.backend.PortIndexPort;
import com.drfits.ports.portsgui.backend.PortsGateway;
import com.drfits.ports.portsgui.backend.ProbeEnvironmentSnapshots;
import com.drfits.ports.portsgui.backend.ProcessEnvironmentCommands;
import com.drfits.ports.portsgui.backend.UnavailableDiskUsage;
import com.drfits.ports.portsgui.backend.UnavailablePortIndex;
import com.drfits.ports.portsgui.backend.UnavailablePortsGateway;
import com.drfits.ports.portsgui.backend.UrlOpener;
import com.drfits.ports.portsgui.backend.VirtualThreadProcessRunner;
import com.drfits.ports.portsgui.config.AppPaths;
import com.drfits.ports.portsgui.config.JsonSettingsStore;
import com.drfits.ports.portsgui.config.SettingsService;
import com.drfits.ports.portsgui.config.SettingsStore;
import com.drfits.ports.portsgui.core.CuratedCatalog;
import com.drfits.ports.portsgui.core.EnvironmentProbe;
import com.drfits.ports.portsgui.core.InstallDateResolver;
import com.drfits.ports.portsgui.core.MacPortsInstallation;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.PortIndexStamp;
import com.drfits.ports.portsgui.ui.AppActions;
import com.drfits.ports.portsgui.ui.AppState;
import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.MainController;
import com.drfits.ports.portsgui.ui.SettingsController;
import com.drfits.ports.portsgui.ui.SystemTheme;
import com.drfits.ports.portsgui.ui.ThemeManager;
import com.drfits.ports.portsgui.core.HeapTuning;
import com.drfits.ports.portsgui.core.sqlite.NativeSqlite;
import com.drfits.ports.portsgui.core.sqlite.PortCache;
import com.drfits.ports.portsgui.ui.ViewLoader;
import com.drfits.ports.portsgui.ui.WindowLifecycle;
import com.drfits.ports.portsgui.ui.ports.PortsController;
import com.drfits.ports.portsgui.ui.guard.GuardController;
import com.drfits.ports.portsgui.ui.search.SearchController;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Composition root: paths, settings, gateway, disk-usage port, state, executor and the
 * controller factory. No DI framework, no service locator, no statics.
 */
final class AppContext implements ViewLoader, AutoCloseable {

    private static final Logger LOG = Logger.getLogger(AppContext.class.getName());
    private static final int MAX_CONTROLLERS = 8;

    private final AppPaths paths;
    private final SettingsService settingsService;
    private final AppState state = new AppState();
    private final AppActions actions = new AppActions();
    private final ExecutorService ioExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final PortsGateway gateway;
    /** Catalogue cache; null on hosts without MacPorts, without SQLite or in mock mode. */
    private final PortCache portCache;
    private final CacheAdminPort cacheAdmin;
    private volatile PortCacheLoader cacheLoader;
    private final MacPortsInstallation installation;
    private final DiskUsagePort diskUsage;
    private final PortIndexPort indexPort;
    private final InstallDateResolver installDates;
    private final EnvironmentSnapshotPort environmentSnapshots;
    private final CuratedCatalog curatedCatalog = new CuratedCatalog();
    private final UrlOpener urlOpener;
    private final ThemeManager themeManager;
    private final I18n i18n;
    private final List<AutoCloseable> controllers = new ArrayList<>(4);
    /** View root to its FXML controller, so a hidden window can drop a cached route cleanly. */
    private final Map<Parent, AutoCloseable> viewControllers = new IdentityHashMap<>();

    AppContext(AppPaths paths) {
        this(paths, null, null, null, Locale.getDefault());
    }

    /** Test seam: inject a fake gateway without touching the real machine. */
    AppContext(AppPaths paths, PortsGateway gateway) {
        this(paths, gateway, null, null, Locale.getDefault());
    }

    AppContext(AppPaths paths, PortsGateway gateway, DiskUsagePort diskUsage) {
        this(paths, gateway, diskUsage, null, Locale.getDefault());
    }

    AppContext(AppPaths paths, PortsGateway gateway, DiskUsagePort diskUsage,
               UrlOpener urlOpener) {
        this(paths, gateway, diskUsage, urlOpener, Locale.getDefault());
    }

    /** Test seam: an explicit initial locale keeps the suite independent of the host. */
    AppContext(AppPaths paths, PortsGateway gateway, DiskUsagePort diskUsage,
               UrlOpener urlOpener, Locale initialLocale) {
        this(paths, gateway, diskUsage, urlOpener, initialLocale, null);
    }

    /** Test seam: an explicit date resolver keeps UI date tests off the real MacPorts tree. */
    AppContext(AppPaths paths, PortsGateway gateway, DiskUsagePort diskUsage,
               UrlOpener urlOpener, Locale initialLocale, InstallDateResolver installDates) {
        this(paths, gateway, diskUsage, urlOpener, initialLocale, installDates, null);
    }

    /** Full composition without an explicit environment port; the read-only probe is built here. */
    AppContext(AppPaths paths, PortsGateway gateway, DiskUsagePort diskUsage,
               UrlOpener urlOpener, Locale initialLocale, InstallDateResolver installDates,
               SettingsStore settingsStore) {
        this(paths, gateway, diskUsage, urlOpener, initialLocale, installDates, settingsStore,
                null);
    }

    /**
     * Full composition. A {@code null} settings store means the app-owned JSON file under
     * {@link AppPaths#configDir()}; tests pass a temp-backed store. A {@code null} environment port
     * wires the #91 read-only probe to the same gateway and PortIndex port the Guard view uses.
     */
    AppContext(AppPaths paths, PortsGateway gateway, DiskUsagePort diskUsage,
               UrlOpener urlOpener, Locale initialLocale, InstallDateResolver installDates,
               SettingsStore settingsStore, EnvironmentSnapshotPort environmentSnapshots) {
        this.paths = Objects.requireNonNull(paths, "paths");
        SettingsStore store = settingsStore != null
                ? settingsStore
                : new JsonSettingsStore(paths.settingsFile());
        this.settingsService = new SettingsService(store, ioExecutor);
        // The app follows the system appearance only (#157); a stored theme is ignored.
        this.state.theme().set(com.drfits.ports.portsgui.config.Theme.SYSTEM);
        this.state.requestedOnly().set(settingsService.myAppsOnly());
        this.state.activeOnly().set(settingsService.currentVersionsOnly());
        // Single writer for the Installed filters (#127): attach after the startup seed so a
        // launch never rewrites the stored values; each user change (or Clear filters) writes once.
        this.state.requestedOnly().addListener(
                (observable, old, value) -> settingsService.setMyAppsOnly(value));
        this.state.activeOnly().addListener(
                (observable, old, value) -> settingsService.setCurrentVersionsOnly(value));
        Locale startupLocale = initialLocale != null
                ? initialLocale
                : settingsService.language().orElse(Locale.getDefault());
        this.i18n = new I18n(startupLocale);
        this.themeManager = new ThemeManager(state, settingsService, SystemTheme.current());
        // Locate once, share the executable between the gateway, disk port and date resolver.
        // A configured override from Settings (#8) wins only when it is a runnable file; anything
        // else falls back to detection so a stale preference never blocks startup.
        Optional<Path> detected = gateway == null
                ? new MacPortsLocator(paths.env()).locate()
                : Optional.empty();
        this.installation = gateway == null
                ? MacPortsInstallation.resolve(detected, settingsService.portPath().orElse(""))
                : MacPortsInstallation.none();
        Optional<Path> executable = installation.effective();
        this.portCache = gateway == null ? executable.map(this::createPortCache).orElse(null) : null;
        if (portCache != null) {
            portCache.setEnabled(settingsService.portCacheEnabled());
        }
        this.cacheAdmin = portCache == null ? null : new PortCacheAdmin(portCache, this::refreshPortCache);
        this.gateway = gateway != null
                ? gateway
                : MockPortsGateway.fromEnvironment()
                        .or(() -> executable.map(this::createGateway))
                        .orElseGet(UnavailablePortsGateway::new);
        this.diskUsage = diskUsage != null
                ? diskUsage
                : executable.map(this::createDiskUsage).orElseGet(UnavailableDiskUsage::new);
        this.indexPort = executable.map(this::createIndexPort).orElseGet(UnavailablePortIndex::new);
        this.installDates = installDates != null
                ? installDates
                : executable.map(this::createInstallDates)
                        .orElseGet(InstallDateResolver::unavailable);
        this.urlOpener = urlOpener != null ? urlOpener : new MacUrlOpener(ioExecutor);
        this.environmentSnapshots = environmentSnapshots != null
                ? environmentSnapshots
                : new ProbeEnvironmentSnapshots(createEnvironmentProbe(), ioExecutor);
        startCachePrewarm(executable);
    }

    /** One background rebuild per launch at most; the fingerprint check decides whether to run. */
    private void startCachePrewarm(Optional<Path> executable) {
        if (portCache == null || executable.isEmpty()) {
            return;
        }
        MacPortsDiskUsage.resolveLayout(executable.get())
                .map(layout -> layout.macPortsRoot().resolve("sources"))
                .ifPresent(sources -> {
                    cacheLoader = new PortCacheLoader(executable.get(),
                            new VirtualThreadProcessRunner(), ioExecutor, portCache, sources);
                    refreshPortCache();
                });
    }

    /**
     * Re-checks the index fingerprint and rebuilds when it changed; the loader serialises
     * overlapping requests itself.
     */
    void refreshPortCache() {
        PortCacheLoader loader = cacheLoader;
        if (loader != null) {
            loader.refresh();
        }
    }

    static AppContext system() {
        return new AppContext(AppPaths.system(), null, null, null, null, null, null);
    }

    AppPaths paths() {
        return paths;
    }

    SettingsService settingsService() {
        return settingsService;
    }

    /** Read-only installation resolution; the Settings card shows detected/configured/effective. */
    MacPortsInstallation portInstallation() {
        return installation;
    }

    AppState state() {
        return state;
    }

    AppActions actions() {
        return actions;
    }

    I18n i18n() {
        return i18n;
    }

    ThemeManager themeManager() {
        return themeManager;
    }

    private PortsGateway createGateway(Path executable) {
        return new MacPortsService(executable, new VirtualThreadProcessRunner(), ioExecutor,
                portCache == null ? com.drfits.ports.portsgui.core.PortMetadataStore.empty() : portCache);
    }

    /** Cache is optional: a host without a usable system SQLite keeps the plain CLI path. */
    private PortCache createPortCache(Path executable) {
        if (!NativeSqlite.isAvailable()) {
            return null;
        }
        try {
            Path dir = paths.cacheDir();
            java.nio.file.Files.createDirectories(dir);
            return new PortCache(dir.resolve("ports.sqlite"));
        } catch (RuntimeException | java.io.IOException unavailable) {
            LOG.log(Level.FINE, "Port cache unavailable", unavailable);
            return null;
        }
    }

    private DiskUsagePort createDiskUsage(Path executable) {
        return MacPortsDiskUsage.resolveLayout(executable)
                .<DiskUsagePort>map(layout -> new MacPortsDiskUsage(layout, ioExecutor))
                .orElseGet(UnavailableDiskUsage::new);
    }

    private PortIndexPort createIndexPort(Path executable) {
        return MacPortsDiskUsage.resolveLayout(executable)
                .map(layout -> (PortIndexPort) new MacPortsPortIndex(
                        layout.macPortsRoot().resolve("sources"), ioExecutor))
                .orElseGet(UnavailablePortIndex::new);
    }

    private InstallDateResolver createInstallDates(Path executable) {
        return MacPortsDiskUsage.resolveLayout(executable)
                .map(layout -> InstallDateResolver.of(layout.softwareDir()))
                .orElseGet(InstallDateResolver::unavailable);
    }

    /** #91 probe over the shared ports; every section degrades on its own, nothing caches. */
    private EnvironmentProbe createEnvironmentProbe() {
        return new EnvironmentProbe(
                new ProcessEnvironmentCommands(new VirtualThreadProcessRunner()),
                this::macPortsStatusWithin,
                this::portIndexWithin,
                paths.env(),
                Clock.systemUTC(),
                EnvironmentProbe.DEFAULT_TIMEOUT);
    }

    /**
     * Bridges the async gateway inside the probe's synchronous section. The wait is bounded by the
     * probe timeout and only ever runs on an I/O virtual thread.
     */
    private MacPortsStatus macPortsStatusWithin(Duration timeout) {
        try {
            MacPortsStatus status = gateway.status()
                    .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return status == null ? new MacPortsStatus.NotFound() : status;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new MacPortsStatus.NotFound();
        } catch (ExecutionException | TimeoutException failure) {
            return new MacPortsStatus.NotFound();
        }
    }

    /** Same bounded bridge for the read-only PortIndex stamp; a failure is simply unknown. */
    private Optional<PortIndexStamp> portIndexWithin(Duration timeout) {
        try {
            Optional<PortIndexStamp> stamp = indexPort.newestStamp()
                    .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return stamp == null ? Optional.empty() : stamp;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException | TimeoutException failure) {
            return Optional.empty();
        }
    }

    @Override
    public Parent loadView(String resource) {
        FXMLLoader loader = new FXMLLoader(AppContext.class.getResource(resource));
        loader.setControllerFactory(this::createController);
        Parent root;
        try {
            root = loader.load();
        } catch (IOException e) {
            throw new IllegalStateException("Could not load view " + resource, e);
        }
        Object controller = loader.getController();
        if (controller instanceof AutoCloseable closeable && controllers.contains(closeable)) {
            viewControllers.put(root, closeable);
        }
        return root;
    }

    @Override
    public void releaseView(Parent view) {
        if (view == null) {
            return;
        }
        AutoCloseable controller = viewControllers.remove(view);
        if (controller == null) {
            return;
        }
        controllers.remove(controller);
        closeQuietly(controller);
    }

    /**
     * Releases the disposable state of every live controller while the window is hidden (tray or
     * minimised). Route controllers run first, so the shell can then drop inactive view roots.
     */
    void windowHidden() {
        List<AutoCloseable> snapshot = new ArrayList<>(controllers);
        for (int index = snapshot.size() - 1; index >= 0; index--) {
            if (snapshot.get(index) instanceof WindowLifecycle lifecycle) {
                lifecycle.windowHidden();
            }
        }
        // One full collection after the caches are gone, off the FX thread. The desktop launcher
        // narrows the heap free ratios, so this is the point where Serial GC commits the shrink
        // and macOS receives the pages back; it never runs while the user can see the window.
        ioExecutor.execute(HeapTuning::shrinkAfterHide);
    }

    /** Rebuilds the screens after the window comes back from the tray or the Dock. */
    void windowShown() {
        for (AutoCloseable controller : List.copyOf(controllers)) {
            if (controller instanceof WindowLifecycle lifecycle) {
                lifecycle.windowShown();
            }
        }
    }

    private static void closeQuietly(AutoCloseable controller) {
        try {
            controller.close();
        } catch (Exception failure) {
            LOG.log(Level.FINE, "Controller close failed", failure);
        }
    }

    private Object createController(Class<?> type) {
        Object controller;
        if (type == MainController.class) {
            controller = new MainController(state, themeManager, settingsService, this, urlOpener,
                    i18n, actions, indexPort);
        } else if (type == SettingsController.class) {
            controller = new SettingsController(settingsService, i18n, state, actions,
                    installation, ioExecutor,
                    new MacPortsVersionProbe(new VirtualThreadProcessRunner()),
                    new MacPortsSourcesReader(), cacheAdmin, this::refreshPortCache);
        } else if (type == PortsController.class) {
            controller = new PortsController(state, gateway, diskUsage, urlOpener, actions, i18n,
                    installDates, settingsService::updateCheckMode, settingsService,
                    this::refreshPortCache);
        } else if (type == SearchController.class) {
            controller = new SearchController(gateway, urlOpener, i18n, state, curatedCatalog,
                    actions);
        } else if (type == GuardController.class) {
            controller = new GuardController(state, settingsService, i18n, gateway, indexPort,
                    actions, environmentSnapshots);
        } else {
            throw new IllegalStateException("No controller factory entry for " + type.getName());
        }
        if (controller instanceof AutoCloseable closeable && controllers.size() < MAX_CONTROLLERS) {
            controllers.add(closeable);
        }
        return controller;
    }

    @Override
    public void close() {
        if (portCache != null) {
            portCache.close();
        }
        for (AutoCloseable controller : controllers) {
            closeQuietly(controller);
        }
        controllers.clear();
        viewControllers.clear();
        settingsService.flush();
        ioExecutor.shutdownNow();
    }
}
