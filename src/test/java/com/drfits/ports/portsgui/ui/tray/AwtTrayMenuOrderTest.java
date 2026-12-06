package com.drfits.ports.portsgui.ui.tray;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A live menu-bar tray cannot be created in the headless suite, so the rebuild order is
 * asserted on the source: the primary action must be the first actionable row, directly under
 * the status separator, while every other item keeps its neighbour.
 */
class AwtTrayMenuOrderTest {

    private static final Path SOURCE = Path.of(System.getProperty("user.dir"),
            "src/main/java/com/drfits/ports/portsgui/ui/tray/AwtTrayPort.java");

    @Test
    void openPortsGuiIsTheFirstActionableItem() throws IOException {
        String source = Files.readString(SOURCE, StandardCharsets.UTF_8);
        String rebuild = source.substring(source.indexOf("private void rebuild("),
                source.indexOf("public void dispose("));

        assertTrue(indexOfOnce(rebuild, "menu.add(openItem);") >= 0,
                "rebuild() must add openItem exactly once");
        assertOrder(rebuild,
                "menu.add(topSeparator);",
                "menu.add(openItem);",
                "menu.add(checkItem);",
                "menu.add(updateAllItem);",
                "menu.add(prefetchItem);",
                "menu.add(searchItem);",
                "menu.add(bottomSeparator);",
                "menu.add(quitItem);");

        String apply = source.substring(source.indexOf("private void apply("),
                source.indexOf("private static String structureOf("));
        assertTrue(apply.contains("checkItem.setEnabled(summary.actionsEnabled());"));
        assertTrue(apply.contains("prefetchItem.setEnabled(summary.actionsEnabled());"));
        assertTrue(apply.contains("searchItem.setEnabled(summary.actionsEnabled());"));
        assertTrue(apply.contains("updateAllItem.setEnabled(summary.updateAllEnabled());"));
    }

    private static void assertOrder(String body, String... adds) {
        int previous = -1;
        for (String add : adds) {
            int position = body.indexOf(add);
            assertTrue(position > previous,
                    add + " must come after the previous menu item");
            previous = position;
        }
    }

    private static int indexOfOnce(String body, String needle) {
        int first = body.indexOf(needle);
        assertEquals(first, body.lastIndexOf(needle), needle + " must not be added twice");
        return first;
    }
}
