package com.drfits.ports.portsgui.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Build contract for the packaged launcher: {@code javafx-maven-plugin} 0.0.8 writes
 * {@code JLINK_VM_OPTIONS} into the generated script and expands it unquoted, so every option
 * value must stay a single shell word. An ASCII space in {@code -Xdock:name=Ports GUI} would
 * split into two arguments and the jlink image would not start; U+00A0 keeps it whole. The same
 * rule applies to {@code -Dapple.awt.application.name}, the value macOS reads for the app menu.
 */
class PomDockNameTest {

    private static final Path POM = Path.of(System.getProperty("user.dir"), "pom.xml");
    private static final String DOCK_NAME = "-Xdock:name=";
    private static final String APPLICATION_NAME = "-Dapple.awt.application.name=";
    private static final String EXPECTED = "Ports" + '\u00A0' + "GUI";
    private static final char NO_BREAK_SPACE = '\u00A0';

    @Test
    void dockNameAndApplicationNameAreEachOneShellWord() throws IOException {
        String pom = Files.readString(POM, StandardCharsets.UTF_8);

        assertEquals(EXPECTED, optionValue(pom, DOCK_NAME));
        assertEquals(EXPECTED, optionValue(pom, APPLICATION_NAME));
    }

    /** Exactly one option with this prefix, no ASCII space, one U+00A0 between Ports and GUI. */
    private static String optionValue(String pom, String prefix) {
        List<String> values = new ArrayList<>();
        for (String line : pom.split("\n")) {
            if (!line.trim().startsWith("<option>")) {
                continue;
            }
            int start = line.indexOf(prefix);
            if (start < 0) {
                continue;
            }
            int end = line.indexOf("</option>", start);
            assertTrue(end > start, "malformed " + prefix + " option: " + line);
            values.add(line.substring(start + prefix.length(), end));
        }

        assertEquals(1, values.size(), "exactly one " + prefix + " option, was " + values);
        String value = values.get(0);
        assertFalse(value.contains(" "),
                "the jlink launcher expands JLINK_VM_OPTIONS unquoted, so " + prefix
                        + " must not contain an ASCII space, was \"" + value + "\"");
        assertEquals(1, value.chars().filter(c -> c == NO_BREAK_SPACE).count(),
                "the space between Ports and GUI must be U+00A0, was \"" + value + "\"");
        return value;
    }
}
