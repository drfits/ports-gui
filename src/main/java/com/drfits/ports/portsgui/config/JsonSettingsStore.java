package com.drfits.ports.portsgui.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * One app-owned JSON file under {@code ~/Library/Application Support/com.drfits.ports.portsgui}.
 * A missing, corrupt or future document falls back to defaults instead of failing startup; writes
 * are atomic and bounded. The file is the only settings surface, so deleting it resets the app.
 */
public final class JsonSettingsStore implements SettingsStore {

    public static final int SCHEMA_VERSION = 1;
    /** Guard against a crafted file growing the in-memory map without bound. */
    static final int MAX_ENTRIES = 128;

    private static final Logger log = Logger.getLogger(JsonSettingsStore.class.getName());

    private final Path file;
    private final AtomicJsonFile atomicFile = new AtomicJsonFile();

    public JsonSettingsStore(Path file) {
        this.file = file;
    }

    public Path file() {
        return file;
    }

    @Override
    public Map<String, String> load() {
        try {
            String text = AtomicJsonFile.read(file);
            if (text == null) {
                return Map.of();
            }
            return parse(text);
        } catch (IOException | RuntimeException unreadable) {
            log.log(Level.FINE, "Ignoring unreadable settings file", unreadable);
            return Map.of();
        }
    }

    @Override
    public void save(Map<String, String> values) throws IOException {
        ObjectNode root = JsonMapperFactory.objectNode();
        root.put("schemaVersion", SCHEMA_VERSION);
        ObjectNode stored = root.putObject("values");
        values.forEach(stored::put);
        atomicFile.write(file, JsonMapperFactory.write(root));
    }

    private static Map<String, String> parse(String text) throws IOException {
        JsonNode root = JsonMapperFactory.readTree(text);
        if (!root.isObject()) {
            return Map.of();
        }
        JsonNode version = root.get("schemaVersion");
        if (version == null || !version.isIntegralNumber()
                || version.intValue() != SCHEMA_VERSION) {
            return Map.of();
        }
        JsonNode values = root.get("values");
        if (values == null || !values.isObject()) {
            return Map.of();
        }
        Map<String, String> loaded = new LinkedHashMap<>();
        values.fields().forEachRemaining(entry -> {
            if (loaded.size() < MAX_ENTRIES && entry.getValue().isTextual()) {
                loaded.put(entry.getKey(), entry.getValue().asText());
            }
        });
        return Map.copyOf(loaded);
    }
}
