package com.drfits.ports.portsgui.config;

import java.io.IOException;
import java.util.Map;

/** Durable settings storage; {@link JsonSettingsStore} is the shipped implementation. */
public interface SettingsStore {

    /** Returns the stored key/value pairs, or an empty map when nothing is readable. */
    Map<String, String> load();

    /** Replaces the stored document with {@code values}. */
    void save(Map<String, String> values) throws IOException;
}
