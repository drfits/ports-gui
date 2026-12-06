package com.drfits.ports.portsgui.ui.guard;

import com.drfits.ports.portsgui.core.LocaleCatalog;
import com.drfits.ports.portsgui.core.Messages;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** #121 repair copy: singular/plural scope, the one conditional Access line, eight translations. */
class GuardRepairCopyTest {

    private static final List<String> KEYS = List.of(
            "dialog.repair.lead", "dialog.repair.fact.foundLabel",
            "dialog.repair.fact.found.one", "dialog.repair.fact.found.other",
            "dialog.repair.fact.found.lastDiagnostic", "dialog.repair.fact.access",
            "dialog.repair.fact.time", "dialog.repair.note");

    @Test
    void scopeIsSingularOnlyForOneLinkInOnePort() {
        Messages english = Messages.english();

        assertEquals("1 broken link across 1 port",
                english.t(GuardController.foundKey(1, 1), 1, 1));
        assertEquals("7 broken links across 2 ports",
                english.t(GuardController.foundKey(7, 2), 7, 2));
        assertEquals("dialog.repair.fact.found.other", GuardController.foundKey(2, 2),
                "a count above one always takes the plural pattern");
    }

    @Test
    void accessIsTheSingleConditionalSentenceAndTheBodyKeyIsGone() {
        Messages english = Messages.english();

        assertEquals("Repair Broken Ports?", english.t("dialog.repair.title"));
        assertEquals("Administrator rights, but only when the prefix is not writable.",
                english.t("dialog.repair.fact.access"));
        assertEquals("Rebuilds can take a long time.", english.t("dialog.repair.fact.time"));
        assertEquals("Run diagnostics first if you only want a read-only check.",
                english.t("dialog.repair.note"));
        assertEquals("· last diagnostic", english.t("dialog.repair.fact.found.lastDiagnostic"));
        assertFalse(ResourceBundle.getBundle("messages", Locale.ENGLISH)
                .containsKey("dialog.repair.body"), "the packed body key is gone");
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
