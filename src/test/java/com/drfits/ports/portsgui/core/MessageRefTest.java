package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bounded status references and locale-independent rendering. */
class MessageRefTest {

    private final Messages english = new Messages(Locale.ENGLISH);

    @Test
    void onePartRendersItsKeyWithArguments() {
        assertEquals("Last refreshed 02:03:04",
                MessageRef.of("shell.lastRefreshed", "02:03:04").format(english));
        assertEquals("Deutscher Wert",
                MessageRef.of("shared.key").format(new Messages("test-messages", Locale.GERMAN)));
    }

    @Test
    void partsAreJoinedAndCappedAtThree() {
        MessageRef ref = MessageRef.of("shell.lastRefreshed", "02:03:04")
                .plus("shell.indexRelativeJustNow")
                .plus("ports.recheck")
                .plus("operation.clean");

        List<MessageRef.Part> parts = ref.parts();
        assertEquals(3, parts.size());
        String text = ref.format(english);
        assertTrue(text.contains("Last refreshed 02:03:04"), text);
        assertTrue(text.contains("just now"), text);
        assertTrue(text.contains("Re-check"), text);
        assertFalse(text.contains("Clean disk space"), text);
    }

    @Test
    void argumentsAreCappedAtFourAndNullsBecomeEmpty() {
        MessageRef ref = MessageRef.of("ports.readyTooltip", "a", "b", "c", "d", "e");

        assertEquals(4, ref.parts().get(0).args().size());
        Messages messages = new Messages("test-messages", Locale.ENGLISH);
        assertFalse(messages.format(ref).contains("e"));
    }

    @Test
    void emptyAndMissingReferencesRenderEmpty() {
        assertEquals("", MessageRef.empty().format(english));
        assertEquals("", MessageRef.of("does.not.exist").format(english));
        assertEquals("", english.format(null));
        assertTrue(MessageRef.empty().isEmpty());
    }

    @Test
    void nullKeysAndPartsAreIgnored() {
        List<MessageRef.Part> parts = new ArrayList<>();
        parts.add(null);
        parts.add(new MessageRef.Part(null, List.of("x")));
        MessageRef ref = new MessageRef(parts);

        assertEquals("", ref.format(english));
    }

    @Test
    void suffixPartsGlueToTheTitleWithASingleSpace() {
        MessageRef ref = MessageRef.of("operation.updateAll")
                .plusSuffix("ports.recheck");

        assertEquals("Update all ports Re-check", ref.format(english));
        Messages german = new Messages(Locale.GERMAN);
        assertEquals("Alle Ports aktualisieren Erneut prüfen", ref.format(german));
        assertEquals("Upgrade zlib Re-check",
                MessageRef.of("operation.upgrade", "zlib")
                        .plusSuffix("ports.recheck").format(english));
    }

    @Test
    void renderingFollowsTheMessagesLocaleNotCaptureTime() {
        MessageRef ref = MessageRef.of("ports.recheck");
        Messages messages = new Messages(Locale.ENGLISH);

        assertEquals("Re-check", ref.format(messages));
        messages.setLocale(Locale.GERMAN);
        assertEquals("Erneut prüfen", ref.format(messages));
    }
}
