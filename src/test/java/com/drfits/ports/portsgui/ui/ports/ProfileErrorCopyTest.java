package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.LocaleCatalog;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.MyAppsProfile.Problem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** #123 copy contract: one title and one next step per problem, eight real translations. */
class ProfileErrorCopyTest {

    private static final List<String> KEYS = List.of(
            "profile.error.title.unreadable", "profile.error.detail.unreadable",
            "profile.error.title.tooLarge", "profile.error.detail.tooLarge",
            "profile.error.title.empty", "profile.error.detail.empty",
            "profile.error.title.malformed", "profile.error.detail.malformed",
            "profile.error.title.compare", "profile.error.detail.compare");

    @Test
    void everyProblemMapsToItsOwnTitleAndDetailKey() {
        assertEquals("profile.error.title.unreadable",
                ProfileErrorDialog.titleKey(Problem.UNREADABLE));
        assertEquals("profile.error.detail.unreadable",
                ProfileErrorDialog.detailKey(Problem.UNREADABLE));
        assertEquals("profile.error.title.tooLarge", ProfileErrorDialog.titleKey(Problem.TOO_LARGE));
        assertEquals("profile.error.detail.tooLarge",
                ProfileErrorDialog.detailKey(Problem.TOO_LARGE));
        assertEquals("profile.error.title.empty", ProfileErrorDialog.titleKey(Problem.EMPTY));
        assertEquals("profile.error.detail.empty", ProfileErrorDialog.detailKey(Problem.EMPTY));
        assertEquals("profile.error.title.malformed",
                ProfileErrorDialog.titleKey(Problem.MALFORMED));
        assertEquals("profile.error.detail.malformed",
                ProfileErrorDialog.detailKey(Problem.MALFORMED));
        assertThrows(IllegalArgumentException.class,
                () -> ProfileErrorDialog.titleKey(Problem.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> ProfileErrorDialog.detailKey(Problem.NONE));
        assertThrows(IllegalArgumentException.class, () -> ProfileErrorDialog.titleKey(null));
    }

    @Test
    void englishCopyMatchesTheSheet() {
        Messages english = Messages.english();

        assertEquals("Could Not Read the My Apps File",
                english.t("profile.error.title.unreadable"));
        assertEquals("List Too Large", english.t("profile.error.title.tooLarge"));
        assertEquals("No Ports in the List", english.t("profile.error.title.empty"));
        assertEquals("Unreadable Lines in the List", english.t("profile.error.title.malformed"));
        assertEquals("Could Not Compare With Installed Ports",
                english.t("profile.error.title.compare"));
        assertEquals("The file may have moved or its permissions changed. Export a new list from "
                + "the My Apps card and try again.", english.t("profile.error.detail.unreadable"));
        assertEquals("Export smaller lists from the My Apps card and import them one at a time.",
                english.t("profile.error.detail.tooLarge"));
        assertEquals("Export a new list from the My Apps card, or add port names to this file and "
                + "try again.", english.t("profile.error.detail.empty"));
        assertEquals("Nothing was imported. Export a new list from the My Apps card, or remove the "
                + "lines that are not port names and try again.",
                english.t("profile.error.detail.malformed"));
        assertEquals("Nothing was installed. Try the import again; the error was {0}.",
                english.t("profile.error.detail.compare"));
    }

    @Test
    void packedTitleAndOldDetailKeysAreGone() {
        ResourceBundle bundle = ResourceBundle.getBundle("messages", Locale.ENGLISH);
        for (String key : List.of("profile.error.title", "profile.unreadable",
                "profile.tooLarge", "profile.empty", "profile.malformed")) {
            assertFalse(bundle.containsKey(key), key);
        }
    }

    @Test
    void everyNewKeyHasARealTranslationInAllEightLocales() {
        Messages english = Messages.english();
        for (Locale locale : LocaleCatalog.SUPPORTED) {
            Messages messages = new Messages(locale);
            for (String key : KEYS) {
                assertFalse(messages.t(key).isBlank(), locale + " " + key);
                if (!Locale.ENGLISH.equals(locale)) {
                    assertNotEquals(english.t(key), messages.t(key), locale + " " + key);
                }
            }
        }
    }
}
