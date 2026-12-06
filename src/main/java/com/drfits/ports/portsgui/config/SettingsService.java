package com.drfits.ports.portsgui.config;

import com.drfits.ports.portsgui.core.LocaleCatalog;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Typed facade over the app-owned {@code settings.json}. FX-thread friendly: gets and puts touch
 * an in-memory map only; the durable write runs on the shared background executor, one atomic file
 * replacement per change. Every accessor validates its value and falls back to the documented
 * default, and a missing or unreadable store degrades to defaults instead of failing startup.
 * No secrets are stored here.
 */
public final class SettingsService {

    private static final Logger log = Logger.getLogger(SettingsService.class.getName());

    private static final String KEY_THEME = "theme";
    private static final String KEY_LANGUAGE = "language";
    private static final String KEY_TRAY = "trayEnabled";
    private static final String KEY_CLOSE_TO_TRAY = "closeToTray";
    private static final String KEY_PORT_PATH = "portPath";
    private static final String KEY_MY_APPS_ONLY = "myAppsOnly";
    private static final String KEY_CURRENT_VERSIONS_ONLY = "currentVersionsOnly";
    private static final String KEY_UPDATE_MODE = "updateCheckMode";
    private static final String KEY_AUTO_CLOSE = "autoCloseProgress";
    private static final String KEY_PORT_CACHE = "portCacheEnabled";
    private static final String KEY_GUARD_TIME = "guard.lastRunAt";
    private static final String KEY_GUARD_HEALTHY = "guard.lastRunHealthy";
    private static final String KEY_GUARD_BROKEN = "guard.lastBrokenLinks";
    private static final String KEY_GUARD_PORTS = "guard.lastAffectedPorts";
    private static final String KEY_SYNC_RUN = "sync.lastRunAt";
    private static final String KEY_SELFUPDATE_RUN = "selfupdate.lastRunAt";

    private final SettingsStore store;
    private final Map<String, String> values;
    private final Executor flushExecutor;
    private final AtomicLong revision = new AtomicLong();

    /**
     * @param store durable storage; {@code null} disables persistence (all defaults, writes
     *              ignored)
     */
    public SettingsService(SettingsStore store, Executor flushExecutor) {
        this.store = store;
        this.values = new ConcurrentHashMap<>(store == null ? Map.of() : store.load());
        this.flushExecutor = flushExecutor == null ? Runnable::run : flushExecutor;
    }

    public Theme theme() {
        return parseTheme(get(KEY_THEME));
    }

    /** True once any theme was stored; kept for callers that distinguish unset from LIGHT. */
    public boolean hasStoredTheme() {
        return get(KEY_THEME) != null;
    }

    public void setTheme(Theme theme) {
        Objects.requireNonNull(theme, "theme");
        put(KEY_THEME, theme.name());
    }

