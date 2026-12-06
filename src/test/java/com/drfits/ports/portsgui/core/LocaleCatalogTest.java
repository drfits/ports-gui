package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Locale detection and the fixed native-name order; no toolkit, no bundle lookup. */
class LocaleCatalogTest {

    @Test
    void countrySpecificBundlesWinBeforeLanguage() {
        assertEquals(LocaleCatalog.PT_BR, LocaleCatalog.detect(new Locale("pt", "BR")));
        assertEquals(LocaleCatalog.ZH_CN, LocaleCatalog.detect(new Locale("zh", "CN")));
    }

    @Test
    void languageMatchesForSingleBundleLanguages() {
        assertEquals(Locale.GERMAN, LocaleCatalog.detect(Locale.GERMANY));
        assertEquals(Locale.GERMAN, LocaleCatalog.detect(Locale.forLanguageTag("de-AT")));
        assertEquals(Locale.forLanguageTag("fr"), LocaleCatalog.detect(Locale.CANADA_FRENCH));
        assertEquals(Locale.forLanguageTag("es"), LocaleCatalog.detect(new Locale("es", "MX")));
        assertEquals(Locale.forLanguageTag("ru"), LocaleCatalog.detect(new Locale("ru", "RU")));
        assertEquals(Locale.forLanguageTag("ja"), LocaleCatalog.detect(Locale.JAPAN));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(Locale.UK));
    }

    @Test
    void unsupportedCountriesFallBackToEnglish() {
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(new Locale("pt", "PT")));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(new Locale("zh", "TW")));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(new Locale("zh", "HK")));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(new Locale("pt")));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(new Locale("zh")));
    }

    @Test
    void nullRootUndAndGarbageAreEnglish() {
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(null));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(Locale.ROOT));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(Locale.forLanguageTag("und")));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(Locale.forLanguageTag("not_a_tag")));
        assertEquals(Locale.ENGLISH, LocaleCatalog.resolve(null));
        assertEquals(Locale.ENGLISH, LocaleCatalog.resolve(""));
        assertEquals(Locale.ENGLISH, LocaleCatalog.resolve("und"));
        assertEquals(Locale.ENGLISH, LocaleCatalog.resolve("garbage"));
        assertEquals(Locale.ENGLISH, LocaleCatalog.resolve("!!"));
    }

    @Test
    void scriptTagsKeepTheChineseCountryMatch() {
        assertEquals(LocaleCatalog.ZH_CN, LocaleCatalog.detect(
                Locale.forLanguageTag("zh-Hans-CN")));
        assertEquals(Locale.ENGLISH, LocaleCatalog.detect(
                Locale.forLanguageTag("sr-Latn-RS")));
    }

    @Test
    void resolveAcceptsUnderscoreAndHyphenTags() {
        assertEquals(Locale.GERMAN, LocaleCatalog.resolve("de_DE"));
        assertEquals(LocaleCatalog.PT_BR, LocaleCatalog.resolve("pt-BR"));
        assertEquals(LocaleCatalog.ZH_CN, LocaleCatalog.resolve("zh_CN"));
        assertEquals(Locale.ENGLISH, LocaleCatalog.resolve("en_GB"));
        assertEquals(Locale.forLanguageTag("es"), LocaleCatalog.resolve("es-MX"));
    }

    @Test
    void supportedLocalesHaveTheFixedOrderAndNativeNames() {
        assertEquals(List.of(
                Locale.ENGLISH,
                Locale.GERMAN,
                Locale.forLanguageTag("es"),
                Locale.FRENCH,
                LocaleCatalog.PT_BR,
                Locale.forLanguageTag("ru"),
                LocaleCatalog.ZH_CN,
                Locale.forLanguageTag("ja")),
                LocaleCatalog.SUPPORTED);

        assertEquals("English", LocaleCatalog.nativeName(Locale.ENGLISH));
        assertEquals("Deutsch", LocaleCatalog.nativeName(Locale.GERMAN));
        assertEquals("Español", LocaleCatalog.nativeName(Locale.forLanguageTag("es")));
        assertEquals("Français", LocaleCatalog.nativeName(Locale.FRENCH));
        assertEquals("Português (Brasil)", LocaleCatalog.nativeName(LocaleCatalog.PT_BR));
        assertEquals("Русский", LocaleCatalog.nativeName(Locale.forLanguageTag("ru")));
        assertEquals("中文（中国）", LocaleCatalog.nativeName(LocaleCatalog.ZH_CN));
        assertEquals("日本語", LocaleCatalog.nativeName(Locale.forLanguageTag("ja")));
    }

    @Test
    void suffixAndKeysAreStable() {
        assertEquals("", LocaleCatalog.suffix(Locale.ENGLISH));
        assertEquals("_de", LocaleCatalog.suffix(Locale.GERMAN));
        assertEquals("_pt_BR", LocaleCatalog.suffix(LocaleCatalog.PT_BR));
        assertEquals("_zh_CN", LocaleCatalog.suffix(LocaleCatalog.ZH_CN));
        assertEquals("pt_BR", LocaleCatalog.key(LocaleCatalog.PT_BR));
        assertEquals("language.zh_CN", LocaleCatalog.nativeNameKey(LocaleCatalog.ZH_CN));
        assertTrue(LocaleCatalog.supports(Locale.GERMAN));
        assertFalse(LocaleCatalog.supports(new Locale("pt", "PT")));
    }
}
