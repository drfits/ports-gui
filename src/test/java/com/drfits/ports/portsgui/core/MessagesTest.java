package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Preloaded bundles, English fallback, missing keys and MessageFormat values. */
class MessagesTest {

    private static final Messages ENGLISH = new Messages(Locale.ENGLISH);

    @Test
    void everyLocaleLoadsAndRendersItsOwnValue() {
        assertEquals("Active", ENGLISH.t("ports.status.active"));
        assertEquals("Aktiv", new Messages(Locale.GERMAN).t("ports.status.active"));
        assertEquals("Активный", new Messages(Locale.forLanguageTag("ru")).t("ports.status.active"));
        assertEquals("アクティブ", new Messages(Locale.forLanguageTag("ja")).t("ports.status.active"));
        assertEquals("中文（中国）", new Messages(Locale.ENGLISH).t("language.zh_CN"));
    }

    @Test
    void missingLocalizedKeyFallsBackToEnglish() {
        Messages german = new Messages("test-messages", Locale.GERMAN);

        assertEquals("Deutscher Wert", german.t("shared.key"));
        assertEquals("English fallback", german.t("only.english"));
        assertEquals("Wert 7", german.t("args.key", 7));
    }

    @Test
    void missingEverywhereIsEmptyAndNeverTheRawKey() {
        Messages german = new Messages("test-messages", Locale.GERMAN);

        assertEquals("", german.t("does.not.exist"));
        assertFalse(german.t("does.not.exist").contains("does.not.exist"));
        assertEquals("", new Messages("no-such-bundle", Locale.GERMAN).t("ports.title"));
    }

    @Test
    void corruptBundleFallsBackWithoutThrowing() {
        Messages broken = new Messages("broken-messages", Locale.ENGLISH);

        assertEquals("", broken.t("bad"));
    }

    @Test
    void parameterizedValuesAreInsertedLiterally() {
        String value = "a@b_c {x} 'y'";

        String text = ENGLISH.t("ports.readyTooltip", value);

        assertTrue(text.contains(value), text);
        assertFalse(text.contains("{0}"), text);
    }

    @Test
    void countsKeepEnglishSingularPlural() {
        assertEquals("0 entries", ENGLISH.t("ports.subtitleAll.other", 0));
        assertEquals("1 entry", ENGLISH.t("ports.subtitleAll.one", 1));
        assertEquals("2 entries", ENGLISH.t("ports.subtitleAll.other", 2));
        assertEquals("5 entries", ENGLISH.t("ports.subtitleAll.other", 5));
        assertEquals("Showing 1 of 3 entries", ENGLISH.t("ports.subtitleFiltered.other", 1, 3));
        assertEquals("Showing 2 of 5 entries", ENGLISH.t("ports.subtitleFiltered.other", 2, 5));
    }

    @Test
    void countsNeverUseGroupingSeparators() {
        assertEquals("1000 entries", ENGLISH.t("ports.subtitleAll.other", 1000));
        assertEquals("Update All (1000)", ENGLISH.t("ports.updateAllCount", 1000));
        assertEquals("+1000 more", ENGLISH.t("inspector.more", 1000));
        assertEquals("Apps: 5 (1000 total)", ENGLISH.t("shell.apps", 5, 1000));
        assertFalse(ENGLISH.t("ports.updateAllCount", 1000).contains(","));
    }

    @Test
    void fractionalNumbersKeepTheLocaleDecimalWithoutGrouping() {
        Messages german = new Messages(Locale.GERMAN);

        assertEquals("Speicher freigeben…", german.t("ports.clean"));
        assertEquals("Alle aktualisieren (1234)", german.t("ports.updateAllTooltip", 1234));
    }

    @Test
    void nonEnglishCountsAreNeutralAndUseTheNumberOnce() {
        Messages german = new Messages(Locale.GERMAN);

        assertEquals("Einträge: 1", german.t("ports.subtitleAll.one", 1));
        assertEquals("Einträge: 3", german.t("ports.subtitleAll.other", 3));
        assertEquals("Angezeigt: 2 von 3", german.t("ports.subtitleFiltered.other", 2, 3));
    }

    @Test
    void localeSwitchChangesLookupsAndUnsupportedTagsResolveToEnglish() {
        Messages messages = new Messages(Locale.ENGLISH);

        messages.setLocale(Locale.GERMAN);
        assertEquals("Aktiv", messages.t("ports.status.active"));

        messages.setLocale(new Locale("pt", "PT"));
        assertEquals(Locale.ENGLISH, messages.locale());
        assertEquals("Active", messages.t("ports.status.active"));
    }

    @Test
    void macrosAndStatusLabelsAreLocalized() {
        Messages german = new Messages(Locale.GERMAN);

        assertEquals("nicht gefunden", new MacPortsStatus.NotFound().label(german));
        assertEquals("Fehler: kaputt", new MacPortsStatus.Failed("kaputt").label(german));
        assertEquals("wird geprüft…", new MacPortsStatus.Checking().label(german));
        assertEquals("2.12.7",
                new MacPortsStatus.Available("2.12.7", null).label(german));
    }

    @Test
    void formattedReferenceUsesTheCurrentLocale() {
        Messages messages = new Messages(Locale.ENGLISH);
        MessageRef ref = MessageRef.of("shell.lastRefreshed", "02:03:04")
                .plus("shell.indexRelativeJustNow");

        assertEquals("Last refreshed 02:03:04 · just now", messages.format(ref));
        messages.setLocale(Locale.GERMAN);
        assertEquals("Zuletzt aktualisiert 02:03:04 · gerade eben", messages.format(ref));
    }
}
