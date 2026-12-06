package com.drfits.ports.portsgui.config;

import com.drfits.ports.portsgui.core.LocaleCatalog;
import com.drfits.ports.portsgui.core.Messages;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Card mapping of #72: command labels, the default marker and localized descriptions. */
class UpdateCheckModeTest {

    @Test
    void syncIsTheDefaultModeAndEveryCardHasItsOwnCommandAndDescriptionKey() {
        assertTrue(UpdateCheckMode.SYNC.isDefault());
        assertFalse(UpdateCheckMode.SELFUPDATE.isDefault());
        assertEquals("port sync", UpdateCheckMode.SYNC.command());
        assertEquals("port selfupdate", UpdateCheckMode.SELFUPDATE.command());
        assertNotEquals(UpdateCheckMode.SYNC.descriptionKey(),
                UpdateCheckMode.SELFUPDATE.descriptionKey());
        assertNotEquals(UpdateCheckMode.SYNC.command(), UpdateCheckMode.SELFUPDATE.command());
    }

    @Test
    void everyCardDescriptionExistsInEverySupportedLocale() {
        for (Locale locale : LocaleCatalog.SUPPORTED) {
            Messages messages = new Messages(locale);
            String sync = messages.t(UpdateCheckMode.SYNC.descriptionKey());
            String selfupdate = messages.t(UpdateCheckMode.SELFUPDATE.descriptionKey());
            assertFalse(sync.isBlank(), locale + " sync description");
            assertFalse(selfupdate.isBlank(), locale + " selfupdate description");
            assertNotEquals(sync, selfupdate, locale + " descriptions must differ");
        }
    }
}
