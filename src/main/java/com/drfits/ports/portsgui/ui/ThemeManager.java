package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.config.SettingsService;
import com.drfits.ports.portsgui.config.Theme;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;

import java.util.Objects;

/**
 * Swaps the AtlantaFX user-agent stylesheet and persists the appearance preference. {@code SYSTEM}
 * resolves to the appearance captured once at startup, so no state ever flips behind the user.
 * Theme changes are FX-thread only; persistence is handled by {@link SettingsService}.
 */
public final class ThemeManager {

    private final AppState state;
    private final SettingsService settings;
    private final Theme systemTheme;

    public ThemeManager(AppState state, SettingsService settings, Theme systemTheme) {
        this.state = Objects.requireNonNull(state, "state");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.systemTheme = systemTheme == null || systemTheme == Theme.SYSTEM
                ? Theme.LIGHT
                : systemTheme;
    }

    /** Applies the preference read at startup; no write. FX thread. */
    public void applyInitial() {
        applyStylesheet(effective(state.theme().get()));
    }

    /** Effective light/dark pair: {@code SYSTEM} resolved once at startup. FX thread safe. */
    public Theme effectiveTheme() {
        return effective(state.theme().get());
    }

    /** FX thread: applies, updates state, persists. */
    public void setTheme(Theme next) {
        if (next == null) {
            return;
        }
        state.theme().set(next);
        applyStylesheet(effective(next));
        settings.setTheme(next);
    }

    /** FX thread: flips the effective light/dark pair and pins the result. */
    public void toggle() {
        setTheme(effective(state.theme().get()) == Theme.DARK ? Theme.LIGHT : Theme.DARK);
    }

    private Theme effective(Theme theme) {
        return theme == Theme.SYSTEM ? systemTheme : theme;
    }

    private static void applyStylesheet(Theme theme) {
        Application.setUserAgentStylesheet(theme == Theme.DARK
                ? new PrimerDark().getUserAgentStylesheet()
                : new PrimerLight().getUserAgentStylesheet());
    }
}
