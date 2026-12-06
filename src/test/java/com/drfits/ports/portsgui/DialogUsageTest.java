package com.drfits.ports.portsgui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Static audit (#108): production code must not import or construct native JavaFX dialogs. Every
 * confirmation and error is a {@code ui.components.ModalShell} card; there is deliberately no
 * allow-list.
 */
class DialogUsageTest {

    private static final Path MAIN_SOURCES = Path.of("src/main/java");
    private static final Pattern NATIVE_DIALOG = Pattern.compile(
            "^\\s*import\\s+(?:static\\s+)?javafx\\.scene\\.control\\."
                    + "(?:Alert|Dialog|DialogPane|TextInputDialog)\\s*;"
                    + "|new\\s+(?:Alert|Dialog|TextInputDialog)\\s*[<(]");

    @Test
    void productionSourcesDoNotUseNativeDialogs() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(MAIN_SOURCES)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                List<String> lines;
                try {
                    lines = Files.readAllLines(path);
                } catch (IOException failure) {
                    throw new IllegalStateException("cannot read " + path, failure);
                }
                for (int i = 0; i < lines.size(); i++) {
                    if (NATIVE_DIALOG.matcher(lines.get(i)).find()) {
                        offenders.add(path + ":" + (i + 1) + " " + lines.get(i).strip());
                    }
                }
            });
        }

        assertTrue(offenders.isEmpty(),
                "native JavaFX dialogs are banned; use ModalShell (#108). Offenders: " + offenders);
    }
}
