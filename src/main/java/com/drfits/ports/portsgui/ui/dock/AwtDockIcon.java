package com.drfits.ports.portsgui.ui.dock;

import javax.imageio.ImageIO;
import java.awt.GraphicsEnvironment;
import java.awt.Taskbar;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;

/**
 * {@code java.awt.Taskbar} adapter for the Dock icon. Only reached through
 * {@link DockIcon#install} on macOS; every call is guarded and never fatal.
 */
public final class AwtDockIcon {

    private AwtDockIcon() {
    }

    /** {@code true} when this host can set a Dock image without initialising a display. */
    public static boolean supported() {
        if (GraphicsEnvironment.isHeadless() || !Taskbar.isTaskbarSupported()) {
            return false;
        }
        return Taskbar.getTaskbar().isSupported(Taskbar.Feature.ICON_IMAGE);
    }

    /** Decodes the bundled PNG and hands it to the platform Dock. */
    public static void install(URL icon) {
        try {
            BufferedImage image = ImageIO.read(icon);
            if (image == null) {
                throw new IOException("Unsupported icon format: " + icon);
            }
            Taskbar.getTaskbar().setIconImage(image);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the Dock icon " + icon, e);
        }
    }
}
