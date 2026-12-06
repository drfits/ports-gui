package com.drfits.ports.portsgui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AC22: the shipped Search keys match the story inventory in all eight locales. */
class SearchKeyInventoryTest {

    private static final List<String> ADDED = List.of(
            "search.bundledNote", "search.popularTitle", "search.popularNote",
            "search.includeLibrary", "search.errorBody", "search.tryAgain",
            "search.resultsHidden");
    /** Structural additions required by AC8/AC16; flagged for reviewer sign-off. */
    private static final List<String> STRUCTURAL = List.of(
            "search.searchingFor", "installPreview.back");
    private static final List<String> KEPT = List.of(
            "search.resultsFor", "search.hiddenLibrary", "search.hideLibrary",
            "search.allCategories");
    private static final List<String> DROPPED = List.of(
            "search.subtitle", "search.offlineNote", "search.bundledCatalog",
            "search.zeroCliCalls", "search.rankingNote", "search.detailsColumn",
            "search.resultsAndHidden", "search.curatedMeta",
            "search.curatedTitle", "search.catalogHeadNote", "search.failed",
            "installPreview.variantsNote", "installPreview.eyebrow",
            "installPreview.eyebrowInstalled");

    @Test
    void searchKeyInventoryMatchesTheStory() throws IOException {
        Map<String, List<String>> rows = sourceRows();
        for (String key : ADDED) {
            assertTrue(rows.containsKey(key), key + " must be added");
        }
        for (String key : STRUCTURAL) {
            assertTrue(rows.containsKey(key), key + " is a structural addition");
        }
        for (String key : KEPT) {
            assertTrue(rows.containsKey(key), key + " must be kept");
        }
        for (String key : DROPPED) {
            assertFalse(rows.containsKey(key), key + " must be dropped");
        }
        for (List<String> values : rows.values()) {
            assertEquals(8, values.size(), "eight locale columns");
            for (String value : values) {
                assertFalse(value.isBlank(), "every locale column carries a value");
            }
        }
    }

    @Test
    void removedKeysAreNotReferencedInMainSources() throws IOException {
        StringBuilder sources = new StringBuilder();
        try (Stream<Path> files = Files.walk(Path.of("src", "main"))) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (name.endsWith(".java") || name.endsWith(".fxml")
                        || name.endsWith(".properties") || name.endsWith(".css")) {
                    sources.append(Files.readString(file, StandardCharsets.UTF_8)).append('\n');
                }
            }
        }
        String content = sources.toString();
        for (String key : DROPPED) {
            assertFalse(content.contains(key), key + " is still referenced under src/main");
        }
    }

    private static Map<String, List<String>> sourceRows() throws IOException {
        List<String> lines = Files.readAllLines(Path.of("locales", "messages.tsv"),
                StandardCharsets.UTF_8);
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isEmpty() || line.equals("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            rows.put(cells[0], List.of(cells).subList(1, cells.length));
        }
        return rows;
    }
}
