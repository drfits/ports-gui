package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * `locales/<bundle>.tsv` is the single source of truth for UI strings and
 * `scripts/locales.py generate` writes the Java bundles from it. This test fails as soon as a
 * bundle drifts from the TSV, so a string change stays a one-file edit.
 */
class LocaleSourceTest {

    private static final List<String> BUNDLES = List.of("messages", "variant-hints");
    private static final List<String> SUFFIXES = List.of(
            "", "_de", "_es", "_fr", "_pt_BR", "_ru", "_zh_CN", "_ja");
    private static final String SOURCE_DIR = "locales";

    @Test
    void sourceListsEveryLocaleInTheSameOrderAsTheBundles() throws IOException {
        List<String> expected = List.of("key", "en", "de", "es", "fr", "pt_BR", "ru", "zh_CN", "ja");
        for (String bundle : BUNDLES) {
            assertEquals(expected, tsvHeader(bundle), bundle + ": header");
        }
    }

    @Test
    void everySourceValueMatchesEveryBundle() throws IOException {
        for (String bundle : BUNDLES) {
            Map<String, List<String>> source = sourceRows(bundle);
            for (int column = 0; column < SUFFIXES.size(); column++) {
                Map<String, String> generated = bundleRows(bundle, SUFFIXES.get(column));
                assertEquals(source.keySet(), generated.keySet(),
                        bundle + SUFFIXES.get(column) + ": key set");
                for (Map.Entry<String, List<String>> entry : source.entrySet()) {
                    assertEquals(entry.getValue().get(column), generated.get(entry.getKey()),
                            bundle + SUFFIXES.get(column) + ": " + entry.getKey()
                                    + " – edit locales/" + bundle + ".tsv and run "
                                    + "python3 scripts/locales.py generate");
                }
            }
        }
    }

    @Test
    void sourceCoversTheEnglishBundleExactly() throws IOException {
        for (String bundle : BUNDLES) {
            assertEquals(bundleRows(bundle, "").keySet(), sourceRows(bundle).keySet(),
                    bundle + ": metadata keys missing from the source");
        }
    }

    private static List<String> tsvHeader(String bundle) throws IOException {
        return List.of(Files.readAllLines(source(bundle), StandardCharsets.UTF_8).get(0)
                .split("\t", -1));
    }

    private static Map<String, List<String>> sourceRows(String bundle) throws IOException {
        Path path = source(bundle);
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isEmpty() || line.equals("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            assertEquals(SUFFIXES.size() + 1, cells.length, bundle + ": column count for " + cells[0]);
            rows.put(cells[0], new ArrayList<>(List.of(cells).subList(1, cells.length)));
        }
        return rows;
    }

    private static Map<String, String> bundleRows(String bundle, String suffix) throws IOException {
        Path path = Path.of("src", "main", "resources", bundle + suffix + ".properties");
        assertTrue(Files.exists(path), "missing " + path);
        Map<String, String> rows = new LinkedHashMap<>();
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#") || line.startsWith("!")) {
                continue;
            }
            int split = line.indexOf('=');
            assertTrue(split > 0, path + ": not key=value: " + line);
            rows.put(line.substring(0, split), line.substring(split + 1));
        }
        return rows;
    }

    private static Path source(String bundle) {
        Path path = Path.of(SOURCE_DIR, bundle + ".tsv");
        assertTrue(Files.exists(path), "missing " + path + " (run tests from the repo root)");
        return path;
    }
}
