package com.drfits.ports.portsgui.ui.tray;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Auto-size is only readable from a live {@code TrayIcon}, and building one needs the AWT
 * toolkit, which the headless suite must not initialise. So the whitebox stops one step
 * earlier: the flag is on, and {@code install()} passes it to the icon instead of a literal.
 */
class AwtTrayPortAutoSizeTest {

    private static final Path SOURCE = Path.of(System.getProperty("user.dir"),
            "src/main/java/com/drfits/ports/portsgui/ui/tray/AwtTrayPort.java");

    @Test
    void theMenuBarIconScalesItsImageToTheBarHeight() throws IOException {
        assertTrue(AwtTrayPort.ICON_AUTO_SIZE,
                "the tray glyph must scale instead of being clipped");

        String source = Files.readString(SOURCE, StandardCharsets.UTF_8);
        assertTrue(source.contains("setImageAutoSize(ICON_AUTO_SIZE)"),
                "install() must use ICON_AUTO_SIZE, not a literal");
    }
}
