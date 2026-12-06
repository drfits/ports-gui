package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.config.Theme;
import com.drfits.ports.portsgui.core.OsPlatform;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Resolves the macOS appearance exactly once per launch, on the launcher thread, with a bounded
 * read-only {@code defaults} probe. Headless, non-macOS and any failure mean {@link Theme#LIGHT};
 * no CLI is run and the probe never touches MacPorts.
 */
public final class SystemTheme {

    private static final long TIMEOUT_MILLIS = 1_000;
    private static final int MAX_OUTPUT = 64;

    private SystemTheme() {
    }

    public static Theme current() {
        if (headless() || OsPlatform.detect() != OsPlatform.MAC) {
            return Theme.LIGHT;
        }
        Path defaults = Path.of("/usr/bin/defaults");
        if (!Files.isExecutable(defaults)) {
            return Theme.LIGHT;
        }
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(defaults.toString(), "read", "-g",
                    "AppleInterfaceStyle");
            builder.environment().put("LC_ALL", "C");
            builder.redirectErrorStream(true);
            process = builder.start();
            if (!process.waitFor(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return Theme.LIGHT;
            }
            try (InputStream stream = process.getInputStream()) {
                return parse(new String(stream.readNBytes(MAX_OUTPUT), StandardCharsets.UTF_8));
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Theme.LIGHT;
        } catch (IOException | RuntimeException unavailable) {
            return Theme.LIGHT;
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    /** Pure mapping: macOS prints {@code Dark} when dark mode is on; anything else is light. */
    static Theme parse(String output) {
        return output != null && "dark".equalsIgnoreCase(output.strip())
                ? Theme.DARK
                : Theme.LIGHT;
    }

    static boolean headless() {
        return Boolean.getBoolean("testfx.headless")
                || "Monocle".equals(System.getProperty("glass.platform"));
    }
}
