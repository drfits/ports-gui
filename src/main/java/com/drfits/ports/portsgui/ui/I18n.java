package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.core.LocaleCatalog;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.VariantHints;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * FX-thread localization facade: one observable locale, one preloaded message set and one
 * bounded map of variant hints. Built once by the composition root; no static mutable state.
 */
public final class I18n {

    private final Messages messages;
    private final Map<Locale, VariantHints> hints;
    private final ReadOnlyObjectWrapper<Locale> locale;

    public I18n(Locale initial) {
        this(initial, VariantHints.loadAll());
    }

    public I18n(Locale initial, Map<Locale, VariantHints> hints) {
        Locale resolved = LocaleCatalog.detect(initial);
        this.messages = new Messages(resolved);
        this.hints = hints == null ? VariantHints.loadAll() : Map.copyOf(hints);
        this.locale = new ReadOnlyObjectWrapper<>(resolved);
    }

    public ReadOnlyObjectProperty<Locale> locale() {
        return locale.getReadOnlyProperty();
    }

    public Locale localeValue() {
        return locale.get();
    }

    public List<Locale> supported() {
        return LocaleCatalog.SUPPORTED;
    }

    public String nativeName(Locale target) {
        return LocaleCatalog.nativeName(target);
    }

    /** FX thread only; switching to the current locale is a no-op and fires no listener. */
    public void setLocale(Locale next) {
        Locale resolved = LocaleCatalog.detect(next);
        if (Objects.equals(resolved, locale.get())) {
            return;
        }
        messages.setLocale(resolved);
        locale.set(resolved);
    }

    public String t(String key) {
        return messages.t(key);
    }

    public String t(String key, Object... args) {
        return messages.t(key, args);
    }

    public VariantHints hints() {
        return hints.getOrDefault(locale.get(), VariantHints.empty());
    }

    public Messages messages() {
        return messages;
    }
}
