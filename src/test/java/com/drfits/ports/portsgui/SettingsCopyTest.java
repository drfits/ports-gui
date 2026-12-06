package com.drfits.ports.portsgui;

import com.drfits.ports.portsgui.core.Messages;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC-6, AC-8/AC-10 copy and AC-20: the #127 locale contract in the TSV and all eight bundles. */
class SettingsCopyTest {

    private static final List<String> ADDED = List.of(
            "settings.section.menuBar", "settings.section.updates",
            "settings.section.operation", "settings.section.interface",
            "settings.section.macports", "settings.section.myApps",
            "settings.menuBar.description", "settings.updates.lead",
            "settings.macports.foot", "settings.myApps.count.one",
            "settings.myApps.count.other", "settings.myApps.emptyLead",
            "settings.macports.path.sub", "settings.myApps.sub",
            "settings.myApps.emptySub", "settings.myApps.export", "settings.myApps.import");

    private static final List<String> CHANGED = List.of(
            "settings.tray.show", "settings.update.sync.description",
            "settings.update.selfupdate.description", "settings.progress.autoClose",
            "settings.progress.autoClose.description", "settings.macports.description",
            "settings.macports.sources.more", "settings.myApps.note");

    private static final List<String> DROPPED = List.of(
            "settings.title", "settings.subtitle", "settings.shortcut",
            "settings.filters.title", "settings.filters.description",
            "settings.filters.myApps", "settings.filters.myApps.description",
            "settings.filters.current", "settings.filters.current.description",
            "settings.tray.title", "settings.tray.description",
            "settings.tray.show.description", "settings.update.title",
            "settings.update.description", "settings.progress.title",
            "settings.progress.description", "settings.macports.title",
            "settings.macports.detected", "settings.macports.detectedValue",
            "settings.macports.note", "settings.myApps.title",
            "settings.myApps.description", "settings.myApps.empty",
            "settings.myApps.marked", "settings.appearance.description",
            "settings.language.description");

    /** "Interface" is the native French and Portuguese word, so those columns match English. */
    private static final Set<String> SAME_AS_ENGLISH = Set.of(
            "settings.section.macports", "settings.macports.pathPrompt",
            "settings.macports.valid", "settings.section.interface");

    @Test
    void filtersKeysAreGoneFromEveryBundle() throws IOException {
        Map<String, List<String>> rows = sourceRows();
        for (String key : DROPPED) {
            assertFalse(rows.containsKey(key), key + " must be dropped from the TSV");
        }
        for (Path bundle : bundles()) {
            String text = Files.readString(bundle, StandardCharsets.UTF_8);
            for (String key : DROPPED) {
                assertFalse(text.contains(key + "="), bundle.getFileName() + " still has " + key);
            }
        }
    }

    @Test
    void menuBarAndOperationCopyIsExact() {
        Messages english = new Messages(java.util.Locale.ENGLISH);
        assertEquals("Show icon in menu bar", english.t("settings.tray.show"));
        assertEquals("Live status and quick actions. Never runs sudo without a click.",
                english.t("settings.menuBar.description"));
        assertEquals("Close the progress window on success",
                english.t("settings.progress.autoClose"));
        assertEquals("After a command exits 0.",
                english.t("settings.progress.autoClose.description"));
        assertEquals("Used by Check for Updates and the footer badge.",
                english.t("settings.updates.lead"));
        assertEquals("Refresh the PortIndex only. Fast, preferred for routine checks.",
                english.t("settings.update.sync.description"));
        assertEquals("Update MacPorts base and the PortIndex. Slower and network-bound.",
                english.t("settings.update.selfupdate.description"));
        assertEquals("Read-only: nothing here installs or syncs.",
                english.t("settings.macports.description"));
        assertEquals("Port executable", english.t("settings.macports.path"));
        assertEquals("Read-only: nothing here installs or syncs. An unusable path falls back "
                        + "to the detected port; the next launch shows that path again.",
                english.t("settings.macports.foot"));
        assertEquals("(+2 more)", english.t("settings.macports.sources.more", 2));
        assertEquals("13 ports marked", english.t("settings.myApps.count.other", 13));
        assertEquals("1 port marked", english.t("settings.myApps.count.one", 1));
        assertEquals("No ports marked yet", english.t("settings.myApps.emptyLead"));
        assertEquals("A text list you can move to another Mac.", english.t("settings.myApps.sub"));
        assertEquals("Export still writes a valid, empty list.",
                english.t("settings.myApps.emptySub"));
        assertEquals("Export…", english.t("settings.myApps.export"));
        assertEquals("Import…", english.t("settings.myApps.import"));
    }

    @Test
    void everyLocaleHasEverySettingsKey() throws IOException {
        Map<String, List<String>> rows = sourceRows();
        for (Map.Entry<String, List<String>> entry : rows.entrySet()) {
            if (!entry.getKey().startsWith("settings.")) {
                continue;
            }
            assertEquals(8, entry.getValue().size(), entry.getKey() + " needs eight columns");
            for (int column = 0; column < entry.getValue().size(); column++) {
                assertFalse(entry.getValue().get(column).isBlank(),
                        entry.getKey() + " is blank in column " + column);
            }
        }
        List<String> contract = new ArrayList<>(ADDED);
        contract.addAll(CHANGED);
        for (String key : contract) {
            assertTrue(rows.containsKey(key), key + " must exist in locales/messages.tsv");
            if (!SAME_AS_ENGLISH.contains(key)) {
                for (int column = 1; column < 8; column++) {
                    assertNotEquals(rows.get(key).get(0), rows.get(key).get(column),
                            key + " falls back to English in column " + column);
                }
            }
        }
        for (String key : ADDED) {
            for (Path bundle : bundles()) {
                assertTrue(Files.readString(bundle, StandardCharsets.UTF_8).contains(key + "="),
                        bundle.getFileName() + " lacks " + key);
            }
        }
    }

    private static Map<String, List<String>> sourceRows() throws IOException {
        List<String> lines = Files.readAllLines(Path.of("locales", "messages.tsv"),
                StandardCharsets.UTF_8);
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            rows.put(cells[0], List.of(cells).subList(1, cells.length));
        }
        return rows;
    }

    private static List<Path> bundles() {
        List<Path> paths = new ArrayList<>();
        for (String suffix : List.of("", "_de", "_es", "_fr", "_pt_BR", "_ru", "_zh_CN", "_ja")) {
            paths.add(Path.of("src", "main", "resources", "messages" + suffix + ".properties"));
        }
        return paths;
    }
}
