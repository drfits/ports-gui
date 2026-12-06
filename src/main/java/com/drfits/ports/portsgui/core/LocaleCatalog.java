package com.drfits.ports.portsgui.core;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Fixed set of supported locales and tolerant mapping from any locale tag to one of them.
 * Pure: no resource lookup happens here, so a malformed tag can never throw.
 */
public final class LocaleCatalog {

    public static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    public static final Locale ZH_CN = Locale.forLanguageTag("zh-CN");

    /** Selector order, never sorted: English first, then the localized bundles. */
    public static final List<Locale> SUPPORTED = List.of(
            Locale.ENGLISH,
            Locale.GERMAN,
            Locale.forLanguageTag("es"),
            Locale.FRENCH,
            PT_BR,
            Locale.forLanguageTag("ru"),
            ZH_CN,
            Locale.forLanguageTag("ja"));

    private static final Map<Locale, String> NATIVE_NAMES = Map.of(
            Locale.ENGLISH, "English",
            Locale.GERMAN, "Deutsch",
            Locale.forLanguageTag("es"), "Español",
            Locale.FRENCH, "Français",
            PT_BR, "Português (Brasil)",
            Locale.forLanguageTag("ru"), "Русский",
            ZH_CN, "中文（中国）",
            Locale.forLanguageTag("ja"), "日本語");

    private static final Map<Locale, String> SUFFIXES = Map.of(
            Locale.ENGLISH, "",
            Locale.GERMAN, "_de",
            Locale.forLanguageTag("es"), "_es",
            Locale.FRENCH, "_fr",
            PT_BR, "_pt_BR",
            Locale.forLanguageTag("ru"), "_ru",
            ZH_CN, "_zh_CN",
            Locale.forLanguageTag("ja"), "_ja");

    private LocaleCatalog() {
    }

    /** Country match for {@code pt_BR}/{@code zh_CN}, then language, else English. */
    public static Locale detect(Locale locale) {
        if (locale == null) {
            return Locale.ENGLISH;
        }
        String language = normalize(locale.getLanguage());
        String country = normalize(locale.getCountry());
        if ("pt".equals(language) && "br".equals(country)) {
            return PT_BR;
        }
        if ("zh".equals(language) && "cn".equals(country)) {
            return ZH_CN;
        }
        return switch (language) {
            case "en" -> Locale.ENGLISH;
            case "de" -> Locale.GERMAN;
            case "es" -> Locale.forLanguageTag("es");
            case "fr" -> Locale.FRENCH;
            case "ru" -> Locale.forLanguageTag("ru");
            case "ja" -> Locale.forLanguageTag("ja");
            default -> Locale.ENGLISH;
        };
    }

    /** Parses a tag such as {@code de_DE}, {@code pt-BR} or {@code zh-Hans-CN}; garbage is English. */
    public static Locale resolve(String tag) {
        if (tag == null || tag.isBlank()) {
            return Locale.ENGLISH;
        }
        try {
            return detect(Locale.forLanguageTag(tag.strip().replace('_', '-')));
        } catch (RuntimeException malformed) {
            return Locale.ENGLISH;
        }
    }

    /** True when the locale is exactly one of the eight supported values. */
    public static boolean supports(Locale locale) {
        return locale != null && SUFFIXES.containsKey(locale);
    }

    /** Native name in every language, identical in every bundle. */
    public static String nativeName(Locale locale) {
        return NATIVE_NAMES.getOrDefault(detect(locale), NATIVE_NAMES.get(Locale.ENGLISH));
    }

    /** Resource suffix: empty for English, {@code _de} … {@code _ja} otherwise. */
    public static String suffix(Locale locale) {
        return SUFFIXES.getOrDefault(detect(locale), "");
    }

    /** Bundle value key for the native name, shared by every bundle. */
    public static String nativeNameKey(Locale locale) {
        return "language." + key(locale);
    }

    /** Stable key fragment: {@code en}, {@code pt_BR}, {@code zh_CN}. */
    public static String key(Locale locale) {
        Locale supported = detect(locale);
        return supported.getLanguage()
                + (supported.getCountry().isEmpty() ? "" : "_" + supported.getCountry());
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
