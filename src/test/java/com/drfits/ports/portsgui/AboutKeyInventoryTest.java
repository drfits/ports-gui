package com.drfits.ports.portsgui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** AC7: the shipped About keys match the story inventory in all eight locales. */
class AboutKeyInventoryTest {

    private static final List<String> ADDED = List.of("about.copyright", "about.repository");
    private static final List<String> DROPPED = List.of(
            "about.shortcutsTitle", "about.shortcuts", "about.row.locales");
    /** Every other About key is reused unchanged, so nothing new may appear silently. */
    private static final List<String> KEPT = List.of(
            "about.title", "about.close", "about.version", "about.row.macPorts",
            "about.row.system", "about.row.theme", "about.macPortsValue",
            "about.systemValue", "about.notInstalled", "about.error", "about.checking",
            "about.unknown", "about.note");

    @Test
    void aboutKeyInventoryMatchesTheStory() throws IOException {
        List<String[]> about = Files.readAllLines(Path.of("locales", "messages.tsv"),
                        StandardCharsets.UTF_8).stream()
                .filter(line -> line.startsWith("about."))
                .map(line -> line.split("\t", -1)).toList();
        List<String> shipped = about.stream().map(cells -> cells[0]).sorted().toList();

        assertEquals(Stream.concat(ADDED.stream(), KEPT.stream()).sorted().toList(), shipped,
                "no About key outside the story inventory");
        for (String[] cells : about) {
            assertEquals(9, cells.length, "eight locale columns for " + cells[0]);
            for (int index = 1; index < cells.length; index++) {
                assertFalse(cells[index].isBlank(), cells[0]);
            }
        }
    }

    @Test
    void removedKeysAreNotReferencedInMainSources() throws IOException {
        StringBuilder content = new StringBuilder();
        try (Stream<Path> files = Files.walk(Path.of("src", "main"))) {
            for (Path file : files.toList()) {
                if (file.getFileName().toString().matches(".*\\.(java|fxml|properties|css)")) {
                    content.append(Files.readString(file, StandardCharsets.UTF_8));
                }
            }
        }
        for (String key : DROPPED) {
            assertFalse(content.toString().contains(key), key + " is still referenced");
        }
    }
}
