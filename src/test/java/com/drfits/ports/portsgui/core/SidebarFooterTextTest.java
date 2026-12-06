package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Feature 55 data test: the sidebar hint card copy exists and stays distinct in all locales. */
class SidebarFooterTextTest {

    private static final String TITLE = "sidebar.masterDetailTitle";
    private static final String BODY = "sidebar.masterDetailBody";

    @Test
    void everyLocaleHasANonBlankTitleAndASeparateBody() {
        for (Locale locale : LocaleCatalog.SUPPORTED) {
            Messages messages = new Messages(locale);
            String title = messages.t(TITLE);
            String body = messages.t(BODY);
            assertFalse(title.isBlank(), locale + " title must not be blank");
            assertFalse(body.isBlank(), locale + " body must not be blank");
            assertNotEquals(title, body, locale + " title and body must differ");
            assertTrue(body.length() > title.length(), locale + " body must explain the card");
        }
    }

    @Test
    void englishCopyIsPinned() {
        Messages english = new Messages(Locale.ENGLISH);
        assertEquals("Master–detail", english.t(TITLE));
        assertEquals("Select a port to inspect builds, variants and dependencies. "
                + "Right-click any installed row for quick actions.", english.t(BODY));
    }
}
