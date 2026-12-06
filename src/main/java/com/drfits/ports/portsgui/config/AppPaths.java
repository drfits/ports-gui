package com.drfits.ports.portsgui.config;

import com.drfits.ports.portsgui.core.OsPlatform;

import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * OS config directory and the files inside it. Pure: platform, environment and
 * home directory are injected, so tests never read the real user profile.
 */
public final class AppPaths {

    /** Bundle identifier; also the on-disk folder name, per Apple's file-system conventions. */
    public static final String APP_DIR_NAME = "com.drfits.ports.portsgui";
    public static final String SETTINGS_FILE = "settings.json";

    private final OsPlatform platform;
    private final Map<String, String> env;
    private final Path home;

    public AppPaths(OsPlatform platform, Map<String, String> env, Path home) {
        this.platform = Objects.requireNonNull(platform, "platform");
        this.env = env == null ? Map.of() : Map.copyOf(env);
        this.home = Objects.requireNonNull(home, "home");
    }

    public static AppPaths system() {
        return new AppPaths(OsPlatform.detect(), System.getenv(),
                Path.of(System.getProperty("user.home", ".")));
    }

    public OsPlatform platform() {
        return platform;
    }

    public Map<String, String> env() {
        return env;
    }

    public Path home() {
        return home;
    }

    public Path configDir() {
        return switch (platform) {
            case MAC -> home.resolve("Library").resolve("Application Support").resolve(APP_DIR_NAME);
            case LINUX -> nonBlank(env.get("XDG_CONFIG_HOME"))
                    .map(value -> Path.of(value).resolve(APP_DIR_NAME))
                    .orElseGet(() -> home.resolve(".config").resolve(APP_DIR_NAME));
            case WINDOWS -> nonBlank(env.get("APPDATA"))
                    .map(value -> Path.of(value).resolve(APP_DIR_NAME))
                    .orElseGet(() -> home.resolve("AppData").resolve("Roaming").resolve(APP_DIR_NAME));
        };
    }

    public Path settingsFile() {
        return configDir().resolve(SETTINGS_FILE);
    }

    /** Rebuildable data: the OS may delete it, and losing it only costs one prewarm. */
    public Path cacheDir() {
        return switch (platform) {
            case MAC -> home.resolve("Library").resolve("Caches").resolve(APP_DIR_NAME);
            case LINUX -> nonBlank(env.get("XDG_CACHE_HOME"))
                    .map(value -> Path.of(value).resolve(APP_DIR_NAME))
                    .orElseGet(() -> home.resolve(".cache").resolve(APP_DIR_NAME));
            case WINDOWS -> nonBlank(env.get("LOCALAPPDATA"))
                    .map(value -> Path.of(value).resolve(APP_DIR_NAME).resolve("Cache"))
                    .orElseGet(() -> home.resolve("AppData").resolve("Local")
                            .resolve(APP_DIR_NAME).resolve("Cache"));
        };
    }

    private static Optional<String> nonBlank(String value) {
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value);
    }
}
