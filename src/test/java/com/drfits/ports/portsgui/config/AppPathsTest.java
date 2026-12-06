package com.drfits.ports.portsgui.config;

import com.drfits.ports.portsgui.core.OsPlatform;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AppPathsTest {

    private static final Path HOME = Path.of("/home/mira");

    @Test
    void macUsesApplicationSupport() {
        AppPaths paths = new AppPaths(OsPlatform.MAC, Map.of(), HOME);
        assertEquals(HOME.resolve("Library/Application Support/com.drfits.ports.portsgui"), paths.configDir());
        assertEquals(paths.configDir().resolve("settings.json"), paths.settingsFile());
    }

    @Test
    void macCacheLivesUnderTheUserLibrary() {
        AppPaths paths = new AppPaths(OsPlatform.MAC, Map.of(), HOME);
        assertEquals(HOME.resolve("Library/Caches/com.drfits.ports.portsgui"), paths.cacheDir());
    }

    @Test
    void linuxCacheFollowsXdgCacheHome() {
        AppPaths paths = new AppPaths(OsPlatform.LINUX, Map.of("XDG_CACHE_HOME", "/cache"), HOME);
        assertEquals(Path.of("/cache/com.drfits.ports.portsgui"), paths.cacheDir());
        assertEquals(HOME.resolve(".cache/com.drfits.ports.portsgui"),
                new AppPaths(OsPlatform.LINUX, Map.of(), HOME).cacheDir());
    }

    @Test
    void linuxUsesXdgConfigHome() {
        AppPaths paths = new AppPaths(OsPlatform.LINUX, Map.of("XDG_CONFIG_HOME", "/xdg"), HOME);
        assertEquals(Path.of("/xdg/com.drfits.ports.portsgui"), paths.configDir());
    }

    @Test
    void linuxFallsBackToDotConfig() {
        AppPaths paths = new AppPaths(OsPlatform.LINUX, Map.of(), HOME);
        assertEquals(HOME.resolve(".config/com.drfits.ports.portsgui"), paths.configDir());
    }

    @Test
    void blankXdgConfigHomeIsIgnored() {
        AppPaths paths = new AppPaths(OsPlatform.LINUX, Map.of("XDG_CONFIG_HOME", "  "), HOME);
        assertEquals(HOME.resolve(".config/com.drfits.ports.portsgui"), paths.configDir());
    }

    @Test
    void windowsUsesAppData() {
        AppPaths paths = new AppPaths(OsPlatform.WINDOWS,
                Map.of("APPDATA", "C:\\Users\\mira\\AppData\\Roaming"), HOME);
        assertEquals(Path.of("C:\\Users\\mira\\AppData\\Roaming/com.drfits.ports.portsgui"), paths.configDir());
    }

    @Test
    void windowsFallsBackToHomeAppData() {
        AppPaths paths = new AppPaths(OsPlatform.WINDOWS, Map.of(), HOME);
        assertEquals(HOME.resolve("AppData/Roaming/com.drfits.ports.portsgui"), paths.configDir());
    }
}
