package com.drfits.ports.portsgui.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonSettingsStoreTest {

    @TempDir
    Path tempDir;

    private Path file() {
        return tempDir.resolve("settings.json");
    }

    private JsonSettingsStore store() {
        return new JsonSettingsStore(file());
    }

    @Test
    void missingFileLoadsEmpty() {
        assertTrue(store().load().isEmpty());
    }

    @Test
    void saveThenLoadRoundTrips() throws Exception {
        store().save(Map.of("theme", "DARK", "language", "de"));

        assertEquals(Map.of("theme", "DARK", "language", "de"), store().load());
    }

    @Test
    void corruptFileLoadsEmpty() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{oops");

        assertTrue(store().load().isEmpty());
    }

    @Test
    void futureSchemaLoadsEmpty() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"schemaVersion\":2,\"values\":{\"theme\":\"DARK\"}}");

        assertTrue(store().load().isEmpty());
    }

    @Test
    void nonStringValuesAreIgnored() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"schemaVersion\":1,\"values\":{\"theme\":\"DARK\","
                + "\"count\":7}}");

        assertEquals(Map.of("theme", "DARK"), store().load());
    }

    @Test
    void oversizedValueMapIsBounded() throws Exception {
        StringBuilder json = new StringBuilder("{\"schemaVersion\":1,\"values\":{");
        for (int index = 0; index < JsonSettingsStore.MAX_ENTRIES + 20; index++) {
            if (index > 0) {
                json.append(',');
            }
            json.append("\"key").append(index).append("\":\"v\"");
        }
        json.append("}}");
        Files.createDirectories(file().getParent());
        Files.writeString(file(), json.toString());

        assertEquals(JsonSettingsStore.MAX_ENTRIES, store().load().size());
    }
}
