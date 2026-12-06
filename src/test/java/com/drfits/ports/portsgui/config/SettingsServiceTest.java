package com.drfits.ports.portsgui.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsServiceTest {

    @TempDir
    Path tempDir;

    private JsonSettingsStore store() {
        return new JsonSettingsStore(tempDir.resolve("settings.json"));
    }

    private SettingsService service() {
        return new SettingsService(store(), Runnable::run);
    }

    @Test
    void defaultsMatchTheDocumentedValues() {
        SettingsService settings = service();

        assertEquals(Theme.LIGHT, settings.theme());
        assertFalse(settings.hasStoredTheme());
        assertTrue(settings.language().isEmpty());
        assertTrue(settings.trayEnabled());
        assertFalse(settings.closeToTray());
        assertTrue(settings.myAppsOnly());
        assertTrue(settings.currentVersionsOnly());
        assertEquals(UpdateCheckMode.SYNC, settings.updateCheckMode());
        assertFalse(settings.autoCloseProgress());
        assertTrue(settings.lastGuardRun().isEmpty());
    }

    @Test
    void portPathRoundTripsAndBlankClears() {
        SettingsService settings = service();

        assertTrue(settings.portPath().isEmpty());
        settings.setPortPath("  /custom/bin/port  ");
        assertEquals(Optional.of("/custom/bin/port"), settings.portPath());
        assertEquals(Optional.of("/custom/bin/port"), service().portPath());

        settings.clearPortPath();
        assertTrue(settings.portPath().isEmpty());

        settings.setPortPath("/opt/local/bin/port");
        settings.setPortPath("   ");
        assertTrue(settings.portPath().isEmpty(), "a blank value clears the override");
    }

    @Test
    void everyPreferenceRoundTrips() {
        SettingsService settings = service();
        Instant stamp = Instant.ofEpochMilli(1_700_000_000_000L);

        settings.setTheme(Theme.SYSTEM);
        settings.setLanguage(Locale.forLanguageTag("pt-BR"));
        settings.setTrayEnabled(false);
        settings.setCloseToTray(true);
        settings.setMyAppsOnly(false);
        settings.setCurrentVersionsOnly(false);
        settings.setUpdateCheckMode(UpdateCheckMode.SELFUPDATE);
        settings.setAutoCloseProgress(true);
        settings.setLastGuardRun(new GuardRun(stamp, false, 3, List.of("git", "zlib")));

        SettingsService reread = service();
        assertEquals(Theme.SYSTEM, reread.theme());
        assertTrue(reread.hasStoredTheme());
        assertEquals(Locale.forLanguageTag("pt-BR"), reread.language().orElseThrow());
        assertFalse(reread.trayEnabled());
        assertTrue(reread.closeToTray());
        assertFalse(reread.myAppsOnly());
        assertFalse(reread.currentVersionsOnly());
        assertEquals(UpdateCheckMode.SELFUPDATE, reread.updateCheckMode());
        assertTrue(reread.autoCloseProgress());
        GuardRun run = reread.lastGuardRun().orElseThrow();
        assertEquals(stamp, run.timestamp());
        assertFalse(run.healthy());
        assertEquals(3, run.brokenLinks());
        assertEquals(List.of("git", "zlib"), run.affectedPorts());
    }

    @Test
    void lastSuccessfulUpdateCheckRunIsStoredPerMode() {
        SettingsService settings = service();
        Instant syncStamp = Instant.ofEpochMilli(1_700_000_000_000L);
        Instant selfupdateStamp = Instant.ofEpochMilli(1_700_000_100_000L);

        assertTrue(settings.lastUpdateCheckRun(UpdateCheckMode.SYNC).isEmpty(),
                "never run is an empty value, not a fake timestamp");
        settings.setLastUpdateCheckRun(UpdateCheckMode.SYNC, syncStamp);

        SettingsService reread = service();
        assertEquals(Optional.of(syncStamp), reread.lastUpdateCheckRun(UpdateCheckMode.SYNC));
        assertTrue(reread.lastUpdateCheckRun(UpdateCheckMode.SELFUPDATE).isEmpty(),
                "each action keeps its own stamp");

        reread.setLastUpdateCheckRun(UpdateCheckMode.SELFUPDATE, selfupdateStamp);
        assertEquals(Optional.of(syncStamp), service().lastUpdateCheckRun(UpdateCheckMode.SYNC));
        assertEquals(Optional.of(selfupdateStamp),
                service().lastUpdateCheckRun(UpdateCheckMode.SELFUPDATE));
    }

    @Test
    void corruptValuesFallBackToDefaults() throws Exception {
        store().save(Map.of(
                "theme", "SEPIA",
                "language", "klingon",
                "trayEnabled", "maybe",
                "closeToTray", "maybe",
                "myAppsOnly", "maybe",
                "currentVersionsOnly", "maybe",
                "updateCheckMode", "REBOOT",
                "autoCloseProgress", "maybe",
                "guard.lastRunAt", "not-a-number",
                "sync.lastRunAt", "not-a-number"));

        SettingsService settings = service();

        assertEquals(Theme.LIGHT, settings.theme());
        assertEquals(Locale.ENGLISH, settings.language().orElseThrow());
        assertTrue(settings.trayEnabled());
        assertFalse(settings.closeToTray());
        assertTrue(settings.myAppsOnly());
        assertTrue(settings.currentVersionsOnly());
        assertEquals(UpdateCheckMode.SYNC, settings.updateCheckMode());
        assertFalse(settings.autoCloseProgress());
        assertTrue(settings.lastGuardRun().isEmpty());
        assertTrue(settings.lastUpdateCheckRun(UpdateCheckMode.SYNC).isEmpty());
    }

    @Test
    void malformedGuardFieldsDegradeToSafeValues() throws Exception {
        store().save(Map.of(
                "guard.lastRunAt", Long.toString(Instant.EPOCH.toEpochMilli()),
                "guard.lastRunHealthy", "maybe",
                "guard.lastBrokenLinks", "many",
                "guard.lastAffectedPorts", "zlib, ,  git ,,"));

        GuardRun run = service().lastGuardRun().orElseThrow();

        assertEquals(Instant.EPOCH, run.timestamp());
        assertFalse(run.healthy());
        assertEquals(0, run.brokenLinks());
        assertEquals(List.of("zlib", "git"), run.affectedPorts());
    }

    @Test
    void guardRunIsBoundedAndClamped() {
        List<String> ports = java.util.stream.IntStream.range(0, 40)
                .mapToObj(index -> "port-" + index)
                .toList();
        SettingsService settings = service();

        settings.setLastGuardRun(new GuardRun(Instant.EPOCH, true, -5, ports));

        GuardRun run = settings.lastGuardRun().orElseThrow();
        assertEquals(0, run.brokenLinks());
        assertEquals(GuardRun.MAX_PORTS, run.affectedPorts().size());
        assertEquals("port-0", run.affectedPorts().get(0));

        settings.clearLastGuardRun();
        assertTrue(service().lastGuardRun().isEmpty());
    }

    @Test
    void missingBackendKeepsDefaultsAndIgnoresWrites() {
        SettingsService settings = new SettingsService(null, Runnable::run);

        settings.setTheme(Theme.DARK);
        settings.setTrayEnabled(false);
        settings.setLastGuardRun(new GuardRun(Instant.EPOCH, true, 0, List.of()));

        assertEquals(Theme.LIGHT, settings.theme());
        assertFalse(settings.hasStoredTheme());
        assertTrue(settings.trayEnabled());
        assertTrue(settings.lastGuardRun().isEmpty());
    }
}