    public Optional<Locale> language() {
        String stored = get(KEY_LANGUAGE);
        if (stored == null || stored.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(LocaleCatalog.resolve(stored));
    }

    public void setLanguage(Locale locale) {
        if (locale == null) {
            return;
        }
        put(KEY_LANGUAGE, LocaleCatalog.key(locale));
    }

    /** Configured {@code port} executable; empty means "use MacPortsLocator detection" (#8). */
    public Optional<String> portPath() {
        String stored = get(KEY_PORT_PATH);
        return stored == null || stored.isBlank() ? Optional.empty() : Optional.of(stored.strip());
    }

    public void setPortPath(String path) {
        if (path == null || path.isBlank()) {
            clearPortPath();
            return;
        }
        put(KEY_PORT_PATH, path.strip());
    }

    public void clearPortPath() {
        remove(KEY_PORT_PATH);
    }

    public boolean trayEnabled() {
        return parseBoolean(get(KEY_TRAY), true);
    }

    public void setTrayEnabled(boolean enabled) {
        put(KEY_TRAY, Boolean.toString(enabled));
    }

    /**
     * True keeps the process alive and hides the window on close. Default false: closing the
     * window quits Ports GUI, so a hidden app does not hold its heap on a small machine.
     */
    public boolean closeToTray() {
        return parseBoolean(get(KEY_CLOSE_TO_TRAY), false);
    }

    public void setCloseToTray(boolean closeToTray) {
        put(KEY_CLOSE_TO_TRAY, Boolean.toString(closeToTray));
    }

    public boolean myAppsOnly() {
        return parseBoolean(get(KEY_MY_APPS_ONLY), true);
    }

    public void setMyAppsOnly(boolean enabled) {
        put(KEY_MY_APPS_ONLY, Boolean.toString(enabled));
    }

    public boolean currentVersionsOnly() {
        return parseBoolean(get(KEY_CURRENT_VERSIONS_ONLY), true);
    }

    public void setCurrentVersionsOnly(boolean enabled) {
        put(KEY_CURRENT_VERSIONS_ONLY, Boolean.toString(enabled));
    }

    public UpdateCheckMode updateCheckMode() {
        String stored = get(KEY_UPDATE_MODE);
        if (stored != null) {
            for (UpdateCheckMode mode : UpdateCheckMode.values()) {
                if (mode.name().equals(stored)) {
                    return mode;
                }
            }
        }
        return UpdateCheckMode.SYNC;
    }

    public void setUpdateCheckMode(UpdateCheckMode mode) {
        Objects.requireNonNull(mode, "mode");
        put(KEY_UPDATE_MODE, mode.name());
    }

    public boolean portCacheEnabled() {
        return parseBoolean(get(KEY_PORT_CACHE), true);
    }

    public void setPortCacheEnabled(boolean enabled) {
        put(KEY_PORT_CACHE, Boolean.toString(enabled));
    }

    public boolean autoCloseProgress() {
        return parseBoolean(get(KEY_AUTO_CLOSE), false);
    }

    public void setAutoCloseProgress(boolean enabled) {
        put(KEY_AUTO_CLOSE, Boolean.toString(enabled));
    }

    public Optional<GuardRun> lastGuardRun() {
        String stamp = get(KEY_GUARD_TIME);
        if (stamp == null || stamp.isBlank()) {
            return Optional.empty();
        }
        try {
            Instant timestamp = Instant.ofEpochMilli(Long.parseLong(stamp.strip()));
            boolean healthy = parseBoolean(get(KEY_GUARD_HEALTHY), false);
            int brokenLinks = parseInt(get(KEY_GUARD_BROKEN), 0);
            return Optional.of(new GuardRun(timestamp, healthy, brokenLinks,
                    parsePorts(get(KEY_GUARD_PORTS))));
        } catch (RuntimeException unreadable) {
            log.log(Level.FINE, "Ignoring unreadable Guard result", unreadable);
            return Optional.empty();
        }
    }

    public void setLastGuardRun(GuardRun run) {
        if (run == null) {
            clearLastGuardRun();
            return;
        }
        put(KEY_GUARD_TIME, Long.toString(run.timestamp().toEpochMilli()));
        put(KEY_GUARD_HEALTHY, Boolean.toString(run.healthy()));
        put(KEY_GUARD_BROKEN, Integer.toString(run.brokenLinks()));
        put(KEY_GUARD_PORTS, String.join(",", run.affectedPorts()));
    }

    public void clearLastGuardRun() {
        List<String> keys = List.of(KEY_GUARD_TIME, KEY_GUARD_HEALTHY, KEY_GUARD_BROKEN,
                KEY_GUARD_PORTS);
        for (String key : keys) {
            remove(key);
        }
    }

    /**
     * Last successful run of the explicit update check for the given mode (#9). Empty means the
     * action was never run from Ports GUI – an honest state, never a fake timestamp.
     */
    public Optional<Instant> lastUpdateCheckRun(UpdateCheckMode mode) {
        return readInstant(mode == UpdateCheckMode.SELFUPDATE ? KEY_SELFUPDATE_RUN : KEY_SYNC_RUN);
    }

    /** Records a successful run for one mode; callers store only exit-code-0 completions. */
    public void setLastUpdateCheckRun(UpdateCheckMode mode, Instant timestamp) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(timestamp, "timestamp");
        put(mode == UpdateCheckMode.SELFUPDATE ? KEY_SELFUPDATE_RUN : KEY_SYNC_RUN,
                Long.toString(timestamp.toEpochMilli()));
    }

    private Optional<Instant> readInstant(String key) {
        String stored = get(key);
        if (stored == null || stored.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.ofEpochMilli(Long.parseLong(stored.strip())));
        } catch (RuntimeException unreadable) {
            log.log(Level.FINE, "Ignoring unreadable timestamp " + key, unreadable);
            return Optional.empty();
        }
    }

    private static Theme parseTheme(String stored) {
        if (stored != null) {
            for (Theme theme : Theme.values()) {
                if (theme.name().equals(stored)) {
                    return theme;
                }
            }
        }
        return Theme.LIGHT;
    }

    private static boolean parseBoolean(String stored, boolean fallback) {
        if ("true".equalsIgnoreCase(stored)) {
            return true;
        }
        if ("false".equalsIgnoreCase(stored)) {
            return false;
        }
        return fallback;
    }

    private static int parseInt(String stored, int fallback) {
        if (stored == null || stored.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(stored.strip());
        } catch (NumberFormatException invalid) {
            return fallback;
        }
    }

    private static List<String> parsePorts(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        List<String> ports = new ArrayList<>(GuardRun.MAX_PORTS);
        for (String part : stored.split(",")) {
            if (part.isBlank()) {
                continue;
            }
            ports.add(part.strip());
            if (ports.size() == GuardRun.MAX_PORTS) {
                break;
            }
        }
        return List.copyOf(ports);
    }

    private String get(String key) {
        return values.get(key);
    }

    private void put(String key, String value) {
        if (store == null) {
            return;
        }
        values.put(key, value);
        revision.incrementAndGet();
        scheduleFlush();
    }

    private void remove(String key) {
        if (store == null) {
            return;
        }
        values.remove(key);
        revision.incrementAndGet();
        scheduleFlush();
    }

    private void scheduleFlush() {
        try {
            flushExecutor.execute(this::flushQuietly);
        } catch (RuntimeException stopped) {
            // Executor already shut down during teardown: the in-memory value is still current.
        }
    }

    /** Writes the current map; a value that lands mid-write triggers one more pass. */
    private synchronized void flushQuietly() {
        if (store == null) {
            return;
        }
        try {
            long target;
            do {
                target = revision.get();
                store.save(new LinkedHashMap<>(values));
            } while (revision.get() != target);
        } catch (Exception failure) {
            log.log(Level.FINE, "Could not write settings", failure);
        }
    }

    /** Shutdown-only last flush; the only intentional synchronous settings I/O. */
    public void flush() {
        flushQuietly();
    }
}
