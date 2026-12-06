package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.core.LocaleCatalog;
import com.drfits.ports.portsgui.core.Messages;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** #120 copy contract: the four strings, eight real translations and the exact command. */
class MigrateCopyTest {

    private static final List<String> KEYS = List.of(
            "dialog.migrate.lead", "dialog.migrate.fact.access",
            "dialog.migrate.fact.time", "dialog.migrate.fact.afterLabel",
            "dialog.migrate.fact.after");

    @Test
    void englishCopyMatchesTheSheet() {
        Messages english = Messages.english();

        assertEquals("Reinstalls the MacPorts base and any installed ports that are not "
                + "compatible with this Mac.", english.t("dialog.migrate.lead"));
        assertEquals("Administrator rights. macOS asks for your password.",
                english.t("dialog.migrate.fact.access"));
        assertEquals("Can take a long time; incompatible ports are rebuilt from source.",
                english.t("dialog.migrate.fact.time"));
        assertEquals("Run after", english.t("dialog.migrate.fact.afterLabel"));
        assertEquals("A major macOS upgrade or a move to a different CPU.",
                english.t("dialog.migrate.fact.after"));
        assertFalse(ResourceBundle.getBundle("messages", Locale.ENGLISH)
                .containsKey("dialog.migrate.body"), "the packed body key is gone");
    }

    @Test
    void commandIsTheProbedSudoMigrateWithAPortFallback() {
        assertEquals("sudo /opt/local/bin/port -N migrate",
                MigrateConfirmationDialog.commandText("/opt/local/bin/port"));
        assertEquals("sudo /usr/local/bin/port -N migrate",
                MigrateConfirmationDialog.commandText(" /usr/local/bin/port "));
        assertEquals("sudo port -N migrate", MigrateConfirmationDialog.commandText(""));
        assertEquals("sudo port -N migrate", MigrateConfirmationDialog.commandText(null));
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
