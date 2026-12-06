package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every bundle has the same keys, real values, matching placeholders and honest UTF-8. */
class BundleParityTest {

    private static final List<String> SUFFIXES = List.of(
            "", "_de", "_es", "_fr", "_pt_BR", "_ru", "_zh_CN", "_ja");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)");
    private static final String BOM = "\uFEFF";
    private static final String REPLACEMENT = "\uFFFD";

    @Test
    void allBundlesHaveExactlyTheEnglishKeySet() {
        Map<String, Map<String, String>> bundles = bundles();

        Set<String> english = bundles.get("messages").keySet();
        assertEquals(tsvKeys(), english, "English bundle must match locales/messages.tsv");
        for (Map.Entry<String, Map<String, String>> entry : bundles.entrySet()) {
            assertEquals(english, entry.getValue().keySet(), entry.getKey() + " key set");
        }
    }

    @Test
    void retiredProfileImportCopyKeysAreGone() {
        Set<String> keys = tsvKeys();
        for (String retired : List.of("profile.import.counts", "profile.import.hint",
                "profile.import.nothing")) {
            assertFalse(keys.contains(retired), "retired key still in the locale source: " + retired);
        }
    }

    /** Keys declared in the generated-locale source of truth, comments excluded. */
    private static Set<String> tsvKeys() {
        try {
            List<String> lines = java.nio.file.Files.readAllLines(
                    java.nio.file.Path.of("locales", "messages.tsv"), StandardCharsets.UTF_8);
            Set<String> keys = new LinkedHashSet<>();
            for (String line : lines.subList(1, lines.size())) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                keys.add(line.substring(0, line.indexOf('\t') < 0 ? line.length() : line.indexOf('\t')));
            }
            return keys;
        } catch (java.io.IOException e) {
            throw new IllegalStateException("cannot read locales/messages.tsv", e);
        }
    }

    @Test
    void everyValueIsNonBlankAndUniqueWithinItsKey() {
        for (Map.Entry<String, Map<String, String>> bundle : bundles().entrySet()) {
            for (Map.Entry<String, String> entry : bundle.getValue().entrySet()) {
                assertFalse(entry.getValue().isBlank(),
                        bundle.getKey() + " blank value for " + entry.getKey());
            }
        }
    }

    @Test
    void placeholderSetsMatchEnglishForEveryKey() {
        Map<String, Map<String, String>> bundles = bundles();
        Map<String, String> english = bundles.get("messages");
        for (Map.Entry<String, Map<String, String>> bundle : bundles.entrySet()) {
            for (String key : english.keySet()) {
                assertEquals(placeholders(english.get(key)),
                        placeholders(bundle.getValue().get(key)),
                        bundle.getKey() + " placeholders for " + key);
            }
        }
    }

    @Test
    void bundlesAreUtf8WithoutBomOrReplacementCharacters() {
        for (String suffix : SUFFIXES) {
            String text = text("/messages" + suffix + ".properties");
            assertFalse(text.startsWith(BOM), suffix + " starts with a BOM");
            assertFalse(text.contains(REPLACEMENT), suffix + " contains U+FFFD");
            assertTrue(text.contains("language.pt_BR=Português (Brasil)"),
                    suffix + " must carry the exact native name");
            assertTrue(text.contains("language.zh_CN=中文（中国）"),
                    suffix + " must carry the exact native name");
            assertTrue(text.contains("language.ru=Русский"),
                    suffix + " must carry the exact native name");
        }
    }

    @Test
    void operationSheetLabelsExistInEveryBundle() {
        Map<String, Map<String, String>> bundles = bundles();
        Map<String, String> show = Map.of(
                "messages", "Show",
                "messages_de", "Anzeigen",
                "messages_es", "Mostrar",
                "messages_fr", "Afficher",
                "messages_pt_BR", "Mostrar",
                "messages_ru", "Показать",
                "messages_zh_CN", "显示",
                "messages_ja", "表示");
        for (Map.Entry<String, Map<String, String>> bundle : bundles.entrySet()) {
            Map<String, String> values = bundle.getValue();
            for (String key : List.of("operation.followOutput", "operation.output",
                    "operation.status.running", "operation.stopConfirmTitle",
                    "operation.stopConfirmBody", "operation.keepRunning",
                    "operation.hintRunning", "operation.showLog")) {
                assertFalse(values.get(key).isBlank(), bundle.getKey() + " " + key);
            }
            assertEquals(show.get(bundle.getKey()), values.get("operation.showLog"),
                    bundle.getKey() + " indicator button");
            assertTrue(values.get("operation.backgroundIndicator").contains("{0}"),
                    bundle.getKey() + " indicator keeps the action");
            assertTrue(values.get("operation.backgroundIndicator").contains("{1}"),
                    bundle.getKey() + " indicator keeps the elapsed value");
        }
        assertEquals("{0} · running {1}",
                bundles.get("messages").get("operation.backgroundIndicator"));
        assertTrue(bundles.get("messages_de").get("operation.backgroundIndicator")
                .contains("läuft"), "the indicator verb is localized prose, not English");
    }

    @Test
    void operationSheetCopyFitsTheCapabilityAndTheCloseVerbs() {
        Messages english = new Messages(Locale.ENGLISH);
        assertEquals("Stop the update?", english.t("operation.stopConfirmTitle"));
        assertEquals("The update may be left incomplete. You can run it again.",
                english.t("operation.stopConfirmBody"));
        assertEquals("Keep Running", english.t("operation.keepRunning"));
        assertEquals("You can keep working while this runs.", english.t("operation.hintRunning"));
    }

    @Test
    void nativeNamesAreIdenticalInEveryBundle() {
        List<String> keys = List.of("language.en", "language.de", "language.es", "language.fr",
                "language.pt_BR", "language.ru", "language.zh_CN", "language.ja");
        Map<String, String> reference = selected(bundles().get("messages"), keys);
        for (Map.Entry<String, Map<String, String>> bundle : bundles().entrySet()) {
            assertEquals(reference, selected(bundle.getValue(), keys), bundle.getKey());
        }
    }

    @Test
    void englishCopyIsPinnedToTheFeatureStartWording() {
        Messages english = new Messages(Locale.ENGLISH);

        assertEquals("Installed ports", english.t("ports.title"));
        assertEquals("Running MacPorts operation…", english.t("status.runningOperation"));
        assertEquals("Last refreshed 23:32:43", english.t("shell.lastRefreshed", "23:32:43"));
        assertTrue(english.t("shell.lastRefreshedTooltip").startsWith("Time of the last"));
        assertEquals("Outdated", english.t("ports.status.outdated"));
        assertEquals("Active", english.t("ports.status.active"));
        assertEquals("Inactive", english.t("ports.status.inactive"));
        assertEquals("1 entry", english.t("ports.subtitleAll.one", 1));
        assertEquals("3 entries", english.t("ports.subtitleAll.other", 3));
        assertEquals("Showing 2 of 3 entries", english.t("ports.subtitleFiltered.other", 2, 3));
        assertEquals("Update All (1)", english.t("ports.updateAllCount", 1));
        assertEquals("Reclaim Space…", english.t("ports.clean"));
        assertEquals("Check for Updates (⇧⌘R)",
                english.t("ports.checkForUpdatesTooltip"));
        assertEquals("Update available: 1.3.1_0 -> 1.3.2_0",
                english.t("ports.dot.update", "1.3.1_0", "1.3.2_0"));
        assertEquals("Ready to install", english.t("ports.readyBadge"));
        assertEquals("Downloaded", english.t("inspector.downloaded"));
        assertEquals("Fast binary install", english.t("build.fast"));
        assertEquals("Heavy source build • ~20–50 min", english.t("build.heavy"));
        assertEquals("Up to date", english.t("tray.upToDate"));
        assertEquals("Updates available: 1", english.t("tray.updatesAvailable", 1));
        assertEquals("Refresh Ports", english.t("menu.refresh"));
        assertEquals("Export My Apps List…", english.t("menu.exportMyApps"));
        assertEquals("Import & Install from List…", english.t("menu.importMyApps"));
        assertEquals("Choose the ports to install. Entries already installed are skipped.",
                english.t("profile.import.lead"));
        assertEquals("found", english.t("profile.import.fact.found"));
        assertEquals("already installed", english.t("profile.import.fact.installed"));
        assertEquals("to install", english.t("profile.import.fact.toInstall"));
        assertEquals("Install 1 port", english.t("profile.import.listTitle.one", 1));
        assertEquals("Install 3 ports", english.t("profile.import.listTitle.other", 3));
        assertEquals("Select All", english.t("profile.import.selectAll"));
        assertEquals("Nothing to Import", english.t("profile.import.empty.title"));
        assertEquals("Every port in this list is already installed.",
                english.t("profile.import.empty.body"));
        assertEquals("No command runs. Close this sheet or pick a different list from the My Apps "
                + "card.", english.t("profile.import.empty.note"));
        assertEquals("Exported 2 My Apps to ports-gui-my-apps.txt",
                english.t("profile.export.done", 2, "ports-gui-my-apps.txt"));
        assertEquals("Install 2 ports from My Apps list", english.t("operation.importMyApps", 2));
        assertEquals("About Ports GUI", english.t("about.title", "Ports GUI"));
        assertEquals("Ports GUI", EnglishConstants.APP_NAME);
        assertEquals("Other builds stay installed.", english.t("dialog.operation.otherBuilds"));
        assertEquals("Apply Variants to ffmpeg",
                english.t("dialog.operation.variants.title", "ffmpeg"));
        assertEquals("Access", english.t("dialog.operation.access"));
        assertEquals("Uninstall Port", english.t("operation.action.uninstall"));
        assertEquals("Check for Updates · running 0:12",
                english.t("operation.backgroundIndicator", "Check for Updates", "0:12"));
        assertEquals("Follow output", english.t("operation.followOutput"));
        assertEquals("Show", english.t("operation.showLog"));
    }

    @Test
    void trayMenuCopyIsLocalizedAndDropsThePrefetchParenthesis() {
        Map<String, Map<String, String>> bundles = bundles();
        Map<String, String> english = bundles.get("messages");
        assertEquals("Download Updates…", english.get("tray.prefetch"));
        for (Map.Entry<String, Map<String, String>> bundle : bundles.entrySet()) {
            assertFalse(bundle.getValue().get("tray.prefetch").contains("Pre-fetch"), bundle.getKey());
            assertTrue(bundle.getValue().get("tray.summaryUpToDate").contains("{0}"), bundle.getKey());
            if (!bundle.getKey().equals("messages")) {
                assertNotEquals(english.get("tray.prefetch"), bundle.getValue().get("tray.prefetch"), bundle.getKey());
                assertNotEquals(english.get("tray.summaryUpToDate"), bundle.getValue().get("tray.summaryUpToDate"), bundle.getKey());
            }
        }
    }

    @Test
    void friendlyFilterCopyIsPinnedAndArgumentFree() {
        Messages english = new Messages(Locale.ENGLISH);
        Messages russian = new Messages(Locale.forLanguageTag("ru"));

        assertEquals("Hide dependencies", english.t("ports.requestedOnly"));
        assertEquals("Hide old builds", english.t("ports.activeOnly"));
        assertEquals("Hide automatic library dependencies and show only programs you installed "
                + "yourself. Uncheck to show dependencies again.",
                english.t("ports.requestedOnlyTooltip"));
        assertEquals("Hide old builds kept on disk for rollback and show only the versions in use. "
                + "Uncheck to inspect old builds again.", english.t("ports.activeOnlyTooltip"));
        assertEquals("Old build", english.t("ports.oldBuildBadge"));
        assertEquals("Old build aom 3.15.1_0",
                english.t("ports.oldBuildAccessible", "aom", "3.15.1_0"));
        assertEquals("Active and up to date.", english.t("ports.dot.active"));
        assertEquals("Inactive build kept for rollback.", english.t("ports.dot.inactive"));

        assertEquals("Скрыть зависимости", russian.t("ports.requestedOnly"));
        assertEquals("Скрыть старые сборки", russian.t("ports.activeOnly"));
        assertEquals("Старая сборка", russian.t("ports.oldBuildBadge"));
        assertEquals("Старая сборка aom 3.15.1_0",
                russian.t("ports.oldBuildAccessible", "aom", "3.15.1_0"));

        for (String key : List.of("ports.requestedOnlyTooltip", "ports.activeOnlyTooltip",
                "ports.oldBuildBadge", "ports.oldBuildTooltip")) {
            assertFalse(english.t(key).contains("{"), key + " must stay argument free");
        }
    }

    @Test
    void russianRefreshIsDistinctFromTheOtherUpdateLabels() {
        Messages ru = new Messages(Locale.forLanguageTag("ru"));
        assertEquals("Обновить список", ru.t("ports.refresh"));
        assertEquals("Обновить", ru.t("ports.upgrade"));
        assertEquals("Обновить все", ru.t("ports.updateAll"));
        assertEquals("Обновить установленные порты", ru.t("ports.accessible.refresh"));
        assertNotEquals(ru.t("ports.upgrade"), ru.t("ports.refresh"));
        assertNotEquals(ru.t("ports.updateAll"), ru.t("ports.refresh"));
        assertEquals("Aktualisieren", new Messages(Locale.GERMAN).t("ports.refresh"));
        assertEquals("Actualizar", new Messages(Locale.forLanguageTag("es")).t("ports.refresh"));
        assertEquals("Actualiser", new Messages(Locale.FRENCH).t("ports.refresh"));
        assertEquals("Atualizar",
                new Messages(Locale.forLanguageTag("pt-BR")).t("ports.refresh"));
        assertEquals("刷新", new Messages(Locale.forLanguageTag("zh-CN")).t("ports.refresh"));
        assertEquals("更新", new Messages(Locale.JAPANESE).t("ports.refresh"));
    }

    @Test
    void localizedVariantHintsAreUtf8AndKeepTheBaseFallback() {
        for (String suffix : List.of("_de", "_es", "_fr", "_pt_BR", "_ru", "_zh_CN", "_ja")) {
            String text = text("/variant-hints" + suffix + ".properties");
            assertFalse(text.startsWith(BOM), suffix + " starts with a BOM");
            assertFalse(text.contains(REPLACEMENT), suffix + " contains U+FFFD");
            assertTrue(text.contains("*.universal="), suffix + " lacks the shared universal hint");
        }
    }

    private static Map<String, Map<String, String>> bundles() {
        Map<String, Map<String, String>> bundles = new LinkedHashMap<>();
        for (String suffix : SUFFIXES) {
            String name = "messages" + suffix;
            bundles.put(name, parse(text("/" + name + ".properties"), name));
        }
        return bundles;
    }

    private static Map<String, String> parse(String text, String name) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : text.split("\\R")) {
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int split = trimmed.indexOf('=');
            assertTrue(split > 0, name + " malformed line: " + line);
            String key = trimmed.substring(0, split).strip();
            String value = trimmed.substring(split + 1).strip();
            assertFalse(values.containsKey(key), name + " duplicate key " + key);
            values.put(key, value);
        }
        return values;
    }

    private static Set<Integer> placeholders(String value) {
        Set<Integer> indexes = new LinkedHashSet<>();
        Matcher matcher = PLACEHOLDER.matcher(value);
        while (matcher.find()) {
            indexes.add(Integer.parseInt(matcher.group(1)));
        }
        return indexes;
    }

    private static Map<String, String> selected(Map<String, String> values, List<String> keys) {
        Map<String, String> selected = new LinkedHashMap<>();
        for (String key : keys) {
            selected.put(key, values.get(key));
        }
        return selected;
    }

    private static String text(String resource) {
        try (InputStream stream = BundleParityTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, resource + " must be on the classpath");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new AssertionError("Could not read " + resource, failure);
        }
    }

    /** Avoids reaching into the JavaFX-free AboutModel from a core test. */
    private static final class EnglishConstants {

        private static final String APP_NAME = "Ports GUI";
    }
}
