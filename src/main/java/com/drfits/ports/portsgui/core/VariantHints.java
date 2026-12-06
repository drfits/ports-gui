package com.drfits.ports.portsgui.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Friendly explanations for common MacPorts variants. Localized hints are layered over the
 * English base: localized port, localized {@code *}, base port, base {@code *}, then empty.
 * Loading is UTF-8 and bounded to the eight supported locales; a broken file is just empty.
 */
public final class VariantHints {

    private static final Logger LOG = Logger.getLogger(VariantHints.class.getName());
    private static final String BASE_RESOURCE = "/variant-hints.properties";
    private static final VariantHints EMPTY = new VariantHints(Map.of(), Map.of());

    private final Map<String, String> localized;
    private final Map<String, String> base;

    private VariantHints(Map<String, String> localized, Map<String, String> base) {
        this.localized = Map.copyOf(localized);
        this.base = Map.copyOf(base);
    }

    /** Loads the English base plus the file for the given locale; never throws. */
    public static VariantHints load(Locale locale) {
        if (locale == null || LocaleCatalog.detect(locale).equals(Locale.ENGLISH)) {
            return of(null, read(BASE_RESOURCE));
        }
        String resource = "/variant-hints" + LocaleCatalog.suffix(locale) + ".properties";
        return of(read(resource), read(BASE_RESOURCE));
    }

    /** All eight hint sets, in selector order; 8 small immutable maps, no static cache. */
    public static Map<Locale, VariantHints> loadAll() {
        Map<Locale, VariantHints> all = new LinkedHashMap<>();
        for (Locale locale : LocaleCatalog.SUPPORTED) {
            all.put(locale, load(locale));
        }
        return Map.copyOf(all);
    }

    public static VariantHints empty() {
        return EMPTY;
    }

    static VariantHints of(Properties localized) {
        return of(localized, null);
    }

    static VariantHints of(Properties localized, Properties base) {
        return new VariantHints(values(localized), values(base));
    }

    /** Localized port first, then localized {@code *}, base port, base {@code *}; empty otherwise. */
    public Optional<String> hint(String port, String variant) {
        if (variant == null || variant.isBlank()) {
            return Optional.empty();
        }
        String suffix = "." + variant.strip();
        String specific = port == null || port.isBlank() ? null : port.strip() + suffix;
        String value = specific == null ? null : localized.get(specific);
        if (value == null) {
            value = localized.get("*" + suffix);
        }
        if (value == null && specific != null) {
            value = base.get(specific);
        }
        if (value == null) {
            value = base.get("*" + suffix);
        }
        return Optional.ofNullable(value);
    }

    public boolean isEmpty() {
        return localized.isEmpty() && base.isEmpty();
    }

    private static Map<String, String> values(Properties properties) {
        Map<String, String> values = new LinkedHashMap<>();
        if (properties == null) {
            return values;
        }
        for (String key : properties.stringPropertyNames()) {
            String value = properties.getProperty(key);
            if (key != null && !key.isBlank() && value != null && !value.isBlank()) {
                values.put(key.strip(), value.strip());
            }
        }
        return values;
    }

    private static Properties read(String resource) {
        Properties properties = new Properties();
        try (InputStream stream = VariantHints.class.getResourceAsStream(resource)) {
            if (stream == null) {
                return properties;
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        } catch (IOException | RuntimeException broken) {
            LOG.log(Level.FINE, "Could not read variant hints " + resource, broken);
            return new Properties();
        }
        return properties;
    }
}
