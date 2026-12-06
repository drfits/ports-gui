package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.config.AppPaths;
import com.drfits.ports.portsgui.config.JsonSettingsStore;
import com.drfits.ports.portsgui.config.SettingsService;
import com.drfits.ports.portsgui.config.Theme;
import com.drfits.ports.portsgui.core.OsPlatform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Startup apply: persisted theme, language, tray flag and startup filters land before any view. */
class SettingsStartupTest {

    @TempDir
    Path home;

    private AppPaths paths() {
        return new AppPaths(OsPlatform.MAC, Map.of(), home);
    }

    private JsonSettingsStore store() {
        return new JsonSettingsStore(paths().settingsFile());
    }

    private AppContext context() {
        return new AppContext(paths(), FakePortsGateway.standard(), FakeDiskUsagePort.standard(),
                null, null, null, store());
    }

    @Test
    void persistedSettingsAreAppliedBeforeTheFirstRefresh() {
        SettingsService seed = new SettingsService(store(), Runnable::run);
        seed.setTheme(Theme.DARK);
        seed.setLanguage(Locale.GERMAN);
        seed.setTrayEnabled(false);
        seed.setMyAppsOnly(false);
        seed.setCurrentVersionsOnly(false);

        AppContext context = context();
        try {
            // #157: no stored appearance wins; the app follows the system.
            assertEquals(Theme.SYSTEM, context.state().theme().get());
            assertEquals(Theme.DARK, context.settingsService().theme(),
                    "the stale preference stays on disk but is no longer applied");
            assertEquals(Locale.GERMAN, context.i18n().localeValue());
            assertFalse(context.state().requestedOnly().get());
            assertFalse(context.state().activeOnly().get());
            assertFalse(context.settingsService().trayEnabled());
        } finally {
            context.close();
        }
    }

    @Test
    void missingSettingsUseTheDocumentedStartupDefaults() {
        AppContext context = context();
        try {
            assertEquals(Theme.SYSTEM, context.state().theme().get());
            assertTrue(context.state().requestedOnly().get());
            assertTrue(context.state().activeOnly().get());
            assertTrue(context.settingsService().trayEnabled());
        } finally {
            context.close();
        }
    }

    @Test
    void filterSettingsRoundTripThroughAFreshContext() {
        AppContext first = context();
        first.state().requestedOnly().set(false);
        first.state().activeOnly().set(false);
        first.close();

        SettingsService reread = new SettingsService(store(), Runnable::run);
        assertFalse(reread.myAppsOnly());
        assertFalse(reread.currentVersionsOnly());

        AppContext second = context();
        try {
            assertFalse(second.state().requestedOnly().get());
            assertFalse(second.state().activeOnly().get());
        } finally {
            second.close();
        }
    }
}
