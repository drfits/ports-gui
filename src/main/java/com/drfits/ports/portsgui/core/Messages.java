package com.drfits.ports.portsgui.core;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.text.NumberFormat;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Preloaded message bundles for the eight supported locales. One instance is owned by the
 * composition root; lookups never touch the classpath and never throw. A missing localized key
 * falls back to English, and a key missing everywhere renders as empty text with one warning.
 */
public final class Messages {

    private static final Logger LOG = Logger.getLogger(Messages.class.getName());
    public static final String DEFAULT_BASE_NAME = "messages";
    static final int MAX_WARNINGS = 64;
    private static final String EMPTY = "";

    private final String baseName;
    private final Map<Locale, ResourceBundle> bundles;
    private final Set<String> warned = new HashSet<>();
    private volatile Locale locale;

    public Messages(Locale initial) {
        this(DEFAULT_BASE_NAME, initial);
    }

    /** Test seam: a wrong base name proves the missing-bundle path; production stays {@code messages}. */
    public Messages(String baseName, Locale initial) {
        this.baseName = baseName == null || baseName.isBlank() ? DEFAULT_BASE_NAME : baseName;
        this.locale = LocaleCatalog.detect(initial);
        this.bundles = loadAll();
    }

    /** Immutable English instance for pure helpers that still have an English-only test seam. */
    public static Messages english() {
        return EnglishHolder.INSTANCE;
    }

    public Locale locale() {
        return locale;
    }

    /** Normalizes through {@link LocaleCatalog}; an unsupported tag becomes English. */
    public void setLocale(Locale next) {
        this.locale = LocaleCatalog.detect(next);
    }

    public String t(String key) {
        String value = lookup(key);
        return value == null ? EMPTY : value;
    }

    public String t(String key, Object... args) {
        String pattern = lookup(key);
        return pattern == null ? EMPTY : format(pattern, args);
    }

    /**
     * Renders an already-resolved pattern with the same tolerance as {@link #t(String, Object...)}:
     * a broken pattern logs at fine level and yields empty text instead of throwing.
     */
    public String format(String pattern, Object... args) {
        if (pattern == null) {
            return EMPTY;
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        try {
            return new MessageFormat(pattern, locale).format(plainNumbers(args));
        } catch (RuntimeException brokenPattern) {
            LOG.log(Level.FINE, "Could not format pattern", brokenPattern);
            return EMPTY;
        }
    }

    /**
     * Counts render as plain digits: {@code MessageFormat} would otherwise apply the locale
     * grouping separator and turn {@code 1000} into {@code 1,000}. Fractional values keep the
     * locale decimal separator but never regroup.
     */
    private Object[] plainNumbers(Object[] args) {
        Object[] values = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            values[i] = arg instanceof Number number ? plainNumber(number) : arg;
        }
        return values;
    }

    private String plainNumber(Number number) {
        double value = number.doubleValue();
        if (Double.isFinite(value) && value == Math.rint(value)) {
            return Long.toString(number.longValue());
        }
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setGroupingUsed(false);
        return format.format(number);
    }

    /** Renders a composed status line; an absent reference renders empty, never a raw key. */
    public String format(MessageRef ref) {
        return ref == null ? EMPTY : ref.format(this);
    }

    private String lookup(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String localized = value(bundles.get(locale), key);
        if (localized != null) {
            return localized;
        }
        String fallback = value(bundles.get(Locale.ENGLISH), key);
        if (fallback != null) {
            return fallback;
        }
        warnMissing(key);
        return null;
    }

    private static String value(ResourceBundle bundle, String key) {
        if (bundle == null) {
            return null;
        }
        try {
            if (!bundle.containsKey(key)) {
                return null;
            }
            String value = bundle.getString(key);
            return value == null || value.isBlank() ? null : value;
        } catch (RuntimeException broken) {
            return null;
        }
    }

    private synchronized void warnMissing(String key) {
        if (warned.size() >= MAX_WARNINGS || !warned.add(key)) {
            return;
        }
        LOG.warning("Missing message key: " + key);
    }

    private Map<Locale, ResourceBundle> loadAll() {
        Map<Locale, ResourceBundle> loaded = new LinkedHashMap<>();
        for (Locale supported : LocaleCatalog.SUPPORTED) {
            ResourceBundle bundle = load(supported);
            if (bundle != null) {
                loaded.put(supported, bundle);
            }
        }
        return Map.copyOf(loaded);
    }

    private ResourceBundle load(Locale target) {
        String resource = resolveResource(target);
        try (InputStream stream = Messages.class.getResourceAsStream(resource)) {
            if (stream == null) {
                LOG.warning("Missing message bundle: " + resource);
                return null;
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return new PropertyResourceBundle(reader);
            }
        } catch (Exception | LinkageError broken) {
            LOG.log(Level.WARNING, "Could not load message bundle " + resource, broken);
            return null;
        }
    }

    private String resolveResource(Locale target) {
        return "/" + baseName + LocaleCatalog.suffix(target) + ".properties";
    }

    private static final class EnglishHolder {

        private static final Messages INSTANCE = new Messages(Locale.ENGLISH);

        private EnglishHolder() {
        }
    }
}
